package io.github.geeree04.tokas.screens.lock

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.draw
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.openModel
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LockTest {

    private var millis = 0L
    private val lock = AppLock { millis }
    private val store = InMemoryStore().apply { saveAll(MadeUp.december) }
    private val phone = PretendPhone()

    /** Answers only when the test says so. */
    private class PretendPhone(override var isSet: Boolean = true) : DeviceLock {
        var asked = 0
        private var answer: ((Boolean) -> Unit)? = null

        override fun ask(onAnswer: (Boolean) -> Unit) {
            asked++
            answer = onAnswer
        }

        fun answer(yes: Boolean) = checkNotNull(answer).invoke(yes)
    }

    @Test
    fun itLocksAfterHalfAMinuteAway() {
        assertTrue(lock.isLocked)
        lock.unlock()

        lock.left()
        millis += 29_999
        lock.cameBack()
        assertFalse(lock.isLocked)

        lock.left()
        millis += 30_000
        lock.cameBack()
        assertTrue(lock.isLocked)
    }

    @Test
    fun typingThePinSlowlyDoesNotLockAgain() {
        lock.left() // the phone's PIN page covers the app
        millis += 60_000
        lock.unlock()
        lock.cameBack()
        assertFalse(lock.isLocked)
    }

    @Test
    fun nothingShowsBeforeUnlocking() = runComposeUiTest {
        show()
        onNodeWithText("Unlock").assertIsDisplayed()
        // Not hidden under the lock, but not there: a screen reader finds nothing either.
        val amounts = SemanticsMatcher("has an amount") { node ->
            hasText("Rs", substring = true).matches(node) ||
                hasContentDescription("Rs", substring = true).matches(node)
        }
        onAllNodes(amounts, useUnmergedTree = true).assertCountEquals(0)
        assertEquals(1, phone.asked)

        runOnIdle { phone.answer(false) }
        onNodeWithText("Left to spend").assertDoesNotExist()
        onNodeWithText("Unlock").performClick()
        assertEquals(2, phone.asked)

        runOnIdle { phone.answer(true) }
        onNodeWithText("Left to spend").assertIsDisplayed()
    }

    @Test
    fun whatWasBeingTypedIsStillThereAfterUnlocking() = runComposeUiTest {
        lock.unlock()
        show()
        onNodeWithContentDescription("Add").performClick()
        onNodeWithContentDescription("What was it?").performScrollTo().performTextInput("bus 40")

        runOnIdle { lock.left(); millis += 60_000; lock.cameBack() }
        onNodeWithText("Unlock").assertIsDisplayed()
        onNodeWithText("Save Rs 40").assertDoesNotExist()

        runOnIdle { phone.answer(true) }
        onNodeWithText("Save Rs 40").assertIsDisplayed()
    }

    @Test
    fun onlyTheOwnerCanTurnItOff() = runComposeUiTest {
        lock.unlock()
        show()
        onNodeWithContentDescription("Plan").performClick()
        onNode(isToggleable()).performScrollTo().performClick()
        runOnIdle { phone.answer(false) }
        waitForIdle()
        assertTrue(store.lockWanted())

        onNode(isToggleable()).performClick()
        runOnIdle { phone.answer(true) }
        waitUntil { !store.lockWanted() }
        runOnIdle { lock.left(); millis += 60_000; lock.cameBack() }
        onNodeWithText("Unlock").assertDoesNotExist()
    }

    @Test
    fun aPhoneWithoutAScreenLockStillOpens() = runComposeUiTest {
        phone.isSet = false
        show()
        onNodeWithText("Left to spend").assertIsDisplayed()
        onNodeWithContentDescription("Plan").performClick()
        onNodeWithText("Your phone has no screen lock.", substring = true)
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun picturesForComparing() {
        for (time in listOf("14:00", "18:40", "21:00")) {
            val sky = Sky.at(Instant.parse("2026-12-28T$time:00+04:00"))
            save("lock-${time.replace(':', '-')}", draw(390, 844, sharpness = 2f) {
                TokasTheme(sky) { LockScreen(sky, onUnlock = {}) }
            })
        }
    }

    private fun ComposeUiTest.show() {
        val clock = Clock.fixed(Instant.parse("2026-12-28T14:00:00+04:00"), ZoneOffset.UTC)
        val model = openModel(store, clock)
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                App(model, clock, lock, phone)
            }
        }
    }
}
