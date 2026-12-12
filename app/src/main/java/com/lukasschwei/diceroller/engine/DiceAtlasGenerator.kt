package com.lukasschwei.diceroller.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import com.lukasschwei.diceroller.model.DiceTheme
import com.lukasschwei.diceroller.model.PhysicalDieKind
import kotlin.math.PI
import kotlin.math.atan2

data class DiePalette(
    val faceCenterColor: Int,
    val faceEdgeColor: Int,
    val bevelColor: Int,
    val textColor: Int,
    val accentTextColor: Int
)

/**
 * Generates crisp high-DPI texture atlases for polyhedral dice faces.
 */
object DiceAtlasGenerator {

    fun paletteFor(theme: DiceTheme, kind: PhysicalDieKind): DiePalette {
        // Distinguish the tens die from the units die in 2×d10 percentile mode
        if (kind == PhysicalDieKind.D10_TENS && theme != DiceTheme.PER_DIE_COLOR) {
            return DiePalette(
                faceCenterColor = Color.rgb(34, 44, 68),
                faceEdgeColor = Color.rgb(18, 24, 38),
                bevelColor = Color.rgb(90, 120, 180),
                textColor = Color.rgb(245, 214, 122),
                accentTextColor = Color.rgb(140, 210, 255)
            )
        }
        return when (theme) {
            DiceTheme.OBSIDIAN_GOLD -> DiePalette(
                faceCenterColor = Color.rgb(42, 46, 58),
                faceEdgeColor = Color.rgb(20, 22, 29),
                bevelColor = Color.rgb(182, 146, 72),
                textColor = Color.rgb(247, 214, 128),
                accentTextColor = Color.rgb(255, 240, 185)
            )
            DiceTheme.CRIMSON_VELVET -> DiePalette(
                faceCenterColor = Color.rgb(122, 24, 38),
                faceEdgeColor = Color.rgb(66, 12, 22),
                bevelColor = Color.rgb(212, 165, 92),
                textColor = Color.rgb(252, 232, 188),
                accentTextColor = Color.rgb(255, 255, 255)
            )
            DiceTheme.EMERALD_JADE -> DiePalette(
                faceCenterColor = Color.rgb(22, 94, 72),
                faceEdgeColor = Color.rgb(12, 52, 40),
                bevelColor = Color.rgb(154, 214, 182),
                textColor = Color.rgb(236, 252, 242),
                accentTextColor = Color.rgb(255, 228, 138)
            )
            DiceTheme.ARCANE_INDIGO -> DiePalette(
                faceCenterColor = Color.rgb(58, 44, 118),
                faceEdgeColor = Color.rgb(30, 22, 68),
                bevelColor = Color.rgb(148, 168, 255),
                textColor = Color.rgb(232, 242, 255),
                accentTextColor = Color.rgb(255, 210, 115)
            )
            DiceTheme.CLASSIC_IVORY -> DiePalette(
                faceCenterColor = Color.rgb(246, 240, 226),
                faceEdgeColor = Color.rgb(212, 200, 178),
                bevelColor = Color.rgb(168, 152, 128),
                textColor = Color.rgb(36, 32, 30),
                accentTextColor = Color.rgb(182, 42, 42)
            )
            DiceTheme.PER_DIE_COLOR -> when (kind) {
                PhysicalDieKind.D4 -> DiePalette(
                    Color.rgb(184, 58, 52), Color.rgb(112, 28, 26), Color.rgb(240, 148, 134),
                    Color.WHITE, Color.rgb(255, 232, 150)
                )
                PhysicalDieKind.D6 -> DiePalette(
                    Color.rgb(214, 126, 36), Color.rgb(138, 72, 14), Color.rgb(252, 198, 120),
                    Color.WHITE, Color.rgb(255, 245, 200)
                )
                PhysicalDieKind.D8 -> DiePalette(
                    Color.rgb(38, 136, 86), Color.rgb(18, 82, 50), Color.rgb(132, 224, 174),
                    Color.WHITE, Color.rgb(255, 235, 145)
                )
                PhysicalDieKind.D10, PhysicalDieKind.D10_UNITS -> DiePalette(
                    Color.rgb(34, 118, 176), Color.rgb(18, 66, 108), Color.rgb(136, 204, 248),
                    Color.WHITE, Color.rgb(255, 235, 145)
                )
                PhysicalDieKind.D10_TENS -> DiePalette(
                    Color.rgb(22, 76, 124), Color.rgb(12, 42, 76), Color.rgb(120, 186, 242),
                    Color.rgb(250, 222, 136), Color.WHITE
                )
                PhysicalDieKind.D12 -> DiePalette(
                    Color.rgb(118, 62, 168), Color.rgb(66, 32, 104), Color.rgb(202, 156, 244),
                    Color.WHITE, Color.rgb(255, 228, 145)
                )
                PhysicalDieKind.D20 -> DiePalette(
                    Color.rgb(40, 44, 56), Color.rgb(18, 20, 28), Color.rgb(228, 182, 82),
                    Color.rgb(248, 218, 130), Color.rgb(255, 244, 200)
                )
                PhysicalDieKind.D100 -> DiePalette(
                    Color.rgb(168, 42, 92), Color.rgb(96, 20, 52), Color.rgb(242, 142, 182),
                    Color.WHITE, Color.rgb(255, 230, 145)
                )
            }
        }
    }

