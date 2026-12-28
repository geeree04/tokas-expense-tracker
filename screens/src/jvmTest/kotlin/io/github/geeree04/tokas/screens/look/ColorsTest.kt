package io.github.geeree04.tokas.screens.look

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import io.github.geeree04.tokas.engine.sky.Sky
import java.time.Instant
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertTrue

class ColorsTest {

    /** Every half minute of one day. */
    private val aWholeDay = generateSequence(Instant.parse("2026-12-27T20:00:00Z")) { it.plusSeconds(30) }
        .take(24 * 60 * 2)

    @Test
    fun textCanBeReadAtEveryMomentOfTheDay() {
        for (now in aWholeDay) {
            val colors = TokasColors.of(Sky.at(now))
            assertReadable(colors.ink, colors.card, 4.5, now)
            assertReadable(colors.quietInk, colors.card, 4.5, now)
            assertReadable(colors.ink, colors.background, 4.5, now)
            assertReadable(colors.quietInk, colors.background, 4.5, now)
            assertReadable(colors.onAccent, colors.accent, 4.5, now)
            assertReadable(colors.onChip, colors.chip, 3.0, now)
        }
    }

    /** The large amount stands on the sky, which does fade slowly. 3 is the limit for large text. */
    @Test
    fun theLargeAmountCanBeReadOnTheSky() {
        for (now in aWholeDay) {
            val sky = Sky.at(now)
            if (isNight(sky)) continue
            val palette = ScenePalette.of(sky)
            val behindTheAmount = lerp(palette.skyTop, palette.skyMiddle, 0.8f)
            assertReadable(TokasColors.of(sky).ink, behindTheAmount, 3.0, now)
            assertReadable(TokasColors.of(sky).ink, palette.skyTop, 3.0, now)
        }
    }

    private fun assertReadable(text: Color, behind: Color, limit: Double, now: Instant) {
        val lighter = max(text.luminance(), behind.luminance())
        val darker = min(text.luminance(), behind.luminance())
        val contrast = (lighter + 0.05) / (darker + 0.05)
        assertTrue(contrast >= limit, "Contrast is only $contrast at $now")
    }
}
