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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs

/**
 * OpenGL ES 3.0 renderer for boardless 3D polyhedral dice with soft ground shadows
 * seamlessly matching the active Material theme background.
 */
class DiceGLRenderer(
    private val physics: DicePhysicsEngine,
    private val onSettledCallback: (Map<Int, Int>) -> Unit
) : GLSurfaceView.Renderer {

    private val lock = Any()

    private var currentDiceTheme: DiceTheme = DiceTheme.OBSIDIAN_GOLD
    private var texturesDirty = true

    @Volatile
    private var bgR: Float = 0.067f

    @Volatile
    private var bgG: Float = 0.075f

    @Volatile
    private var bgB: Float = 0.094f

    @Volatile
    private var isDarkBackground: Boolean = true

    @Volatile
    private var keptGroupIndexFilter: Int? = null

    private var diceProgram = 0
    private var shadowProgram = 0

    private val dieVbos = mutableMapOf<PhysicalDieKind, Pair<Int, Int>>()
    private val dieTextures = mutableMapOf<PhysicalDieKind, Int>()
    private var shadowQuadVbo = 0

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameNs = 0L

    private val cameraEye = Vec3(0f, 10.0f, 3.4f)
    private val cameraTarget = Vec3(0f, 0f, 0.25f)

    init {
        physics.onAllSettled = { results ->
            onSettledCallback(results)
        }
    }

    fun setBackgroundColor(r: Float, g: Float, b: Float, isDark: Boolean) {
        bgR = r
        bgG = g
        bgB = b
        isDarkBackground = isDark
    }

    fun updateVisualSettings(
        diceTheme: DiceTheme,
        rollSpeed: RollSpeed
    ) {
        synchronized(lock) {
            if (currentDiceTheme != diceTheme) {
                currentDiceTheme = diceTheme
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
        GLES30.glClearColor(bgR, bgG, bgB, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        diceProgram = compileProgram(DICE_VERTEX_SHADER, DICE_FRAGMENT_SHADER)
        shadowProgram = compileProgram(SHADOW_VERTEX_SHADER, SHADOW_FRAGMENT_SHADER)

        dieVbos.clear()
        for (kind in PhysicalDieKind.entries) {
            val mesh = PolyhedronBuilder.get(kind)
            val vbo = createFloatVbo(mesh.vertexData)
            dieVbos[kind] = vbo to mesh.vertexCount
        }

        shadowQuadVbo = createFloatVbo(buildShadowQuadVertices())

        dieTextures.clear()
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

        // Invisible screen-edge bounds keeping dice cleanly between top HUD and bottom dock
        val invVp = FloatArray(16)
        if (Matrix.invertM(invVp, 0, vpMatrix, 0)) {
            val tl = intersectFloor(invVp, -0.88f, 0.72f)
            val br = intersectFloor(invVp, 0.88f, -0.58f)
            val halfW = minOf(abs(tl.x), abs(br.x)).coerceIn(2.0f, 5.5f)
            val halfD = minOf(abs(tl.z), abs(br.z)).coerceIn(2.2f, 5.5f)
            synchronized(lock) {
                physics.setTrayBounds(halfW, halfD)
                if (!physics.isRolling && physics.bodies.isNotEmpty()) {
                    val existingSpecs = physics.bodies.map { it.spec }
                    physics.placeShowcase(existingSpecs)
                }
            }
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs).coerceAtLeast(0L) / 1_000_000_000.0).toFloat()
        lastFrameNs = now

        val bodiesSnapshot: List<DieBody>
        val themeToLoad: DiceTheme?

        synchronized(lock) {
            physics.step(dt)
            bodiesSnapshot = physics.bodies.map { it.copy() }
            if (texturesDirty) {
                themeToLoad = currentDiceTheme
                texturesDirty = false
            } else {
                themeToLoad = null
            }
        }

        if (themeToLoad != null) {
            rebuildTextures(themeToLoad)
        }

        GLES30.glClearColor(bgR, bgG, bgB, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        drawShadows(bodiesSnapshot)
        drawDice(bodiesSnapshot)
    }

    private fun rebuildTextures(theme: DiceTheme) {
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

    private fun drawShadows(bodies: List<DieBody>) {
        if (bodies.isEmpty()) return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        GLES30.glUseProgram(shadowProgram)
        val mvpLoc = GLES30.glGetUniformLocation(shadowProgram, "uMVP")
        val alphaLoc = GLES30.glGetUniformLocation(shadowProgram, "uAlpha")
        val baseShadowAlpha = if (isDarkBackground) 0.36f else 0.16f

        bindPosNormUv(shadowQuadVbo)
        for (body in bodies) {
            val r = body.effectiveRadius
            val heightFactor = (1f - body.position.y * 0.14f).coerceIn(0.32f, 1f)
            val scale = r * (1.06f + body.position.y * 0.08f)
            val shadowModel = FloatArray(16)
            Matrix.setIdentityM(shadowModel, 0)
            Matrix.translateM(shadowModel, 0, body.position.x + 0.08f, 0.005f, body.position.z + 0.10f)
            Matrix.scaleM(shadowModel, 0, scale, 1f, scale)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, shadowModel, 0)
            GLES30.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
            GLES30.glUniform1f(alphaLoc, baseShadowAlpha * heightFactor)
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
            if (body.scale != 1f) {
                Matrix.scaleM(model, 0, body.scale, body.scale, body.scale)
            }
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

    private fun buildShadowQuadVertices(): FloatArray = floatArrayOf(
        -1f, 0f, -1f, 0f, 1f, 0f, 0f, 0f,
        -1f, 0f, 1f, 0f, 1f, 0f, 0f, 1f,
        1f, 0f, 1f, 0f, 1f, 0f, 1f, 1f,

        -1f, 0f, -1f, 0f, 1f, 0f, 0f, 0f,
        1f, 0f, 1f, 0f, 1f, 0f, 1f, 1f,
        1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f
    )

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

                float diff1 = max(dot(N, L1), 0.0) * 0.58;
                float diff2 = max(dot(N, L2), 0.0) * 0.22;
                float spec = pow(max(dot(N, H), 0.0), 42.0) * 0.20;
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.10;

                vec3 lit = tex * (0.50 + diff1 + diff2) + vec3(spec + rim);
                float luma = dot(lit, vec3(0.299, 0.587, 0.114));
                vec3 dimmed = mix(lit, vec3(luma) * 0.65, uDim);
                fragColor = vec4(dimmed, 1.0);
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
