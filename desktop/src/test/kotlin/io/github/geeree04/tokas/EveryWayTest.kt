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
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.receipt.PaymentText
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.voice.SpokenLanguage
import io.github.geeree04.tokas.screens.voice.Voice
import io.github.geeree04.tokas.store.SqlStore
import io.github.geeree04.tokas.store.desktop.JdbcDatabase
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * All parts of version 0.2 together: the real screens, the real sums and the real encrypted file.
 * Only the camera and the listening are played. Everything here is made up.
 */
@OptIn(ExperimentalTestApi::class)
class EveryWayTest {

    private companion object {
        /** For slow computers, because this really writes to the disk. */
        const val PATIENCE = 15_000L
    }

    private enum class Way { SAID, JUICE, RECEIPT }

    private class Running(val file: File, val model: TokasModel, val clock: Clock, val store: SqlStore)

    private val folder: File = Files.createTempDirectory("tokas-ways").toFile()
    private val key = ByteArray(32) { it.toByte() }
    private var running by mutableStateOf<Running?>(null)
    private val voice = PlayedVoice()

    @AfterTest
    fun cleanUp() {
        running?.store?.close()
        folder.deleteRecursively()
    }

    @Test
    fun onePaymentEnteredThreeWaysIsCountedOnceInEveryOrder() = runComposeUiTest {
        showApp()
        for (first in Way.entries) for (second in Way.entries - first) {
            val order = listOf(first, second) + (Way.entries - first - second)
            start(folder.resolve("$order.db"), "2027-02-10")
            order.forEachIndexed { i, way -> enter(way, isFirst = i == 0) }

            val taxi = running!!.store.all().single()
            assertEquals(Money.rupees(350), taxi.amount, "$order")
            assertEquals(Category.TRANSPORT, taxi.category, "$order")
            waitFor("Rs 350", "the total is $order")
        }
    }

    @Test
    fun whatIsLeftAtTheEndOfAMonthIsOfferedOnce() = runComposeUiTest {
        showApp()
        val file = folder.resolve("month.db")
        start(file, "2027-02-10")
        val salary = Entry.income(
            Money.rupees(40_000), LocalDate.of(2027, 2, 1), "Salary", running!!.clock.instant(),
        )
        running!!.model.save(salary)
        enter(Way.JUICE, isFirst = true)

        start(file, "2027-03-01")
        waitFor("February ended with Rs 39,650 left.")
        onNodeWithText("Put it in savings").performScrollTo().performClick()
        waitUntil(timeoutMillis = PATIENCE) { !exists("Put it in savings") }
        val saved = running!!.store.all().single { it.kind == EntryKind.TO_SAVINGS }
        assertEquals(Money.rupees(39_650), saved.amount)
        assertEquals(LocalDate.of(2027, 2, 28), saved.day)

        running!!.model.delete(saved)
        waitUntil(timeoutMillis = PATIENCE) {
            running!!.store.all().none { it.kind == EntryKind.TO_SAVINGS }
        }
        start(file, "2027-03-02")
        waitForIdle()
        assertEquals(false, exists("Put it in savings"))
    }

    @Test
    fun leavingItIsRememberedToo() = runComposeUiTest {
        showApp()
        val file = folder.resolve("left.db")
        start(file, "2027-03-01")
        running!!.model.save(
            Entry.income(
                Money.rupees(500), LocalDate.of(2027, 2, 1), "Refund", running!!.clock.instant(),
            ),
        )
        waitFor("February ended with Rs 500 left.")
        onNodeWithText("Leave it").performScrollTo().performClick()
        waitUntil(timeoutMillis = PATIENCE) { !exists("Leave it") }
        assertEquals(1, running!!.store.all().size)
        start(file, "2027-03-02")
        waitForIdle()
        assertEquals(false, exists("Leave it"))
    }

    private fun ComposeUiTest.enter(way: Way, isFirst: Boolean) {
        val model = running!!.model
        when (way) {
            Way.SAID -> {
                onNodeWithContentDescription("Add").performClick()
                waitFor("Money in")
                onNodeWithContentDescription("Say it").performScrollTo().performClick()
                voice.state = Voice.State.Heard(listOf("three hundred and fifty rupees taxi"))
                press(if (isFirst) "Save Rs 350" else "The same")
                waitUntil(timeoutMillis = PATIENCE) { voice.state == Voice.State.Quiet }
            }
            Way.JUICE -> read(
                model, isFirst,
                "MCB Juice\nPayment successful\nAmount: Rs 350.00\nMerchant: Corner Taxi\n" +
                    "Date: 10/02/2027 09:10\nReference: AB12345678",
            )
            Way.RECEIPT -> read(
                model, isFirst, "CORNER TAXI\n10/02/2027 09:10\nRide 350.00\nTOTAL 350.00",
            )
        }
        waitUntil(timeoutMillis = PATIENCE) { exists("Home") }
        waitUntil(timeoutMillis = PATIENCE) {
            running!!.store.drafts().isEmpty() && running!!.store.all().isNotEmpty()
        }
    }

    private fun ComposeUiTest.read(model: TokasModel, isFirst: Boolean, text: String) {
        model.startReading()
        model.readPayment(PaymentText.lines(text))
        waitFor("To check")
        press(if (isFirst) "Add it" else "Yes, the same")
        waitFor("All done")
        onNodeWithContentDescription("Back").performClick()
    }

    private fun ComposeUiTest.showApp() = setContent {
        running?.let { app ->
            key(app) {
                CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                    App(app.model, app.clock, voice = voice)
                }
            }
        }
    }

    /** Stops the app and starts it again on this day. */
    private fun ComposeUiTest.start(file: File, date: String) {
        waitForIdle()
        running?.store?.close()
        val clock = Clock.fixed(Instant.parse("${date}T12:00:00+04:00"), ZoneOffset.UTC)
        val store = SqlStore(JdbcDatabase.open(file, key))
        val model = TokasModel(clock) { store }
        runBlocking { model.state.first { it is TokasModel.State.Open } }
        running = Running(file, model, clock, store)
        waitUntil(timeoutMillis = PATIENCE) { exists("Home") }
    }

    private fun ComposeUiTest.press(text: String) {
        waitFor(text)
        onNodeWithText(text).performClick()
    }

    private fun ComposeUiTest.waitFor(text: String, why: String = text) =
        waitUntil(why, PATIENCE) { exists(text) }

    private fun ComposeUiTest.exists(text: String): Boolean =
        onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() ||
            onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty()

    private class PlayedVoice : Voice {
        override var state: Voice.State by mutableStateOf(Voice.State.Quiet)
        override val language = SpokenLanguage.ENGLISH

        override fun listen(language: SpokenLanguage) {
            state = Voice.State.Listening()
        }

        override fun stop() {
            state = Voice.State.Quiet
        }
    }
}
