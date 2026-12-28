package io.github.geeree04.tokas.screens.ask

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.ask.PlainQuestions
import io.github.geeree04.tokas.engine.ask.Question
import io.github.geeree04.tokas.engine.ask.Rephraser
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.openModel
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Optional
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

@OptIn(ExperimentalTestApi::class)
class AskTest {

    private val today = LocalDate.of(2026, 12, 28)

    @Test
    fun aQuestionIsAnsweredWithTheExactSum() = onAskPage {
        ask("How much did I spend on food this month?")
        waitFor("Rs 8,460")
        onNodeWithText("Spent on food, 1 Dec to today").assertIsDisplayed()
        onNodeWithText("Dholl puri").assertIsDisplayed()
        picture("ask-answer")
    }

    @Test
    fun anExampleCanBeTapped() = onAskPage {
        picture("ask-empty")
        onNodeWithText("What was my biggest expense last month?").performClick()
        waitFor("Rs 9,120")
        onNodeWithText("Largest expense, November 2026").assertIsDisplayed()
    }

    @Test
    fun whatIsNotUnderstoodIsSaid() = onAskPage {
        ask("Am I rich?")
        waitFor("I don't know")
        onNodeWithText("For example").assertIsDisplayed()
        picture("ask-unknown")
    }

    @Test
    fun whatWasNeverWrittenDownIsNotZero() = onAskPage {
        ask("How much did I spend on the gym?")
        waitFor("I don't know")
        onNodeWithText("No note has \"gym\" in it.").assertIsDisplayed()
    }

    /** The model says the question again. The sum still comes from the entries. */
    @Test
    fun aModelCanHelpToRead() = onAskPage(
        { Optional.of("How much did I spend on shopping this month?") },
    ) {
        ask("Shops again, how bad was it?")
        waitFor("Rs 4,350")
        onNodeWithText("Spent on shopping, 1 Dec to today").assertIsDisplayed()
    }

    @Test
    fun backGoesToTheMonths() = onAskPage {
        onNodeWithContentDescription("Back").performClick()
        waitFor("December 2026")
    }

    @Test
    fun theQuestionIsSaidBackInFull() {
        val notes = listOf(MadeUp.spent(60, today, Category.TRANSPORT, PaidWith.CASH, "Taxi"))
        val said = { text: String ->
            understood(PlainQuestions(notes).read(text, today).orElseThrow(), today)
        }
        assertEquals(
            "Spent on transport by Juice, November 2026",
            said("How much did I spend on transport with Juice last month?"),
        )
        assertEquals(
            "Payments with \"taxi\" in the note, 1 Jan to today",
            said("How many times did I take a taxi this year?"),
        )
        assertEquals("Money in, 2025", said("How much did I earn last year?"))
        assertEquals("Spent, yesterday", said("How much did I spend yesterday?"))
        assertEquals("Not spent, everything until today", said("How much did I keep in total?"))
        assertEquals(
            "1 Dec to yesterday",
            period(
                Question(
                    Question.Measure.SPENT, null, null, emptyList(),
                    today.withDayOfMonth(1), today.minusDays(1),
                ),
                today,
            ),
        )
    }

    private fun onAskPage(
        rephraser: Rephraser = Rephraser.NONE,
        use: SkikoComposeUiTest.() -> Unit,
    ) = runSkikoComposeUiTest(Size(824f, 1500f), Density(2f)) {
        val clock = Clock.fixed(Instant.parse("2026-12-28T14:00:00+04:00"), ZoneOffset.UTC)
        val model = openModel(InMemoryStore().apply { saveAll(MadeUp.halfAYear) }, clock)
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                App(model, clock, rephraser = rephraser)
            }
        }
        waitForIdle()
        onNodeWithText("Months").performClick()
        waitForIdle()
        onNodeWithText("Ask about your money").performClick()
        waitForIdle()
        use()
    }

    private fun SkikoComposeUiTest.ask(text: String) {
        onNodeWithContentDescription("Your question").performTextInput(text)
        onNodeWithContentDescription("Your question").performImeAction()
    }

    private fun SkikoComposeUiTest.waitFor(text: String) {
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
    }

    private fun SkikoComposeUiTest.picture(name: String) {
        waitForIdle()
        val image = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
        save(name, image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
}
