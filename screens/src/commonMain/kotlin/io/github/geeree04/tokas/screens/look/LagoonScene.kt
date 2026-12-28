package io.github.geeree04.tokas.screens.look

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import io.github.geeree04.tokas.engine.sky.Sky

/** The picture is designed at this size. On a wider screen the sea and the sky go on. */
private const val DESIGN_WIDTH = 390f
private const val DESIGN_HEIGHT = 336f

private const val SUN_RADIUS = 34f
private const val SUN_MARGIN = 38f
private const val HORIZON_Y = 256f
private const val SUN_CLIMB = 172f

/** One wave is this long; sliding by exactly one wave looks like endless movement. */
private const val WAVE_LENGTH = 195f

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

private class SceneShapes(val width: Float) {
    val hills = path(
        "M0 210 C40 186 70 190 104 202 C150 176 190 186 236 208 L390 216 L390 246 L0 246Z"
    )
    val mountain = path(
        "M150 232 C186 224 204 208 218 176 C224 160 236 155 252 156 L292 152 " +
            "C312 152 318 166 325 184 C336 210 360 222 390 226 L390 246 L150 246Z"
    )
    val mountainShade = path(
        "M252 156 L292 152 C312 152 318 166 325 184 C336 210 360 222 390 226 L390 246 L286 246 " +
            "C296 210 276 186 252 156Z"
    )
    val cloud = path("M0 18 C0 8 10 5 16 8 C20 -4 40 -4 44 8 C54 4 64 10 62 18Z")
    val largeBird = path("M0 0 q6 -8 12 0 q6 -8 12 0")
    val smallBird = path("M26 13 q5 -7 10 0 q5 -7 10 0")
    val mainSail = path("M22 -34 L22 28 L56 24 C52 0 40 -20 22 -34Z")
    val frontSail = path("M18 -22 L18 27 L-4 25 C0 6 8 -10 18 -22Z")
    val hull = path("M-14 32 L62 30 C58 42 50 47 40 47 L4 47 C-6 47 -12 40 -14 32Z")
    val sea = wave(y = 234f, height = 3f)
    val waveBack = wave(y = 258f, height = 4f)
    val waveFront = wave(y = 272f, height = 4f)

    private fun wave(y: Float, height: Float) = Path().apply {
        moveTo(0f, y)
        var x = 0f
        while (x < width + WAVE_LENGTH) {
            relativeQuadraticTo(WAVE_LENGTH / 4, -height * 2, WAVE_LENGTH / 2, 0f)
            relativeQuadraticTo(WAVE_LENGTH / 4, height * 2, WAVE_LENGTH / 2, 0f)
            x += WAVE_LENGTH
        }
        lineTo(x, DESIGN_HEIGHT)
        lineTo(0f, DESIGN_HEIGHT)
        close()
    }
}

/** The lagoon with its boat. The sun stands where it really is over Mauritius. */
@Composable
internal fun LagoonScene(sky: Sky, modifier: Modifier = Modifier) {
    val time by rememberMotion()
    val palette = remember(sky) { ScenePalette.of(sky) }
    val shapes = remember { arrayOfNulls<SceneShapes>(1) }

    Canvas(modifier.clipToBounds()) {
        val scale = size.height / DESIGN_HEIGHT
        val width = size.width / scale
        val drawn = shapes[0]?.takeIf { it.width == width }
            ?: SceneShapes(width).also { shapes[0] = it }
        scale(scale, pivot = Offset.Zero) {
            drawScene(drawn, palette, sky, time)
        }
    }
}

