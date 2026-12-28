package io.github.geeree04.tokas.screens.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.RegularBill
import io.github.geeree04.tokas.engine.inbox.Draft
import io.github.geeree04.tokas.engine.inbox.Match
import io.github.geeree04.tokas.engine.inbox.Source
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.Page
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.add.EntryForm
import io.github.geeree04.tokas.screens.draw
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.openModel
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The inbox in the whole app, with the stand-in storage. Today is 28 December. */
@OptIn(ExperimentalTestApi::class)
class InboxTest {

    private val store = InMemoryStore()
    private val today = MadeUp.day(12, 28)
    private val now = Instant.parse("${today}T14:00:00+04:00")
    private val taxi = draft(Source.JUICE, 350, today, Category.TRANSPORT, "Taxi")

    @Test
    fun aDraftCountsOnlyAfterOneTap() = runComposeUiTest {
        store.addDrafts(listOf(taxi))
        show()
        onNodeWithText("1 payment to check").performClick()
        waitFor("Add it")
        assertTrue(store.all().isEmpty())

        onNodeWithText("Add it").performClick()
        waitFor("All done")
        assertEquals(listOf("Taxi"), store.all().map { it.note })
        onNodeWithContentDescription("Back").performClick()
        waitFor("Spent so far")
        waitUntil { onAllNodesWithText("1 payment to check").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theSamePaymentIsKeptOnce() = runComposeUiTest {
        val typed = MadeUp.spent(350, today.minusDays(1), Category.TRANSPORT, PaidWith.CASH, "Taxi home")
        store.save(typed)
        store.addDrafts(listOf(taxi))
        show()
        openInbox()
        waitFor("You already have Taxi home, Rs 350, yesterday. Is it the same payment?")
        onNodeWithText("Yes, the same").performClick()
        waitFor("All done")
        assertEquals(listOf(typed), store.all())
    }

    @Test
    fun anotherPaymentWithTheSameAmountIsAddedToo() = runComposeUiTest {
        store.save(MadeUp.spent(350, today, Category.TRANSPORT, PaidWith.CASH, "Taxi there"))
        store.addDrafts(listOf(taxi))
        show()
        openInbox()
        onNodeWithText("No, add it").performClick()
        waitFor("All done")
        assertEquals(2, store.all().size)
    }

    @Test
    fun aRealPaymentTakesThePlaceOfTheExpectedBill() = runComposeUiTest {
        store.saveBill(
            RegularBill(
                UUID.randomUUID(), "Internet", Money.rupees(1_140), Category.BILLS, PaidWith.BANK,
                31, YearMonth.of(2026, 12), now,
            ),
        )
        store.addDrafts(listOf(draft(Source.JUICE, 1_190, today, Category.BILLS, "")))
        show()
        openInbox()
        waitFor("Is this your regular bill Internet, Rs 1,140, 31 Dec?")
        onNodeWithText("Yes, the same").performClick()
        waitFor("All done")
        val paid = store.all().single()
        assertEquals("Internet", paid.note)
        assertEquals(Money.rupees(1_190), paid.amount)
        assertEquals(today, paid.day)
    }

    @Test
    fun anUnclearAmountIsAskedAndThenComparedToo() = runComposeUiTest {
        store.save(MadeUp.spent(60, today, Category.FOOD, PaidWith.CASH, "Dholl puri"))
        store.addDrafts(listOf(draft(Source.RECEIPT, null, today, Category.FOOD, "Snack")))
        show()
        openInbox()
        onNodeWithText("Amount not clear").assertExists()
        onNodeWithText("How much was it?").performClick()
        waitFor("Enter an amount")
        for (digit in "60") {
            onNode(hasText("$digit") and hasClickAction() and !isSelectable())
                .performScrollTo().performClick()
        }
        onNodeWithText("Save Rs 60").performClick()

        waitFor("You already have Dholl puri, Rs 60, today. Is it the same payment?")
        assertEquals(1, store.all().size)
        onNodeWithText("No, add it").performClick()
        waitFor("All done")
        assertEquals(setOf("Dholl puri", "Snack"), store.all().map { it.note }.toSet())
    }

    @Test
    fun aThrownAwayDraftCanBeBroughtBack() = runComposeUiTest {
        store.addDrafts(listOf(taxi))
        show()
        openInbox()
        onNodeWithContentDescription("Throw away Taxi").performClick()
        waitFor("Deleted Taxi")
        assertTrue(store.drafts().isEmpty())
        onNodeWithText("Undo").performClick()
        waitFor("Add it")
        assertEquals(listOf(taxi), store.drafts())
    }

    @Test
    fun whatIsBeingFilledInSurvivesAPause() {
        val form = EntryForm.fillIn(taxi).copy(amountText = "35.")
        val page = Page.OfDraft(taxi, form)
        val state = TokasModel.State.Open(
            emptyList(), waiting = listOf(TokasModel.Waiting(taxi, null)),
        )
        val scope = androidx.compose.runtime.saveable.SaverScope { true }
        val saved = with(Page.saver(state)) { scope.save(page) }!!
        assertEquals(page, Page.saver(state).restore(saved))
        assertEquals(null, Page.saver(state.copy(waiting = emptyList())).restore(saved))
    }

    @Test
    fun writingANoteKeepsWhatWasRead() {
        val form = EntryForm.fillIn(taxi).write("Taxi 40 card", today)
        val filledIn = form.toDraft(taxi, today)
        assertEquals(Money.rupees(350), filledIn.amount)
        assertEquals(PaidWith.JUICE, filledIn.paidWith)
        assertEquals("Taxi 40 card", filledIn.note)
        assertEquals(taxi.id, filledIn.id)
    }

    @Test
    fun picturesForComparing() {
        val typed = MadeUp.spent(1_285, MadeUp.day(12, 27), Category.FOOD, PaidWith.CARD, "Groceries")
        val waiting = listOf(
            TokasModel.Waiting(taxi, null),
            TokasModel.Waiting(
                draft(Source.RECEIPT, 1_285, MadeUp.day(12, 27), Category.FOOD, "Corner shop"),
                Match(typed, false),
            ),
            TokasModel.Waiting(
                draft(Source.RECEIPT, null, MadeUp.day(12, 26), null, "Faded receipt"), null,
            ),
        )
        for (time in listOf("14:00", "18:40", "21:00")) {
            save("inbox-${time.replace(':', '-')}", picture(time, sharpness = 2f) { sky ->
                InboxScreen(waiting, today, sky, {}, { _, _ -> }, {}, {}, {}, {}, {})
            })
        }
        save("inbox-large-letters", picture("14:00", 360, 740, 1.6f) { sky ->
            InboxScreen(waiting, today, sky, {}, { _, _ -> }, {}, {}, {}, {}, {})
        })
        store.saveAll(MadeUp.december)
        store.addDrafts(waiting.map { it.draft })
        for (time in listOf("14:00", "21:00")) {
            val clock = Clock.fixed(Instant.parse("${today}T$time:00+04:00"), ZoneOffset.UTC)
            val model = openModel(store, clock)
            save("home-inbox-${time.replace(':', '-')}", draw(390, 844) { App(model, clock) })
        }
    }

    private fun picture(
        time: String, width: Int = 390, height: Int = 844, letters: Float = 1f,
        sharpness: Float = 1f, content: @Composable (Sky) -> Unit,
    ) = draw(width, height, letters = letters, sharpness = sharpness) {
        val sky = Sky.at(Instant.parse("${today}T$time:00+04:00"))
        TokasTheme(sky) { content(sky) }
    }

    private fun draft(
        source: Source, rupees: Long?, day: LocalDate, category: Category?, note: String,
    ) = Draft(
        UUID.randomUUID(), source, EntryKind.EXPENSE, rupees?.let(Money::rupees), day, category,
        PaidWith.JUICE, note, now,
    )

    private fun ComposeUiTest.openInbox() {
        onNodeWithText("1 payment to check").performClick()
        waitFor("To check")
    }

    private fun ComposeUiTest.waitFor(text: String) =
        waitUntil { onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }

    private fun ComposeUiTest.show() {
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        val model = openModel(store, clock)
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) { App(model, clock) }
        }
        waitFor("1 payment to check")
    }
}
