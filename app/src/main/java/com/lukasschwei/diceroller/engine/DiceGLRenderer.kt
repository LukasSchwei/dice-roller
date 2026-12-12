package com.lukasschwei.diceroller.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import com.lukasschwei.diceroller.model.DiceTheme
import com.lukasschwei.diceroller.model.PhysicalDieKind
import com.lukasschwei.diceroller.model.PhysicalDieSpec
import com.lukasschwei.diceroller.model.RollSpeed
import com.lukasschwei.diceroller.model.TraySurface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * OpenGL ES 3.0 renderer for the 3D dice tray, projected soft shadows, and lit polyhedral dice.
 */
class DiceGLRenderer(
    private val physics: DicePhysicsEngine,
    private val onSettledCallback: (Map<Int, Int>) -> Unit
) : GLSurfaceView.Renderer {

    private val lock = Any()

    private var currentDiceTheme: DiceTheme = DiceTheme.OBSIDIAN_GOLD
    private var currentTraySurface: TraySurface = TraySurface.DARK_FELT
    private var texturesDirty = true

    @Volatile
    private var keptGroupIndexFilter: Int? = null

    private var diceProgram = 0
    private var trayProgram = 0
    private var shadowProgram = 0

    private val dieVbos = mutableMapOf<PhysicalDieKind, Pair<Int, Int>>() // vboId to vertexCount
    private val dieTextures = mutableMapOf<PhysicalDieKind, Int>()
    private var trayTextureId = 0
    private var trayQuadVbo = 0
    private var railCubeVbo = 0

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameNs = 0L

    private val cameraEye = Vec3(0f, 11.4f, 4.9f)
    private val cameraTarget = Vec3(0f, 0f, 0.3f)

    init {
        physics.onAllSettled = { results ->
            onSettledCallback(results)
        }
    }

    fun updateVisualSettings(
        diceTheme: DiceTheme,
        traySurface: TraySurface,
        rollSpeed: RollSpeed
    ) {
        synchronized(lock) {
            if (currentDiceTheme != diceTheme || currentTraySurface != traySurface) {
                currentDiceTheme = diceTheme
                currentTraySurface = traySurface
                texturesDirty = true
            }
            physics.rollSpeed = rollSpeed
        }
    }

    fun startRoll(specs: List<PhysicalDieSpec>, flickX: Float = 0f, flickZ: Float = 0f) {
        synchronized(lock) {
            keptGroupIndexFilter = null
            physics.throwDice(specs, flickX, flickZ)
        }
    }

    fun showShowcase(specs: List<PhysicalDieSpec>) {
        synchronized(lock) {
            keptGroupIndexFilter = null
            physics.placeShowcase(specs)
        }
    }

    fun setKeptGroupHighlight(keptIndex: Int?) {
        keptGroupIndexFilter = keptIndex
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.06f, 0.07f, 0.10f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        diceProgram = compileProgram(DICE_VERTEX_SHADER, DICE_FRAGMENT_SHADER)
        trayProgram = compileProgram(TRAY_VERTEX_SHADER, TRAY_FRAGMENT_SHADER)
        shadowProgram = compileProgram(SHADOW_VERTEX_SHADER, SHADOW_FRAGMENT_SHADER)

        dieVbos.clear()
        for (kind in PhysicalDieKind.entries) {
            val mesh = PolyhedronBuilder.get(kind)
            val vbo = createFloatVbo(mesh.vertexData)
            dieVbos[kind] = vbo to mesh.vertexCount
        }

        trayQuadVbo = createFloatVbo(buildTrayFloorVertices())
        railCubeVbo = createFloatVbo(buildUnitCubeVertices())

        dieTextures.clear()
        trayTextureId = 0
        texturesDirty = true
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, safeW, safeH)

        val aspect = safeW.toFloat() / safeH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.5f, 50f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            cameraEye.x, cameraEye.y, cameraEye.z,
            cameraTarget.x, cameraTarget.y, cameraTarget.z,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Compute visible floor footprint from inverted VP matrix so tray walls fit inside viewport
        val invVp = FloatArray(16)
        if (Matrix.invertM(invVp, 0, vpMatrix, 0)) {
            val tl = intersectFloor(invVp, -0.82f, 0.78f)
            val br = intersectFloor(invVp, 0.82f, -0.78f)
            val halfW = minOf(kotlin.math.abs(tl.x), kotlin.math.abs(br.x)).coerceIn(2.2f, 6.0f)
            val maxZ = kotlin.math.abs(br.z)
            val minZ = kotlin.math.abs(tl.z)
            val halfD = minOf(minZ, maxZ).coerceIn(2.6f, 6.0f)
            synchronized(lock) {
                physics.setTrayBounds(halfW, halfD)
            }
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs).coerceAtLeast(0L) / 1_000_000_000.0).toFloat()
        lastFrameNs = now

        val bodiesSnapshot: List<DieBody>
        val halfW: Float
        val halfD: Float
        val themeToLoad: DiceTheme?
        val trayToLoad: TraySurface?

        synchronized(lock) {
            physics.step(dt)
            bodiesSnapshot = physics.bodies.map { it.copy() }
            halfW = physics.trayHalfWidth
            halfD = physics.trayHalfDepth
            if (texturesDirty) {
                themeToLoad = currentDiceTheme
                trayToLoad = currentTraySurface
                texturesDirty = false
            } else {
                themeToLoad = null
                trayToLoad = null
            }
        }

        if (themeToLoad != null && trayToLoad != null) {
            rebuildTextures(themeToLoad, trayToLoad)
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // 1. Draw Tray Floor & 3D Wooden Border Rails
        drawTray(halfW, halfD)

        // 2. Draw Projected Soft Shadows on y = 0.008
        drawShadows(bodiesSnapshot)

        // 3. Draw 3D Dice
        drawDice(bodiesSnapshot)
    }

    private fun rebuildTextures(theme: DiceTheme, surface: TraySurface) {
        if (trayTextureId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(trayTextureId), 0)
        }
        val trayBmp = DiceAtlasGenerator.generateTrayTexture(surface)
        trayTextureId = uploadBitmapTexture(trayBmp)
        trayBmp.recycle()

        if (dieTextures.isNotEmpty()) {
            val ids = dieTextures.values.toIntArray()
            GLES30.glDeleteTextures(ids.size, ids, 0)
            dieTextures.clear()
        }
        for (kind in PhysicalDieKind.entries) {
            val mesh = PolyhedronBuilder.get(kind)
            val bmp = DiceAtlasGenerator.generateAtlas(mesh, theme)
            dieTextures[kind] = uploadBitmapTexture(bmp)
            bmp.recycle()
        }
    }

    private fun drawTray(halfW: Float, halfD: Float) {
        GLES30.glUseProgram(trayProgram)

        val mvpLoc = GLES30.glGetUniformLocation(trayProgram, "uMVP")
        val modelLoc = GLES30.glGetUniformLocation(trayProgram, "uModel")
        val useTexLoc = GLES30.glGetUniformLocation(trayProgram, "uUseTexture")
        val solidColorLoc = GLES30.glGetUniformLocation(trayProgram, "uSolidColor")
        val texLoc = GLES30.glGetUniformLocation(trayProgram, "uTexture")

        // Floor plane scaled to tray bounds + slight margin under rails
        val floorModel = FloatArray(16)
        Matrix.setIdentityM(floorModel, 0)
        Matrix.scaleM(floorModel, 0, halfW + 0.1f, 1f, halfD + 0.1f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, floorModel, 0)

        GLES30.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(modelLoc, 1, false, floorModel, 0)
        GLES30.glUniform1i(useTexLoc, 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, trayTextureId)
        GLES30.glUniform1i(texLoc, 0)

        bindPosNormUv(trayQuadVbo)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)

        // 4 Raised 3D Border Rails
        GLES30.glUniform1i(useTexLoc, 0)
        val railColor = when (currentTraySurface) {
            TraySurface.DARK_FELT -> floatArrayOf(0.24f, 0.15f, 0.10f)
            TraySurface.WALNUT_WOOD -> floatArrayOf(0.18f, 0.10f, 0.06f)
            TraySurface.SLATE_STONE -> floatArrayOf(0.18f, 0.21f, 0.27f)
        }
        GLES30.glUniform3fv(solidColorLoc, 1, railColor, 0)

        val railThick = 0.28f
        val railHeight = 0.42f
        bindPosNormUv(railCubeVbo)

        // North, South, West, East rails
        drawRail(mvpLoc, modelLoc, 0f, railHeight * 0.5f, -halfD - railThick * 0.5f, halfW + railThick, railHeight * 0.5f, railThick * 0.5f)
        drawRail(mvpLoc, modelLoc, 0f, railHeight * 0.5f, halfD + railThick * 0.5f, halfW + railThick, railHeight * 0.5f, railThick * 0.5f)
        drawRail(mvpLoc, modelLoc, -halfW - railThick * 0.5f, railHeight * 0.5f, 0f, railThick * 0.5f, railHeight * 0.5f, halfD)
        drawRail(mvpLoc, modelLoc, halfW + railThick * 0.5f, railHeight * 0.5f, 0f, railThick * 0.5f, railHeight * 0.5f, halfD)
    }

    private fun drawRail(
        mvpLoc: Int,
        modelLoc: Int,
        cx: Float,
        cy: Float,
        cz: Float,
        sx: Float,
        sy: Float,
        sz: Float
    ) {
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, cx, cy, cz)
        Matrix.scaleM(model, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES30.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(modelLoc, 1, false, model, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 36)
    }

    private fun drawShadows(bodies: List<DieBody>) {
        if (bodies.isEmpty()) return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        GLES30.glUseProgram(shadowProgram)
        val mvpLoc = GLES30.glGetUniformLocation(shadowProgram, "uMVP")
        val alphaLoc = GLES30.glGetUniformLocation(shadowProgram, "uAlpha")

        bindPosNormUv(trayQuadVbo)
        for (body in bodies) {
            val r = body.mesh.boundingRadius
            val heightFactor = (1f - body.position.y * 0.14f).coerceIn(0.35f, 1f)
            val scale = r * (1.05f + body.position.y * 0.08f)
            val shadowModel = FloatArray(16)
            Matrix.setIdentityM(shadowModel, 0)
            Matrix.translateM(shadowModel, 0, body.position.x + 0.09f, 0.008f, body.position.z + 0.11f)
            Matrix.scaleM(shadowModel, 0, scale, 1f, scale)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, shadowModel, 0)
            GLES30.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
            GLES30.glUniform1f(alphaLoc, 0.42f * heightFactor)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        }

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawDice(bodies: List<DieBody>) {
        if (bodies.isEmpty()) return
        GLES30.glUseProgram(diceProgram)

        val mvpLoc = GLES30.glGetUniformLocation(diceProgram, "uMVP")
        val modelLoc = GLES30.glGetUniformLocation(diceProgram, "uModel")
        val texLoc = GLES30.glGetUniformLocation(diceProgram, "uTexture")
        val dimLoc = GLES30.glGetUniformLocation(diceProgram, "uDim")
        val eyeLoc = GLES30.glGetUniformLocation(diceProgram, "uCameraPos")
        GLES30.glUniform3f(eyeLoc, cameraEye.x, cameraEye.y, cameraEye.z)

        val keptIdx = keptGroupIndexFilter
        var lastKind: PhysicalDieKind? = null

        for (body in bodies) {
            val kind = body.spec.physicalKind
            val (vbo, vertCount) = dieVbos[kind] ?: continue
            val texId = dieTextures[kind] ?: continue

            if (kind != lastKind) {
                bindPosNormUv(vbo)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
                GLES30.glUniform1i(texLoc, 0)
                lastKind = kind
            }

            val model = body.orientation.toMat4(body.position)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
            GLES30.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
            GLES30.glUniformMatrix4fv(modelLoc, 1, false, model, 0)

            val dimFactor = if (keptIdx != null && body.spec.groupIndex != keptIdx) 0.55f else 0.0f
            GLES30.glUniform1f(dimLoc, dimFactor)

            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertCount)
        }
    }

    private fun bindPosNormUv(vbo: Int) {
        val stride = 8 * 4
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
    }

    private fun intersectFloor(invVp: FloatArray, ndcX: Float, ndcY: Float): Vec3 {
        val near = FloatArray(4)
        val far = FloatArray(4)
        Matrix.multiplyMV(near, 0, invVp, 0, floatArrayOf(ndcX, ndcY, -1f, 1f), 0)
        Matrix.multiplyMV(far, 0, invVp, 0, floatArrayOf(ndcX, ndcY, 1f, 1f), 0)
        val p0 = Vec3(near[0] / near[3], near[1] / near[3], near[2] / near[3])
        val p1 = Vec3(far[0] / far[3], far[1] / far[3], far[2] / far[3])
        val t = (-p0.y) / (p1.y - p0.y).coerceAtMost(-1e-4f)
        return p0 + (p1 - p0) * t
    }

    private fun createFloatVbo(data: FloatArray): Int {
        val buffer: FloatBuffer = ByteBuffer
            .allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
        buffer.position(0)

        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, buffer, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return ids[0]
    }

    private fun uploadBitmapTexture(bitmap: android.graphics.Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return ids[0]
    }

    private fun compileProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile error: ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    private fun buildTrayFloorVertices(): FloatArray = floatArrayOf(
        -1f, 0f, -1f, 0f, 1f, 0f, 0f, 0f,
        -1f, 0f, 1f, 0f, 1f, 0f, 0f, 1f,
        1f, 0f, 1f, 0f, 1f, 0f, 1f, 1f,

        -1f, 0f, -1f, 0f, 1f, 0f, 0f, 0f,
        1f, 0f, 1f, 0f, 1f, 0f, 1f, 1f,
        1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f
    )

    private fun buildUnitCubeVertices(): FloatArray {
        fun quad(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            dx: Float, dy: Float, dz: Float,
            nx: Float, ny: Float, nz: Float
        ) = floatArrayOf(
            ax, ay, az, nx, ny, nz, 0f, 0f,
            bx, by, bz, nx, ny, nz, 0f, 1f,
            cx, cy, cz, nx, ny, nz, 1f, 1f,
            ax, ay, az, nx, ny, nz, 0f, 0f,
            cx, cy, cz, nx, ny, nz, 1f, 1f,
            dx, dy, dz, nx, ny, nz, 1f, 0f
        )
        return floatArrayOf(
            // Top (+Y)
            *quad(-1f, 1f, -1f, -1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, -1f, 0f, 1f, 0f),
            // Bottom (-Y)
            *quad(-1f, -1f, 1f, -1f, -1f, -1f, 1f, -1f, -1f, 1f, -1f, 1f, 0f, -1f, 0f),
            // Front (+Z)
            *quad(-1f, 1f, 1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f, 1f, 1f, 0f, 0f, 1f),
            // Back (-Z)
            *quad(1f, 1f, -1f, 1f, -1f, -1f, -1f, -1f, -1f, -1f, 1f, -1f, 0f, 0f, -1f),
            // Right (+X)
            *quad(1f, 1f, 1f, 1f, -1f, 1f, 1f, -1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f),
            // Left (-X)
            *quad(-1f, 1f, -1f, -1f, -1f, -1f, -1f, -1f, 1f, -1f, 1f, 1f, -1f, 0f, 0f)
        )
    }

    companion object {
        private const val TAG = "DiceRollerGL"

        private const val DICE_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUV;

            uniform mat4 uMVP;
            uniform mat4 uModel;

            out vec3 vWorldPos;
            out vec3 vWorldNormal;
            out vec2 vUV;

            void main() {
                vec4 world = uModel * vec4(aPos, 1.0);
                vWorldPos = world.xyz;
                vWorldNormal = mat3(uModel) * aNormal;
                vUV = aUV;
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """

        private const val DICE_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;

            in vec3 vWorldPos;
            in vec3 vWorldNormal;
            in vec2 vUV;

            uniform sampler2D uTexture;
            uniform vec3 uCameraPos;
            uniform float uDim;

            out vec4 fragColor;

            void main() {
                vec3 tex = texture(uTexture, vUV).rgb;
                vec3 N = normalize(vWorldNormal);
                vec3 L1 = normalize(vec3(0.35, 1.0, 0.45));
                vec3 L2 = normalize(vec3(-0.6, 0.45, -0.4));
                vec3 V = normalize(uCameraPos - vWorldPos);
                vec3 H = normalize(L1 + V);

                float diff1 = max(dot(N, L1), 0.0);
                float diff2 = max(dot(N, L2), 0.0) * 0.25;
                float spec = pow(max(dot(N, H), 0.0), 36.0) * 0.28;
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.12;

                vec3 lit = tex * (0.42 + diff1 * 0.68 + diff2) + vec3(spec + rim);
                float luma = dot(lit, vec3(0.299, 0.587, 0.114));
                vec3 dimmed = mix(lit, vec3(luma) * 0.65, uDim);
                fragColor = vec4(dimmed, 1.0);
            }
        """

        private const val TRAY_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUV;

            uniform mat4 uMVP;
            uniform mat4 uModel;

            out vec3 vNormal;
            out vec2 vUV;

            void main() {
                vNormal = mat3(uModel) * aNormal;
                vUV = aUV;
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """

        private const val TRAY_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;

            in vec3 vNormal;
            in vec2 vUV;

            uniform sampler2D uTexture;
            uniform int uUseTexture;
            uniform vec3 uSolidColor;

            out vec4 fragColor;

            void main() {
                vec3 base = (uUseTexture == 1) ? texture(uTexture, vUV).rgb : uSolidColor;
                vec3 N = normalize(vNormal);
                vec3 L = normalize(vec3(0.3, 1.0, 0.4));
                float diff = max(dot(N, L), 0.0);
                vec3 lit = base * (0.55 + diff * 0.50);
                fragColor = vec4(lit, 1.0);
            }
        """

        private const val SHADOW_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUV;

            uniform mat4 uMVP;
            out vec2 vUV;

            void main() {
                vUV = aUV;
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """

        private const val SHADOW_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;

            in vec2 vUV;
            uniform float uAlpha;
            out vec4 fragColor;

            void main() {
                vec2 d = (vUV - vec2(0.5)) * 2.0;
                float r = length(d);
                float falloff = smoothstep(1.0, 0.15, r);
                fragColor = vec4(0.0, 0.0, 0.0, falloff * uAlpha);
            }
        """
    }
}
