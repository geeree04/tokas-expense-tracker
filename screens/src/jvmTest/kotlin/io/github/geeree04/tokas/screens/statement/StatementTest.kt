package io.github.geeree04.tokas.screens.statement

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.MonthSummary
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.receipt.TextLine
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.draw
import io.github.geeree04.tokas.screens.inbox.InboxScreen
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** A made-up bank statement in the whole app. The stand-in for the PDF library gives its text. */
@OptIn(ExperimentalTestApi::class)
class StatementTest {

    private val store = InMemoryStore()
    private val today = MadeUp.day(12, 28)
    private val now = Instant.parse("${today}T14:00:00+04:00")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private var text = """
        Opening balance                                        1,000.00
        04/12/2026  SALARY EXAMPLE LTD             40,000.00  41,000.00
        05/12/2026  POS CORNER SUPERMARKET          1,285.50  39,714.50
        06/12/2026  JUICE BUS TICKET                   40.00  39,674.50
        06/12/2026  JUICE BUS TICKET                   40.00  39,634.50
        09/12/2026  JUICE TRANSFER                    350.00  39,284.50
        Closing balance                                       39,284.50
    """.trimIndent()
    private var password = ""
    private val model = TokasModel(
        clock,
        pdfs = { _, given -> if (given == password) PdfText.Pages(listOf(words(text))) else PdfText.Locked },
    ) { store }

    @Test
    fun everythingIsAddedWithTwoTapsAndCountedOnce() = runComposeUiTest {
        // Two of them were written down by hand before.
        store.save(MadeUp.spent(40, MadeUp.day(12, 6), Category.TRANSPORT, PaidWith.JUICE, "Bus"))
        store.save(MadeUp.spent(40, MadeUp.day(12, 5), Category.TRANSPORT, PaidWith.CASH, "Bus home"))
        show()
        choose()
        waitFor("All 2 are the same")
        onNodeWithText("Add all 2").performClick()
        waitUntil { store.all().size == 4 }
        onNodeWithText("All 2 are the same").performClick()
        waitUntil { store.drafts().size == 1 }
        assertEquals(4, store.all().size)

        // Nobody can know what the transfer was for, so that is asked.
        waitFor("What was it for?")
        onNodeWithText("What was it for?").performClick()
        waitFor("Food")
        onNodeWithText("Food").performClick()
        waitFor("Save Rs 350")
        onNodeWithText("Save Rs 350").performClick()
        waitFor("All done")

        val month = MonthSummary.of(YearMonth.of(2026, 12), store.all())
        assertEquals(Money.rupees(40_000), month.moneyIn())
        assertEquals(Money(1_285_50 + 350_00 + 80_00), month.spent())

        onNodeWithContentDescription("Back").performClick()
        choose()
        waitFor("You have read this one before")
        assertEquals(5, store.all().size)
    }

    @Test
    fun nothingIsAddedWhenTheSumsAreWrong() = runComposeUiTest {
        text = text.replace("1,285.50", "1,286.50")
        show()
        choose()
        waitFor("The sums in this statement do not add up, so nothing was added")
        assertEquals(emptyList(), store.drafts())
    }

    @Test
    fun aPasswordIsAskedUntilItFits() = runComposeUiTest {
        password = "made-up"
        show()
        choose()
        waitFor("This PDF has a password")
        onNodeWithContentDescription("Password").performTextInput("wrong")
        onNodeWithText("Open it").performClick()
        waitFor("That password did not open it")
        onNodeWithContentDescription("Password").performTextInput("made-up")
        onNodeWithText("Open it").performClick()
        waitFor("All at once")
        assertEquals(5, store.drafts().size)
    }

    @Test
    fun aLockedPdfCanBeLeft() = runComposeUiTest {
        password = "made-up"
        show()
        choose()
        waitFor("This PDF has a password")
        onNodeWithText("Cancel").performClick()
        waitUntil { onAllNodesWithText("This PDF has a password").fetchSemanticsNodes().isEmpty() }
        assertEquals(emptyList(), store.drafts())
    }

    @Test
    fun picturesForComparing() {
        store.save(MadeUp.spent(40, MadeUp.day(12, 6), Category.TRANSPORT, PaidWith.JUICE, "Bus"))
        store.save(MadeUp.spent(40, MadeUp.day(12, 5), Category.TRANSPORT, PaidWith.CASH, "Bus home"))
        model.readPdf(ByteArray(0))
        val waiting = runBlocking {
            val read = model.state.first { it is TokasModel.State.Open && it.waiting.isNotEmpty() }
            (read as TokasModel.State.Open).waiting
        }
        for (time in listOf("14:00", "21:00")) {
            val sky = Sky.at(Instant.parse("${today}T$time:00+04:00"))
            save("statement-${time.replace(':', '-')}", draw(390, 844, sharpness = 2f) {
                TokasTheme(sky) {
                    InboxScreen(waiting, today, sky, {}, { _, _ -> }, {}, {}, {}, {}, {})
                }
            })
            save("password-${time.replace(':', '-')}", draw(390, 844) {
                TokasTheme(sky) { PasswordQuestion(wasWrong = false, {}, {}) }
            })
        }
    }

    private fun ComposeUiTest.choose() {
        waitFor("Home")
        onNodeWithContentDescription("Plan").performClick()
        waitFor("Choose a statement")
        onNodeWithText("Choose a statement").performScrollTo().performClick()
    }

    private fun ComposeUiTest.waitFor(text: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }

    private fun ComposeUiTest.show() {
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                App(model, clock, onStatement = { model.readPdf(ByteArray(0)) })
            }
        }
    }

    private fun words(page: String): List<TextLine> =
        page.lines().flatMapIndexed { row, line ->
            Regex("\\S+").findAll(line).map {
                TextLine(it.value, (it.range.first + it.range.last) * 3.0, row * 12.0, 10.0, 0.0)
            }
        }
}
