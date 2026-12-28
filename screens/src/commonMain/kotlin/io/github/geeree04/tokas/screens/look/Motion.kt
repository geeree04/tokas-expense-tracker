package io.github.geeree04.tokas.screens.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import kotlin.math.PI
import kotlin.math.cos

/** Every movement in the look repeats within this many seconds, so the loop has no visible seam. */
internal const val LOOP_SECONDS = 16f

private const val NANOS_PER_FRAME = 1_000_000_000L / 30

/** Tests set this to one fixed moment, so that a picture is the same every time. */
val LocalFrozenMotion = staticCompositionLocalOf<Float?> { null }

/**
 * The one clock behind all movement, in seconds from 0 to [LOOP_SECONDS].
 *
 * Read it only while drawing: then a new frame redraws the picture without rebuilding the screen.
 * It runs at 30 frames a second, which is smooth enough for slow waves and uses half the battery
 * of 60. It stands still when animations are switched off in Android's settings.
 */
@Composable
internal fun rememberMotion(): State<Float> {
    val frozen = LocalFrozenMotion.current
    return produceState(frozen ?: 0f, frozen) {
        if (frozen != null) {
            value = frozen
            return@produceState
        }
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@produceState
        var start = -1L
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (start < 0) start = now
                // A little early is fine: screens do not refresh at exactly 60 a second.
                if (now - last >= NANOS_PER_FRAME * 9 / 10) {
                    last = now
                    value = ((now - start) / 1e9 % LOOP_SECONDS).toFloat()
                }
            }
        }
    }
}

/** From 0 to 1 in [seconds] and gently back again. */
internal fun backAndForth(time: Float, seconds: Float, delay: Float = 0f): Float =
    (1 - cos(PI * (time + delay) / seconds).toFloat()) / 2

/** From 0 to 1 in [seconds], then from 0 again. */
internal fun around(time: Float, seconds: Float): Float = time % seconds / seconds
