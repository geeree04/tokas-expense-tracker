package io.github.geeree04.tokas

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.MonthSummary
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.RegularBill
import io.github.geeree04.tokas.model.TrainedCategoryModel
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.store.SqlStore
import io.github.geeree04.tokas.store.desktop.JdbcDatabase
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * All parts of version 0.3 together: notifications, a regular bill, a real PDF of a statement, the
 * trained category model and the encrypted file. After the bill is set up, the made-up person never
 * types anything. They only answer what the inbox asks.
 */
@OptIn(ExperimentalTestApi::class)
class QuietMonthTest {

    private val folder: File = Files.createTempDirectory("tokas-quiet").toFile()
    private val key = ByteArray(32) { it.toByte() }

    private class Running(val model: TokasModel, val clock: Clock, val store: SqlStore)

    private var running by mutableStateOf<Running?>(null)

    private val statement = listOf(
        listOf(
            listOf(40 to "Date", 120 to "Details", -380 to "Debit", -460 to "Credit", -550 to "Balance"),
            listOf(120 to "Opening balance", -550 to "2,000.00"),
            row("01/02/2027", "SALARY EXAMPLE LTD", credit = "40,000.00", balance = "42,000.00"),
            row("04/02/2027", "POS SUNRISE BAKERY 0042", debit = "285.50", balance = "41,714.50"),
            row("06/02/2027", "TRANSFER EXAMPLE", debit = "9,000.00", balance = "32,714.50"),
            row("10/02/2027", "ATM EXAMPLE ROAD", debit = "1,000.00", balance = "31,714.50"),
            row("15/02/2027", "POS CORNER SUPERMARKET", debit = "1,850.00", balance = "29,864.50"),
            row("20/02/2027", "POS SHOE CENTRE", debit = "320.00", balance = "29,544.50"),
            listOf(120 to "Closing balance", -550 to "29,544.50"),
        ),
    )

    @AfterTest
    fun cleanUp() {
        running?.store?.close()
        folder.deleteRecursively()
    }

    @Test
    fun aMonthFillsItselfWithOnlyConfirmingTaps() = runComposeUiTest {
        setContent {
            running?.let { app ->
                key(app) {
                    CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                        App(
                            app.model, app.clock,
                            onStatement = { app.model.readPdf(madeUpPdf(statement, "made-up"), "made-up") },
                        )
                    }
                }
            }
        }

        day("2027-02-01")
        with(running!!) {
            model.watch(BANK, true)
            val now = clock.instant()
            val rent = Money.rupees(9_000)
            model.saveBill(
                RegularBill(
                    UUID.randomUUID(), "Rent", rent, Category.BILLS, PaidWith.BANK, 5,
                    YearMonth.of(2027, 2), now,
                ),
            )
            // Money that comes in is not a payment, so the salary waits for the statement.
            notice("Salary received", "Rs 40,000.00 was credited to your account")
        }

        day("2027-02-03")
        notice("Card payment", "You paid Rs 285.50 at SUNRISE BAKERY with your card")
        // The app is closed before anyone looks at it.
        day("2027-02-04")
        answer("Add it")

        day("2027-02-05")
        waitFor("Spent so far")
        waitFor("Rent")
        notice("Transfer", "Transfer of Rs 9,000.00 was successful")
        answer("Yes, the same")

        day("2027-02-10")
        notice("Cash", "ATM withdrawal of Rs 1,000.00")
        answer("Add it")

        day("2027-02-28")
        onNodeWithContentDescription("Plan").performClick()
        waitFor("Choose a statement")
        onNodeWithText("Choose a statement").performScrollTo().performClick()
        waitFor("All 3 are the same")
        onNodeWithText("Add all 3").performClick()
        waitUntil(timeoutMillis = PATIENCE) { running!!.store.all().size == 6 }
        onNodeWithText("All 3 are the same").performClick()
        waitFor("All done")
        day("2027-02-28")
        waitFor("Left to spend")

        day("2027-03-01")
        val store = running!!.store
        assertEquals(emptyList(), store.drafts())
        assertEquals(6, store.all().size)
        val month = MonthSummary.of(YearMonth.of(2027, 2), store.all())
        assertEquals(Money.rupees(40_000), month.moneyIn())
        assertEquals(
            mapOf(
                Category.BILLS to Money.rupees(9_000),
                Category.FOOD to Money(285_50 + 1_850_00),
                Category.SHOPPING to Money.rupees(320),
            ),
            month.byCategory().associate { it.category to it.total },
        )
        // The bank went from 2,000 to 29,544.50, and 1,000 of it is in the wallet now.
        assertEquals(Money(29_544_50 - 2_000_00 + 1_000_00), month.left())
    }

    private fun row(day: String, text: String, debit: String = "", credit: String = "", balance: String) =
        listOf(40 to day, 120 to text, -380 to debit, -460 to credit, -550 to balance)
            .filter { it.second.isNotEmpty() }

    /** What Android hands over when an app shows a notification. */
    private fun notice(title: String, text: String) = with(running!!) {
        model.readNotice(BANK) { TokasModel.Notice("Example Bank", title, text, clock.instant()) }
    }

    /** Opens the inbox from the home screen and gives this answer to the only question. */
    private fun ComposeUiTest.answer(answer: String) {
        waitFor("1 payment to check")
        onNodeWithText("1 payment to check").performScrollTo().performClick()
        waitFor(answer)
        onNodeWithText(answer).performClick()
        waitFor("All done")
    }

    /** Stops the app and starts it again on this day. */
    private fun ComposeUiTest.day(date: String) {
        waitForIdle()
        running?.run {
            // Everything is done in order, so once this shows, all before it is saved.
            model.startReading()
            runBlocking {
                model.state.first { it is TokasModel.State.Open && it.found == TokasModel.Found.READING }
            }
            store.close()
        }
        val clock = Clock.fixed(Instant.parse("${date}T12:00:00+04:00"), ZoneOffset.UTC)
        val store = SqlStore(JdbcDatabase.open(folder.resolve("tokas.db"), key))
        val model = TokasModel(clock, DesktopPdfReader(), TrainedCategoryModel::load) { store }
        runBlocking { model.state.first { it is TokasModel.State.Open } }
        running = Running(model, clock, store)
        waitFor("Home")
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntil(text, PATIENCE) {
        onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() ||
            onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private companion object {
        const val BANK = "example.bank"
        const val PATIENCE = 15_000L
    }
}