    fun generateAtlas(mesh: PolyhedronMesh, theme: DiceTheme): Bitmap {
        val size = mesh.atlasSizePx
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = paletteFor(theme, mesh.kind)
        canvas.drawColor(palette.faceEdgeColor)

        val cellW = size.toFloat() / mesh.atlasCols.toFloat()
        val cellH = size.toFloat() / mesh.atlasRows.toFloat()
        val cellMin = minOf(cellW, cellH)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = palette.bevelColor
            strokeWidth = (cellMin * 0.025f).coerceAtLeast(1.8f)
            strokeJoin = Paint.Join.ROUND
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = palette.textColor
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.argb(110, 0, 0, 0)
        }
        val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = palette.textColor
        }

        for (face in mesh.faces) {
            val ox = face.cellCol * cellW
            val oy = face.cellRow * cellH
            val cx = ox + cellW * 0.5f
            val cy = oy + cellH * 0.5f

            // Fill entire cell with subtle edge gradient to prevent texture bleeding along polygon seams
            fillPaint.shader = RadialGradient(
                cx, cy, cellMin * 0.62f,
                palette.faceCenterColor, palette.faceEdgeColor,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(ox, oy, ox + cellW, oy + cellH, fillPaint)

            // Draw exact polygon bevel outline
            val path = Path()
            face.polygonLocal2D.forEachIndexed { idx, p ->
                // Shrink slightly inward for crisp edge frame
                val ix = ox + (0.5f + (p.x - 0.5f) * 0.94f) * cellW
                val iy = oy + (0.5f + (p.y - 0.5f) * 0.94f) * cellH
                if (idx == 0) path.moveTo(ix, iy) else path.lineTo(ix, iy)
            }
            path.close()
            canvas.drawPath(path, strokePaint)

            if (mesh.isTetrahedron && face.cornerLabels.isNotEmpty()) {
                val fontSize = cellMin * 0.165f
                textPaint.textSize = fontSize
                shadowPaint.textSize = fontSize
                val fm = textPaint.fontMetrics
                val textBaselineOffset = -(fm.ascent + fm.descent) * 0.5f

                for (corner in face.cornerLabels) {
                    val px = ox + corner.localPos.x * cellW
                    val py = oy + corner.localPos.y * cellH
                    val dx = corner.localPos.x - 0.5f
                    val dy = corner.localPos.y - 0.5f
                    val angleDeg = (atan2(dx.toDouble(), (-dy).toDouble()) * 180.0 / PI).toFloat()

                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(angleDeg)
                    canvas.drawText(corner.label, 0f, textBaselineOffset + 1.5f, shadowPaint)
                    canvas.drawText(corner.label, 0f, textBaselineOffset, textPaint)
                    canvas.restore()
                }
            } else {
                val label = face.label
                val isMaxFace = (face.value == mesh.kind.sides && mesh.kind != PhysicalDieKind.D10_TENS && mesh.kind != PhysicalDieKind.D10_UNITS)
                val fontScale = when {
                    mesh.kind == PhysicalDieKind.D100 && label.length >= 3 -> 0.25f
                    mesh.kind == PhysicalDieKind.D100 -> 0.31f
                    mesh.kind == PhysicalDieKind.D20 && label.length >= 2 -> 0.30f
                    mesh.kind == PhysicalDieKind.D20 -> 0.35f
                    mesh.kind == PhysicalDieKind.D12 && label.length >= 2 -> 0.33f
                    mesh.kind == PhysicalDieKind.D10_TENS -> 0.30f
                    label.length >= 2 -> 0.34f
                    else -> 0.42f
                }
                val fontSize = cellMin * fontScale
                textPaint.textSize = fontSize
                shadowPaint.textSize = fontSize
                textPaint.color = if (isMaxFace) palette.accentTextColor else palette.textColor
                underlinePaint.color = textPaint.color

                val fm = textPaint.fontMetrics
                val baseline = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(label, cx, baseline + 2f, shadowPaint)
                canvas.drawText(label, cx, baseline, textPaint)

                // Orientation dot/underline for 6 and 9 on multi-sided dice
                val needsUnderline = (label == "6" || label == "9") && mesh.kind != PhysicalDieKind.D6
                if (needsUnderline) {
                    val halfW = fontSize * 0.24f
                    val uy = baseline + fontSize * 0.14f
                    underlinePaint.strokeWidth = (fontSize * 0.085f).coerceAtLeast(1.8f)
                    canvas.drawLine(cx - halfW, uy, cx + halfW, uy, underlinePaint)
                }
            }
        }
        return bitmap
    }

    /**
     * Generates a subtle procedural tray floor texture for the selected [TraySurface].
     */
    fun generateTrayTexture(surface: com.lukasschwei.diceroller.model.TraySurface): Bitmap {
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val (c1, c2, grainAlpha) = when (surface) {
            com.lukasschwei.diceroller.model.TraySurface.DARK_FELT ->
                Triple(Color.rgb(24, 52, 42), Color.rgb(14, 32, 26), 14)
            com.lukasschwei.diceroller.model.TraySurface.WALNUT_WOOD ->
                Triple(Color.rgb(74, 46, 30), Color.rgb(46, 26, 16), 20)
            com.lukasschwei.diceroller.model.TraySurface.SLATE_STONE ->
                Triple(Color.rgb(38, 44, 54), Color.rgb(22, 26, 34), 16)
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f, size * 0.5f, size * 0.72f,
                c1, c2, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        // Subtle deterministic grain / wood streaks
        val grainPaint = Paint().apply {
            color = Color.argb(grainAlpha, 255, 255, 255)
            strokeWidth = 1.2f
        }
        var seed = 1337L
        fun nextRand(): Float {
            seed = (seed * 1664525L + 1013904223L) and 0xFFFFFFFFL
            return seed.toFloat() / 0xFFFFFFFFL.toFloat()
        }

        if (surface == com.lukasschwei.diceroller.model.TraySurface.WALNUT_WOOD) {
            for (i in 0 until 90) {
                val y = nextRand() * size
                grainPaint.color = Color.argb(18, 20, 10, 4)
                grainPaint.strokeWidth = 1f + nextRand() * 2.5f
                canvas.drawLine(0f, y, size.toFloat(), y + (nextRand() - 0.5f) * 14f, grainPaint)
            }
        } else {
            for (i in 0 until 1800) {
                val x = nextRand() * size
                val y = nextRand() * size
                grainPaint.color = if (i % 2 == 0) Color.argb(grainAlpha, 255, 255, 255) else Color.argb(grainAlpha, 0, 0, 0)
                canvas.drawPoint(x, y, grainPaint)
            }
        }

        // Subtle inner rim vignette
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 18f
            shader = LinearGradient(
                0f, 0f, 0f, size.toFloat(),
                Color.argb(60, 0, 0, 0), Color.argb(60, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), rimPaint)
        return bitmap
    }
}
