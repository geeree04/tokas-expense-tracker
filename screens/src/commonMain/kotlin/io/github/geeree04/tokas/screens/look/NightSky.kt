package io.github.geeree04.tokas.screens.look

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale

private const val DESIGN_WIDTH = 390f
private const val DESIGN_HEIGHT = 844f

internal val NightTop = Color(0xFF5A2FB0)
internal val NightMiddle = Color(0xFF34197A)
internal val NightBottom = Color(0xFF170C33)

internal data class Star(val x: Float, val y: Float, val radius: Float)

/** The first stars, above the lagoon at twilight. */
internal val SceneStars = listOf(
    Star(34f, 14f, 1.3f),
    Star(120f, 74f, 1.2f),
    Star(182f, 20f, 1.6f),
    Star(236f, 72f, 1.2f),
    Star(352f, 112f, 1.5f),
    Star(262f, 34f, 1.1f),
    Star(356f, 84f, 1.2f),
    Star(206f, 96f, 1.3f),
    Star(300f, 76f, 1.2f),
)

private val NightStars = listOf(
    Star(30f, 92f, 1.6f),
    Star(74f, 132f, 1.1f),
    Star(22f, 190f, 1.3f),
    Star(48f, 262f, 1.1f),
    Star(352f, 98f, 1.4f),
    Star(330f, 140f, 1.1f),
    Star(368f, 206f, 1.5f),
    Star(346f, 300f, 1.2f),
    Star(24f, 340f, 1.4f),
    Star(196f, 16f, 1.2f),
    Star(250f, 74f, 1.1f),
    Star(130f, 76f, 1.3f),
    Star(366f, 372f, 1.2f),
)

/** Twinkling stars. A wide window gets the same pattern again, side by side. */
internal fun DrawScope.drawStars(
    stars: List<Star>,
    width: Float,
    time: Float,
    alpha: Float = 1f,
) {
    if (alpha <= 0f) return
    var left = 0f
    while (left < width) {
        stars.forEachIndexed { i, star ->
            val seconds = when (i % 3) {
                0 -> 2f
                1 -> 4f
                else -> 1f
            }
            val twinkle = 0.25f + 0.75f * backAndForth(time, seconds, delay = i % 4 * 0.5f)
            drawCircle(Color.White, star.radius, Offset(left + star.x, star.y), twinkle * alpha)
        }
        left += DESIGN_WIDTH
    }
}

/** The background of the night look, with a shooting star now and then. */
@Composable
internal fun NightSky(modifier: Modifier = Modifier) {
    val time by rememberMotion()
    Canvas(modifier) {
        drawRect(
            Brush.verticalGradient(0f to NightTop, 0.3f to NightMiddle, 0.62f to NightBottom)
        )
        val scale = size.height / DESIGN_HEIGHT
        scale(scale, pivot = Offset.Zero) {
            val width = size.width / scale
            drawStars(NightStars, width, time)
            drawShootingStar(width, around(time, 8f))
        }
    }
}

/** It waits for most of the eight seconds and then crosses quickly. */
private fun DrawScope.drawShootingStar(width: Float, turn: Float) {
    val flight = (turn - 0.6f) / 0.16f
    if (flight !in 0f..1f) return
    val alpha = if (flight < 0.25f) flight * 4 else (1 - flight) / 0.75f
    val head = Offset(width - 18f - 170f * flight, 72f + 95f * flight)
    drawLine(Color.White, head, head + Offset(34f, -19f), 2f, StrokeCap.Round, alpha = alpha)
}