private fun DrawScope.drawScene(
    shapes: SceneShapes,
    palette: ScenePalette,
    sky: Sky,
    time: Float,
) {
    val width = shapes.width
    // The mountain and the clouds keep their distance to the right edge.
    val right = width - DESIGN_WIDTH

    drawRect(
        Brush.verticalGradient(
            0f to palette.skyTop,
            0.45f to palette.skyMiddle,
            0.75f to palette.skyLow,
            endY = DESIGN_HEIGHT,
        ),
        size = Size(width, DESIGN_HEIGHT),
    )
    drawStars(SceneStars, width, time, alpha = sky.twilight().toFloat())

    val sun = Offset(
        x = SUN_MARGIN + (width - 2 * SUN_MARGIN) * sky.sunAcross().toFloat(),
        y = HORIZON_Y - SUN_CLIMB * sky.sunHeight().toFloat(),
    )
    drawCircle(palette.sun, 46f * (1 + 0.22f * backAndForth(time, 4f)), sun, alpha = 0.28f)
    drawCircle(palette.sun, SUN_RADIUS, sun)

    drawCloud(shapes, palette, Offset(right + 318f, 74f), 0.8f, sway(time, 4f))
    drawCloud(shapes, palette, Offset(18f, 160f), 0.6f, sway(time, 8f))

    // In a wide window the hills go on to the left. Every second piece is mirrored, so that the
    // edges meet at the same height.
    var piece = 0
    while (right - piece * DESIGN_WIDTH > -DESIGN_WIDTH) {
        translate(left = right - piece * DESIGN_WIDTH) {
            val mirror = if (piece % 2 == 0) 1f else -1f
            scale(mirror, 1f, pivot = Offset(DESIGN_WIDTH / 2, 0f)) {
                drawPath(shapes.hills, palette.hills)
            }
        }
        piece++
    }
    translate(left = right) {
        drawPath(shapes.mountain, palette.mountain)
        drawPath(shapes.mountainShade, palette.mountainShade)
    }
    drawBirds(shapes, palette, right, time)

    translate(left = -WAVE_LENGTH * around(time, 8f)) {
        drawPath(
            shapes.sea,
            Brush.verticalGradient(
                listOf(palette.seaTop, palette.seaBottom),
                startY = 231f,
                endY = DESIGN_HEIGHT,
            ),
        )
    }
    val glitter = 0.25f + 0.75f * backAndForth(time, 2f)
    drawGlitter(right + 250f, 246f, 34f, glitter)
    drawGlitter(sun.x - 20f, 254f, 26f, glitter)
    val laterGlitter = 0.25f + 0.75f * backAndForth(time, 2f, delay = 1f)
    drawGlitter(24f, 246f, 22f, laterGlitter)
    drawGlitter(190f, 252f, 20f, laterGlitter)

    translate(left = -WAVE_LENGTH * (1 - around(time, 8f))) {
        drawPath(shapes.waveBack, palette.waveBack)
    }
    drawBoat(shapes, palette, time)
    translate(left = -WAVE_LENGTH * around(time, 4f)) {
        drawPath(shapes.waveFront, palette.waveFront)
    }
}

private fun sway(time: Float, seconds: Float) = -12f + 24f * backAndForth(time, seconds)

private fun DrawScope.drawCloud(
    shapes: SceneShapes,
    palette: ScenePalette,
    at: Offset,
    size: Float,
    sway: Float,
) {
    withTransform({
        translate(at.x, at.y)
        scale(size, size, Offset.Zero)
        translate(left = sway)
    }) {
        drawPath(shapes.cloud, palette.cloud, alpha = 0.75f)
    }
}

private fun DrawScope.drawBirds(
    shapes: SceneShapes,
    palette: ScenePalette,
    right: Float,
    time: Float,
) {
    val line = Stroke(width = 2.4f, cap = StrokeCap.Round)
    translate(left = right + 300f + sway(time, 4f), top = 110f) {
        val flap = 1 - 0.65f * backAndForth(time, 0.5f)
        scale(1f, flap, pivot = Offset(12f, -2f)) {
            drawPath(shapes.largeBird, palette.hull, alpha = 0.75f, style = line)
        }
        val laterFlap = 1 - 0.65f * backAndForth(time, 0.5f, delay = 0.25f)
        scale(1f, laterFlap, pivot = Offset(36f, 11f)) {
            drawPath(shapes.smallBird, palette.hull, alpha = 0.75f, style = line)
        }
    }
}

private fun DrawScope.drawGlitter(x: Float, y: Float, length: Float, alpha: Float) {
    drawLine(
        color = Color.White,
        start = Offset(x, y),
        end = Offset(x + length, y),
        strokeWidth = 2f,
        cap = StrokeCap.Round,
        alpha = alpha,
    )
}

private fun DrawScope.drawBoat(shapes: SceneShapes, palette: ScenePalette, time: Float) {
    val rocking = backAndForth(time, 2f)
    translate(left = 92f + sway(time, 4f), top = 218f - 3f + 7f * rocking) {
        rotate(degrees = -3.5f + 7f * rocking, pivot = Offset(24f, 47f)) {
            drawPath(shapes.mainSail, Color.White)
            drawPath(shapes.frontSail, palette.sail)
            drawPath(shapes.hull, palette.hull)
        }
    }
}
