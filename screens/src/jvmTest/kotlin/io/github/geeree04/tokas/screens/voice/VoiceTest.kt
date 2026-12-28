package io.github.geeree04.tokas.screens.voice

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.add.AddScreen
import io.github.geeree04.tokas.screens.add.EntryForm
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
import kotlin.test.assertTrue

/** Speaking in the whole app, with a stand-in for the phone that listens. */
@OptIn(ExperimentalTestApi::class)
class VoiceTest {

    private val store = InMemoryStore()
    private val today = MadeUp.day(12, 28)
    private val clock = Clock.fixed(Instant.parse("${today}T14:00:00+04:00"), ZoneOffset.UTC)
    private val voice = StandIn()

    @Test
    fun whatIsSaidIsFilledInAndSavedWithOneTap() = runComposeUiTest {
        openAddPage()
        onNodeWithContentDescription("Say it").performClick()
        waitFor("Say: fifty rupees bus")
        voice.state = Voice.State.Listening("fifty")
        waitFor("fifty")
        voice.state = Voice.State.Heard(listOf("fifty rupees boss", "fifty rupees bus"))
        waitFor("Save Rs 50")
        assertTrue(store.all().isEmpty())
        onNodeWithText("Save Rs 50").performClick()
        waitUntil { store.all().isNotEmpty() }
        val entry = store.all().single()
        assertEquals(Money.rupees(50), entry.amount)
        assertEquals(Category.TRANSPORT, entry.category)
        assertEquals("bus", entry.note)
    }

    @Test
    fun frenchIsChosenWhileListening() = runComposeUiTest {
        openAddPage()
        onNodeWithContentDescription("Say it").performClick()
        waitFor("Français")
        onNodeWithText("Français").performClick()
        waitFor("Say: cinquante roupies bus")
        onNodeWithText("Français").assertIsSelected()
        voice.state = Voice.State.Heard(listOf("cinquante roupies bus"))
        waitFor("Save Rs 50")
        assertEquals(SpokenLanguage.FRENCH, voice.language)
    }

    @Test
    fun whatWasChosenByHandStays() = runComposeUiTest {
        openAddPage()
        onNodeWithText("Card").performClick()
        onNodeWithContentDescription("Say it").performClick()
        voice.state = Voice.State.Heard(listOf("350 rupees taxi"))
        waitFor("Save Rs 350")
        onNodeWithText("Save Rs 350").performClick()
        waitUntil { store.all().isNotEmpty() }
        assertEquals(PaidWith.CARD, store.all().single().paidWith)
    }

    @Test
    fun anUnclearAmountIsAsked() = runComposeUiTest {
        openAddPage()
        onNodeWithContentDescription("Say it").performClick()
        voice.state = Voice.State.Heard(listOf("fifty sixty bus"))
        waitFor("Enter an amount")
        onNodeWithText("fifty sixty bus").assertExists()
    }

    @Test
    fun aProblemIsExplainedAndListeningEndsWithThePage() = runComposeUiTest {
        openAddPage()
        onNodeWithContentDescription("Say it").performClick()
        voice.state = Voice.State.Problem("The phone has to fetch English first.")
        waitFor("The phone has to fetch English first.")
        onNodeWithContentDescription("Say it").performClick()
        waitFor("Listening")
        onNodeWithContentDescription("Close").performClick()
        waitUntil { voice.state == Voice.State.Quiet }
    }

    @Test
    fun picturesForComparing() {
        for ((name, time, letters) in listOf(
            Triple("voice-14-00", "14:00", 1f), Triple("voice-21-00", "21:00", 1f),
            Triple("voice-large-letters", "14:00", 1.6f),
        )) {
            voice.state = Voice.State.Listening()
            val sky = Sky.at(Instant.parse("${today}T$time:00+04:00"))
            save(name, draw(390, 844, letters = letters, sharpness = 2f) {
                TokasTheme(sky) {
                    AddScreen(
                        EntryForm.new(today), today, sky, emptyList(), {}, {}, {}, {},
                        voice = voice,
                    )
                }
            })
        }
    }

    private class StandIn : Voice {
        override var state: Voice.State by mutableStateOf(Voice.State.Quiet)
        override var language by mutableStateOf(SpokenLanguage.ENGLISH)

        override fun listen(language: SpokenLanguage) {
            this.language = language
            state = Voice.State.Listening()
        }

        override fun stop() {
            state = Voice.State.Quiet
        }
    }

    private fun ComposeUiTest.openAddPage() {
        val model = openModel(store, clock)
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                App(model, clock, voice = voice)
            }
        }
        waitFor("Home")
        onNodeWithContentDescription("Add").performClick()
        waitFor("Card")
    }

    private fun ComposeUiTest.waitFor(text: String) =
        waitUntil { onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }
}
