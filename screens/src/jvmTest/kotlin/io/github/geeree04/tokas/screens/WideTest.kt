package io.github.geeree04.tokas.screens

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/** The window of a computer has room for two columns. */
@OptIn(ExperimentalTestApi::class)
class WideTest {

    private val store = InMemoryStore().apply { saveAll(MadeUp.halfAYear) }

    @Test
    fun anExpenseIsAddedWithoutScrolling() = inWindow(1000, 680, "14:00") {
        val before = store.all().size
        onNodeWithContentDescription("Add").performClick()
        for (key in listOf("4", "0")) onNodeWithText(key).assertIsDisplayed().performClick()
        onNodeWithText("Transport").assertIsDisplayed().performClick()
        onNodeWithText("Save Rs 40").assertIsDisplayed().performClick()
        waitUntil(timeoutMillis = 5_000) { store.all().size == before + 1 }
    }

    /** The digits count for the amount until the line of words is chosen. */
    @Test
    fun theAmountCanBeTypedOnTheKeyboard() = inWindow(1000, 680, "14:00") {
        val before = store.all()
        onNodeWithContentDescription("Add").performClick()
        waitForIdle()
        press(listOf(Key.Four, Key.Zero, Key.Five, Key.Backspace, Key.Period, Key.Five))
        onNodeWithContentDescription("Amount: Rs 40.5").assertIsDisplayed()
        onNodeWithContentDescription("What was it?").performClick().performTextInput("7 up")
        waitForIdle()
        onNodeWithContentDescription("Amount: Rs 40.5").assertIsDisplayed()
        onNodeWithText("Food").performClick()
        onNodeWithText("Save Rs 40.50").performClick()
        waitUntil(timeoutMillis = 5_000) { store.all().size == before.size + 1 }
        assertEquals("7 up", (store.all() - before.toSet()).single().note)
    }

    @Test
    fun enterSavesWhenNothingIsMissing() = inWindow(1000, 680, "14:00") {
        onNodeWithContentDescription("Plan").performClick()
        onNodeWithText("Set a goal").performClick()
        waitForIdle()
        press(listOf(Key.Enter))
        onNodeWithText("Enter an amount").assertIsDisplayed()
        press(listOf(Key.Eight, Key.Zero, Key.Zero, Key.Enter))
        waitUntil(timeoutMillis = 5_000) { store.goal().orElse(null) == Money.rupees(800) }
    }

    private fun SkikoComposeUiTest.press(keys: List<Key>) {
        onRoot().performKeyInput { keys.forEach(::pressKey) }
        waitForIdle()
    }

    @Test
    fun columnsAreSideBySideOnlyWithRoomForThem() {
        inWindow(1000, 680, "14:00") {
            assertTrue(left("Latest") > left("Where it went") + 400)
        }
        inWindow(700, 900, "14:00") {
            assertEquals(left("Where it went"), left("Latest"))
        }
        // Large letters need the room of two columns for one.
        inWindow(1000, 900, "14:00", letters = 1.6f) {
            assertEquals(left("Where it went"), left("Latest"))
        }
    }

    /** The 0 was once below the edge of an ordinary phone, and "Rs 300" needed scrolling. */
    @Test
    fun aPhoneShowsEveryNumberKeyAtOnce() {
        for ((width, height) in listOf(360 to 640, 360 to 740, 393 to 781, 412 to 870)) {
            inWindow(width, height, "14:00") {
                onNodeWithContentDescription("Add").performClick()
                waitForIdle()
                picture("phone-add-$height")
                for (key in listOf("1", "5", "9", ".")) onNodeWithText(key).assertIsDisplayed()
                onNodeWithContentDescription("Erase").assertIsDisplayed()
                onNodeWithText("3").performClick()
                onAllNodesWithText("0").onLast().assertIsDisplayed().performClick()
                onNodeWithText("Food").performScrollTo().performClick()
                onNodeWithText("Save Rs 30").assertIsDisplayed()
            }
        }
    }

    @Test
    fun picturesForComparing() {
        for (time in listOf("14:00", "21:00")) inWindow(1100, 720, time) {
            val name = time.replace(':', '-')
            picture("wide-home-$name")
            onNodeWithContentDescription("Add").performClick()
            picture("wide-add-$name")
            onNodeWithContentDescription("Close").performClick()
            waitForIdle()
            onNodeWithContentDescription("Plan").performClick()
            picture("wide-plan-$name")
            onNodeWithText("Set a goal").performClick()
            picture("wide-goal-$name")
            onNodeWithContentDescription("Close").performClick()
            waitForIdle()
            onNodeWithContentDescription("Back").performClick()
            waitForIdle()
            onNodeWithText("Months").performClick()
            picture("wide-months-$name")
        }
    }

    private fun inWindow(
        width: Int,
        height: Int,
        time: String,
        letters: Float = 1f,
        use: SkikoComposeUiTest.() -> Unit,
    ) = runSkikoComposeUiTest(
        Size(width.toFloat(), height.toFloat()), Density(1f, letters),
    ) {
        val clock = Clock.fixed(Instant.parse("2026-12-28T$time:00+04:00"), ZoneOffset.UTC)
        val model = openModel(store, clock)
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) { App(model, clock) }
        }
        waitForIdle()
        use()
    }

    private fun SkikoComposeUiTest.left(text: String): Float =
        onNodeWithText(text).getBoundsInRoot().left.value

    private fun SkikoComposeUiTest.picture(name: String) {
        waitForIdle()
        val image = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
        save(name, image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
}
