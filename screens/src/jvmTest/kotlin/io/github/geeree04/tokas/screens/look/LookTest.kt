package io.github.geeree04.tokas.screens.look

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.geeree04.tokas.engine.sky.Sky
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import org.jetbrains.skia.EncodedImageFormat

/**
 * Draws the look and saves the pictures in build/look, to compare them with the approved design.
 */
class LookTest {

    @Test
    fun theFourStagesOfTheDay() {
        val pictures = listOf("14:00", "18:40", "19:08", "21:00").map { time ->
            draw(390, 844, moment = 1.5f) { Look(at(time)) }.also { save("phone-${time.replace(':', '-')}", it) }
        }
        for (i in 1 until pictures.size) {
            assertFalse(pictures[i].contentEquals(pictures[i - 1]))
        }
    }

    @Test
    fun aWideWindowHasNoHoles() {
        save("wide-day", draw(1100, 720) { Look(at("10:30")) })
        save("wide-night", draw(1100, 720) { Look(at("22:00")) })
    }

    @Test
    fun theLastMomentOfTheLoopRunsIntoTheFirst() {
        for (time in listOf("14:00", "22:00")) {
            assertContentEquals(
                draw(390, 844, moment = 0f) { Look(at(time)) },
                draw(390, 844, moment = LOOP_SECONDS) { Look(at(time)) },
            )
        }
    }

    @Test
    fun theRingCopesWithEveryAmount() {
        for (left in listOf(-0.5f, 0f, 0.001f, 1f, 3f, Float.NaN)) {
            draw(290, 290) { MoneyRing(emptyList(), left, Modifier.fillMaxSize()) }
        }
        draw(290, 290) {
            MoneyRing(List(60) { RingPart(1 / 60f, NightTop) }, 0.5f, Modifier.fillMaxSize())
        }
    }

    @Composable
    private fun Look(sky: Sky) = TokasTheme(sky) {
        Box(Modifier.fillMaxSize()) {
            if (isNight(sky)) {
                NightSky(Modifier.fillMaxSize())
                MoneyRing(
                    parts = listOf(8_460f, 6_215f, 3_180f, 4_350f, 1_895f)
                        .zip(TokasColors.Night.categories.values)
                        .map { (amount, color) -> RingPart(amount / 40_000, color) } +
                        RingPart(0.15f, TokasColors.Night.saved),
                    left = 0.2475f,
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = 84.dp).size(290.dp),
                )
            } else {
                LagoonScene(sky, Modifier.fillMaxWidth().height(336.dp))
            }
        }
    }

    private fun at(time: String): Sky = Sky.at(Instant.parse("2026-12-28T$time:00+04:00"))

    private fun draw(
        width: Int,
        height: Int,
        moment: Float = 0f,
        content: @Composable () -> Unit,
    ): ByteArray {
        val scene = ImageComposeScene(width, height, Density(1f)) {
            CompositionLocalProvider(LocalFrozenMotion provides moment, content = content)
        }
        try {
            // Twice, because fonts are ready only after the first time.
            scene.render()
            return scene.render(1).encodeToData(EncodedImageFormat.PNG)!!.bytes
        } finally {
            scene.close()
        }
    }

    private fun save(name: String, picture: ByteArray) {
        File("build/look").apply { mkdirs() }.resolve("$name.png").writeBytes(picture)
    }
}
