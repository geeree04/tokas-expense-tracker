package io.github.geeree04.tokas

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.store.SqlStore
import io.github.geeree04.tokas.store.desktop.JdbcDatabase
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * All parts of version 0.1 together: the real screens, the real sums and the real encrypted file.
 * A made-up person uses the app from their salary to the end of the month. Every day the app is
 * started again, so whatever was not saved is gone.
 */
@OptIn(ExperimentalTestApi::class)
class WholeMonthTest {

    private val folder: File = Files.createTempDirectory("tokas-month").toFile()
    private val file = folder.resolve("tokas.db")
    private val key = ByteArray(32) { it.toByte() }

    private class Running(val day: String, val model: TokasModel, val clock: Clock, val store: SqlStore)

    private companion object {
        /** The usual second is too short for a slow computer that really writes to its disk. */
        const val PATIENCE = 15_000L
    }

    private var running by mutableStateOf<Running?>(null)

    @AfterTest
    fun cleanUp() {
        running?.store?.close()
        folder.deleteRecursively()
    }

    @Test
    fun aMadeUpMonthFromSalaryToTheEnd() = runComposeUiTest {
        setContent {
            running?.let { app ->
                key(app.day) {
                    CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                        App(app.model, app.clock)
                    }
                }
            }
        }

        day("2027-02-01") {
            write("salary 40,000")
            plan {
                press("Set a goal")
                type("8000")
                press("Keep Rs 8,000 each month")
                waitFor("On track to keep Rs 8,000")
                // 40,000 - 8,000, and the rent of the 28th is not known yet.
                waitFor("You can still spend Rs 32,000.")

                press("Add a bill")
                onNodeWithContentDescription("Name of the bill").performTextInput("Rent")
                type("9000")
                onNode(hasScrollToNodeAction() and !hasText("Rent"))
                    .performScrollToNode(hasContentDescription("Day 31"))
                onNodeWithContentDescription("Day 31").performClick()
                press("Save Rs 9,000 a month")
                waitFor("Every 31st, next 28 Feb")
                waitFor("You can still spend Rs 23,000, with Rs 9,000 of bills still to come.")

                press("Count my cash")
                type("500")
                press("Save Rs 500")
                waitFor("Rs 500")
            }
            amount("Rs 40,000")
        }
        day("2027-02-02") { write("bus 40") }
        day("2027-02-03") { write("bus 40") }
        day("2027-02-04") {
            // By now the app offers the bus by itself: plus, Bus, Save.
            onNodeWithContentDescription("Add").performClick()
            onNode(hasText("Bus", ignoreCase = true) and hasText("Rs 40")).performClick()
            press("Save Rs 40")
            waitFor("Left to spend")
            amount("Rs 39,880")
        }
        day("2027-02-10") {
            write("groceries 20,000 card")
            waitFor("Only Rs 2,880 more to spend")
            write("save by mistake 700")
        }
        day("2027-02-11") {
            // The words did not say what it was, so "Other" was chosen. Now it is corrected.
            open("save by mistake")
            onNodeWithContentDescription("What was it?").performTextReplacement("cinema")
            onNodeWithText("Going out").performScrollTo().performClick()
            press("Save Rs 700")
            waitForIdle()
            waitFor("Left to spend")
            open("cinema")
            onNodeWithContentDescription("Delete").performClick()
            waitFor("Deleted cinema")
            press("Undo")
            waitFor("cinema")
        }
        day("2027-02-15") {
            plan {
                // 500 less three buses, and the 700 for the cinema was paid in cash too.
                onNodeWithText("Did you go to the ATM?", substring = true).assertExists()
                press("I took cash from the ATM")
                type("1000")
                press("Save Rs 1,000")
                waitFor("Rs 680")
                press("Count my cash")
                type("650")
                waitFor("Rs 30 less than expected.")
                press("Save Rs 650")
                waitFor("Rs 650")
            }
        }
        day("2027-02-28") {
            waitFor("Rent")
            // 40,000 - 120 - 20,000 - 700 - 30 - 9,000; the ATM changes nothing.
            amount("Rs 10,150")
            waitFor("On track to keep Rs 8,000", or = "Only Rs 2,150 more to spend")
        }
        day("2027-03-01") {
            amount("Rs 0")
            onNodeWithText("Months").performClick()
            waitFor("March 2027")
            onNodeWithContentDescription("Month before").performClick()
            waitFor("February 2027")
            amount("Rs 10,150")
            waitFor("Rs 29,850")
        }

        assertEquals(listOf("Rent"), running!!.store.all().map { it.note() }.filter { it == "Rent" })
        running!!.store.close()
        running = null
        // Nothing of the month can be read without the key.
        val text = file.readBytes().toString(Charsets.ISO_8859_1)
        for (word in listOf("SQLite", "groceries", "Rent", "cinema")) assertFalse(word in text, word)
    }

    /** Stops the app and starts it again on this day. */
    private fun ComposeUiTest.day(date: String, use: ComposeUiTest.() -> Unit) {
        waitForIdle()
        running?.store?.close()
        val clock = Clock.fixed(Instant.parse("${date}T12:00:00+04:00"), ZoneOffset.UTC)
        val store = SqlStore(JdbcDatabase.open(file, key))
        val model = TokasModel(clock) { store }
        runBlocking { model.state.first { it is TokasModel.State.Open } }
        running = Running(date, model, clock, store)
        waitFor("Left to spend")
        use()
        waitForIdle()
    }

    /** Adds an entry with a line of words; what it is for is "Other" when the words do not say. */
    private fun ComposeUiTest.write(line: String) {
        val before = running!!.store.all().size
        onNodeWithContentDescription("Add").performClick()
        onNodeWithContentDescription("What was it?").performScrollTo().performTextInput(line)
        if (exists("Choose what it was for")) onNodeWithText("Other").performScrollTo().performClick()
        onNode(hasText("Save Rs", substring = true) and hasClickAction()).performClick()
        waitUntil(timeoutMillis = PATIENCE) { running!!.store.all().size == before + 1 }
        waitFor("Left to spend")
    }

    private fun ComposeUiTest.plan(use: ComposeUiTest.() -> Unit) {
        onNodeWithContentDescription("Plan").performClick()
        waitFor("Regular bills")
        use()
        onNodeWithContentDescription("Back").performClick()
        waitFor("Left to spend")
    }

    private fun ComposeUiTest.open(title: String) {
        // Not a tap on a place, because the bottom bar can be over the row.
        onNode(hasText(title) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(title, PATIENCE) {
            onAllNodes(hasContentDescription("What was it?")).fetchSemanticsNodes().size == 1
        }
    }

    private fun ComposeUiTest.press(text: String) {
        waitFor(text)
        onNode(hasText(text) and hasClickAction()).performScrollToIfPossible().performClick()
    }

    private fun ComposeUiTest.type(digits: String) {
        for (digit in digits) {
            onNode(hasText("$digit") and hasClickAction() and !isSelectable())
                .performScrollTo().performClick()
        }
    }

    private fun ComposeUiTest.amount(text: String) =
        waitUntil(text, PATIENCE) {
            onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty()
        }

    private fun ComposeUiTest.waitFor(text: String, or: String = text) =
        waitUntil(text, PATIENCE) { exists(text) || exists(or) }

    private fun ComposeUiTest.exists(text: String): Boolean =
        onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** The button that saves is outside the part that scrolls. */
    private fun SemanticsNodeInteraction.performScrollToIfPossible() =
        apply {
            try {
                performScrollTo()
            } catch (_: AssertionError) {
                // It does not scroll, so it is on the screen already.
            }
        }
}
