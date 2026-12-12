package com.lukasschwei.diceroller.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import com.lukasschwei.diceroller.model.DiceTheme
import com.lukasschwei.diceroller.model.PhysicalDieKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

data class DiePalette(
    val faceCenterColor: Int,
    val faceEdgeColor: Int,
    val bevelColor: Int,
    val textColor: Int,
    val accentTextColor: Int
)

/**
 * Generates crisp high-DPI texture atlases with uniform typography and clean satin bevels
 * across all polyhedral dice (d4 through d100).
 */
object DiceAtlasGenerator {

    fun paletteFor(theme: DiceTheme, kind: PhysicalDieKind): DiePalette {
        if (kind == PhysicalDieKind.D10_TENS && theme != DiceTheme.PER_DIE_COLOR) {
            return DiePalette(
                faceCenterColor = Color.rgb(38, 48, 72),
                faceEdgeColor = Color.rgb(30, 38, 58),
                bevelColor = Color.rgb(112, 142, 204),
                textColor = Color.rgb(248, 222, 140),
                accentTextColor = Color.rgb(156, 218, 255)
            )
        }
        return when (theme) {
            DiceTheme.OBSIDIAN_GOLD -> DiePalette(
                faceCenterColor = Color.rgb(42, 46, 58),
                faceEdgeColor = Color.rgb(33, 36, 46),
                bevelColor = Color.rgb(198, 162, 86),
                textColor = Color.rgb(250, 222, 138),
                accentTextColor = Color.rgb(255, 244, 198)
            )
            DiceTheme.CRIMSON_VELVET -> DiePalette(
                faceCenterColor = Color.rgb(126, 28, 42),
                faceEdgeColor = Color.rgb(100, 20, 32),
                bevelColor = Color.rgb(220, 176, 106),
                textColor = Color.rgb(252, 236, 198),
                accentTextColor = Color.rgb(255, 255, 255)
            )
            DiceTheme.EMERALD_JADE -> DiePalette(
                faceCenterColor = Color.rgb(24, 102, 78),
                faceEdgeColor = Color.rgb(18, 82, 62),
                bevelColor = Color.rgb(162, 220, 188),
                textColor = Color.rgb(240, 254, 245),
                accentTextColor = Color.rgb(255, 234, 152)
            )
            DiceTheme.ARCANE_INDIGO -> DiePalette(
                faceCenterColor = Color.rgb(62, 48, 124),
                faceEdgeColor = Color.rgb(48, 36, 98),
                bevelColor = Color.rgb(160, 178, 255),
                textColor = Color.rgb(238, 246, 255),
                accentTextColor = Color.rgb(255, 218, 126)
            )
            DiceTheme.CLASSIC_IVORY -> DiePalette(
                faceCenterColor = Color.rgb(246, 241, 228),
                faceEdgeColor = Color.rgb(226, 218, 200),
                bevelColor = Color.rgb(172, 158, 134),
                textColor = Color.rgb(32, 28, 26),
                accentTextColor = Color.rgb(184, 38, 38)
            )
            DiceTheme.PER_DIE_COLOR -> when (kind) {
                PhysicalDieKind.D4 -> DiePalette(
                    Color.rgb(184, 60, 54), Color.rgb(152, 44, 40), Color.rgb(244, 162, 150),
                    Color.WHITE, Color.rgb(255, 236, 160)
                )
                PhysicalDieKind.D6 -> DiePalette(
                    Color.rgb(212, 126, 38), Color.rgb(176, 100, 26), Color.rgb(252, 202, 132),
                    Color.WHITE, Color.rgb(255, 246, 206)
                )
                PhysicalDieKind.D8 -> DiePalette(
                    Color.rgb(40, 140, 88), Color.rgb(30, 114, 70), Color.rgb(142, 228, 182),
                    Color.WHITE, Color.rgb(255, 238, 156)
                )
                PhysicalDieKind.D10, PhysicalDieKind.D10_UNITS -> DiePalette(
                    Color.rgb(36, 122, 180), Color.rgb(26, 96, 146), Color.rgb(146, 210, 250),
                    Color.WHITE, Color.rgb(255, 238, 156)
                )
                PhysicalDieKind.D10_TENS -> DiePalette(
                    Color.rgb(26, 82, 132), Color.rgb(18, 62, 104), Color.rgb(132, 192, 244),
                    Color.rgb(252, 226, 146), Color.WHITE
                )
                PhysicalDieKind.D12 -> DiePalette(
                    Color.rgb(120, 66, 170), Color.rgb(94, 48, 138), Color.rgb(208, 164, 246),
                    Color.WHITE, Color.rgb(255, 232, 156)
                )
                PhysicalDieKind.D20 -> DiePalette(
                    Color.rgb(42, 46, 58), Color.rgb(32, 35, 46), Color.rgb(228, 184, 88),
                    Color.rgb(250, 222, 138), Color.rgb(255, 246, 206)
                )
                PhysicalDieKind.D100 -> DiePalette(
                    Color.rgb(168, 46, 94), Color.rgb(134, 34, 74), Color.rgb(244, 152, 188),
                    Color.WHITE, Color.rgb(255, 234, 156)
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
        val cleanTypeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(
                165,
                Color.red(palette.bevelColor),
                Color.green(palette.bevelColor),
                Color.blue(palette.bevelColor)
            )
            strokeJoin = Paint.Join.ROUND
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = cleanTypeface
            color = palette.textColor
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = cleanTypeface
            color = Color.argb(85, 0, 0, 0)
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

            // Clean satin face fill (subtle gradient so edges never turn muddy)
            fillPaint.shader = RadialGradient(
                cx, cy, cellMin * 0.55f,
                palette.faceCenterColor, palette.faceEdgeColor,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(ox, oy, ox + cellW, oy + cellH, fillPaint)

            // Exact inscribed-circle radius around (cx, cy) for proportional bevel & typography
            val rIn = inscribedRadiusPx(face.polygonLocal2D, ox, oy, cellW, cellH, cx, cy)
            strokePaint.strokeWidth = (rIn * 0.065f).coerceIn(1.6f, 4.2f)

            val path = Path()
            face.polygonLocal2D.forEachIndexed { idx, p ->
                val ix = ox + (0.5f + (p.x - 0.5f) * 0.945f) * cellW
                val iy = oy + (0.5f + (p.y - 0.5f) * 0.945f) * cellH
                if (idx == 0) path.moveTo(ix, iy) else path.lineTo(ix, iy)
            }
            path.close()
            canvas.drawPath(path, strokePaint)

            if (mesh.isTetrahedron && face.cornerLabels.isNotEmpty()) {
                val fontSize = cellMin * 0.22f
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
                val isMaxFace = (
                    face.value == mesh.kind.sides &&
                        mesh.kind != PhysicalDieKind.D10_TENS &&
                        mesh.kind != PhysicalDieKind.D10_UNITS
                    )

                var fontSize = when {
                    label.length >= 3 -> rIn * 0.84f
                    label.length == 2 -> rIn * 1.04f
                    else -> rIn * 1.20f
                }
                textPaint.textSize = fontSize
                val measuredW = textPaint.measureText(label)
                val maxAllowedW = rIn * 1.54f
                if (measuredW > maxAllowedW && measuredW > 1f) {
                    fontSize *= (maxAllowedW / measuredW)
                    textPaint.textSize = fontSize
                }
                shadowPaint.textSize = fontSize
                textPaint.color = if (isMaxFace) palette.accentTextColor else palette.textColor
                underlinePaint.color = textPaint.color

                val fm = textPaint.fontMetrics
                val baseline = cy - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(label, cx, baseline + 1.5f, shadowPaint)
                canvas.drawText(label, cx, baseline, textPaint)

                // Orientation underline for 6 and 9 on multi-sided dice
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

    private fun inscribedRadiusPx(
        polyLocal: List<Vec2>,
        ox: Float,
        oy: Float,
        cellW: Float,
        cellH: Float,
        cx: Float,
        cy: Float
    ): Float {
        if (polyLocal.size < 3) return minOf(cellW, cellH) * 0.3f
        var minDist = Float.POSITIVE_INFINITY
        for (i in polyLocal.indices) {
            val p1 = polyLocal[i]
            val p2 = polyLocal[(i + 1) % polyLocal.size]
            val ax = ox + p1.x * cellW
            val ay = oy + p1.y * cellH
            val bx = ox + p2.x * cellW
            val by = oy + p2.y * cellH
            val edgeLen = hypot((bx - ax).toDouble(), (by - ay).toDouble()).toFloat()
            if (edgeLen > 1e-3f) {
                val dist = abs((bx - ax) * (cy - ay) - (by - ay) * (cx - ax)) / edgeLen
                if (dist < minDist) minDist = dist
            }
        }
        return minDist.coerceAtLeast(minOf(cellW, cellH) * 0.18f)
    }
}
