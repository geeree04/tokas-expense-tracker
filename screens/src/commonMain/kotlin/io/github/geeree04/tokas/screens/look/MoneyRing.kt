package io.github.geeree04.tokas.screens.look

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

private const val DESIGN_SIZE = 290f
private const val RADIUS = 128f
private const val BOWL_RADIUS = 112f
private const val WAVE_LENGTH = 195f
private const val GAP_DEGREES = 1.4f

private val Track = Color(0xFF2F1D60)
private val Bowl = Color(0xFF1C0F40)
private val LiquidBack = Color(0xFF6B3FD6)
private val LiquidTop = Color(0xFFA86BFF)
private val LiquidBottom = Color(0xFF5A2FD0)

/** @param share of the whole ring, from 0 to 1 */
internal data class RingPart(val share: Float, val color: Color)

/**
 * The ring of the night look. Its parts show where the money went, and the liquid inside is the
 * money that is left.
 *
 * @param left how full the bowl is, from 0 to 1
 */
@Composable
internal fun MoneyRing(parts: List<RingPart>, left: Float, modifier: Modifier = Modifier) {
    val time by rememberMotion()
    val level = left.coerceIn(0f, 1f)
    val back = remember(level) { liquid(level, height = 5f, raised = 5f) }
    val front = remember(level) { liquid(level, height = 6f, raised = 0f) }
    val bowl = remember {
        Path().apply {
            addOval(Rect(Offset(DESIGN_SIZE / 2, DESIGN_SIZE / 2), BOWL_RADIUS))
        }
    }

    Canvas(modifier) {
        scale(size.minDimension / DESIGN_SIZE, pivot = Offset.Zero) {
            val centre = Offset(DESIGN_SIZE / 2, DESIGN_SIZE / 2)
            val corner = centre - Offset(RADIUS, RADIUS)
            val square = Size(RADIUS * 2, RADIUS * 2)
            val band = Stroke(width = 22f)

            drawCircle(Track, RADIUS, centre, style = band)
            var start = -90f
            for (part in parts) {
                val sweep = part.share * 360
                if (sweep > GAP_DEGREES) {
                    drawArc(
                        part.color, start, sweep - GAP_DEGREES, false, corner, square, style = band,
                    )
                }
                start += sweep
            }

            drawCircle(Bowl, BOWL_RADIUS, centre)
            if (level > 0f) {
                clipPath(bowl) {
                    translate(left = -WAVE_LENGTH * (1 - around(time, 4f))) {
                        drawPath(back, LiquidBack)
                    }
                    translate(left = -WAVE_LENGTH * around(time, 4f)) {
                        drawPath(
                            front,
                            Brush.verticalGradient(
                                listOf(LiquidTop, LiquidBottom),
                                startY = surface(level),
                                endY = DESIGN_SIZE,
                            ),
                        )
                    }
                }
            }
            drawArc(
                Color.White, -90f + 360 * around(time, 8f), 25.5f, false, corner, square,
                alpha = 0.55f, style = Stroke(width = 5f, cap = StrokeCap.Round),
            )
        }
    }
}

private fun surface(level: Float): Float =
    DESIGN_SIZE / 2 + BOWL_RADIUS - 2 * BOWL_RADIUS * level

private fun liquid(level: Float, height: Float, raised: Float) = Path().apply {
    moveTo(0f, surface(level) - raised)
    repeat(3) {
        relativeQuadraticTo(WAVE_LENGTH / 4, -height * 2, WAVE_LENGTH / 2, 0f)
        relativeQuadraticTo(WAVE_LENGTH / 4, height * 2, WAVE_LENGTH / 2, 0f)
    }
    lineTo(WAVE_LENGTH * 3, DESIGN_SIZE)
    lineTo(0f, DESIGN_SIZE)
    close()
}
