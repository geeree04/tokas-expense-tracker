package io.github.geeree04.tokas.screens.plan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.CashCount
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.GoalCheck
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.MonthSummary
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.RegularBill
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.draw
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.openModel
import io.github.geeree04.tokas.screens.parts.ordinal
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The plan pages in the whole app, with the stand-in storage. Today is 28 December. */
@OptIn(ExperimentalTestApi::class)
class PlanTest {

    private val store = InMemoryStore()
    private val today = MadeUp.day(12, 28)
    private val now = Instant.parse("${today}T14:00:00+04:00")

    @Test
    fun aBillThatIsDueTodayAddsItselfOnce() = runComposeUiTest {
        show()
        openPlan()
        onNodeWithText("Add a bill").performScrollTo().performClick()
        onNodeWithText("Give it a name").assertIsNotEnabled()
        onNodeWithContentDescription("Name of the bill").performTextInput("Internet")
        type("1140")
        onNodeWithText("Save Rs 1,140 a month").performClick()

        waitFor("Every 28th, next today")
        waitUntil { store.all().size == 1 }
        val added = store.all().single()
        assertEquals("Internet", added.note)
        assertEquals(today, added.day)
        assertEquals(PaidWith.BANK, added.paidWith)

        // Changing the price later does not add it again.
        onNodeWithText("Internet").performClick()
        type("5")
        onNodeWithText("Save Rs 11,405 a month").performClick()
        waitUntil { store.bills().single().amount == Money.rupees(11_405) }
        waitForIdle()
        assertEquals(1, store.all().size)
    }

    @Test
    fun aDeletedBillCanBeBroughtBack() = runComposeUiTest {
        store.saveBill(bill("Rent", 9_000, 1))
        show()
        openPlan()
        onNodeWithText("Rent").performClick()
        onNodeWithContentDescription("Delete").performClick()
        waitFor("Deleted Rent")
        onNodeWithText("Undo").performClick()
        waitUntil { store.bills().size == 1 }
    }

    @Test
    fun theGoalWarnsOnTheHomeScreen() = runComposeUiTest {
        store.saveAll(MadeUp.december) // Rs 40,000 in and Rs 24,100 spent
        show()
        openPlan()
        onNodeWithText("Set a goal").performClick()
        type("15000")
        onNodeWithText("Keep Rs 15,000 each month").performClick()

        waitFor("Only Rs 900 more to spend")
        onNodeWithContentDescription("Back").performClick()
        waitFor("Left to spend")
        onNodeWithText("Only Rs 900 more to spend").assertIsDisplayed()

        onNodeWithText("Only Rs 900 more to spend").performClick()
        onNodeWithText("Change the goal").performClick()
        onNodeWithContentDescription("Delete").performClick()
        waitFor("Set a goal")
        assertTrue(store.goal().isEmpty)
    }

    @Test
    fun missingCashCanBeAddedAsSpent() = runComposeUiTest {
        store.saveCashCount(CashCount.of(Money.rupees(500), today, emptyList()), now)
        show()
        openPlan()
        onNodeWithText("Rs 500").performScrollTo().assertIsDisplayed()
        onNodeWithText("Count my cash").performScrollTo().performClick()
        type("430")
        onNodeWithText("Rs 70 less than expected.").assertIsDisplayed()
        onNodeWithText("Save Rs 430").performClick()

        waitFor("Rs 430")
        val added = store.all().single()
        assertEquals(EntryKind.EXPENSE, added.kind)
        assertEquals(Money.rupees(70), added.amount)
        assertEquals(PaidWith.CASH, added.paidWith)
    }

    @Test
    fun extraCashCanBeLeftAlone() = runComposeUiTest {
        store.saveCashCount(CashCount.of(Money.rupees(500), today, emptyList()), now)
        show()
        openPlan()
        onNodeWithText("Count my cash").performScrollTo().performClick()
        type("900")
        onNodeWithText("From the ATM").assertIsDisplayed()
        onNodeWithText("Leave it").performClick()
        onNodeWithText("Save Rs 900").performClick()
        waitFor("Rs 900")
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun cashFromTheAtmIsNotSpent() = runComposeUiTest {
        show()
        openPlan()
        onNodeWithText("I took cash from the ATM").performScrollTo().performClick()
        type("1000")
        onNodeWithText("Save Rs 1,000").performClick()
        waitUntil { store.all().size == 1 }
        val month = MonthSummary.of(YearMonth.from(today), store.all())
        assertEquals(Money.ZERO, month.spent())
        assertEquals(Money.ZERO, month.moneyIn())
    }

    @Test
    fun aBillFormKeepsItsStartUnlessTheDayChanges() {
        val old = bill("Rent", 9_000, 1)
        val same = BillForm.edit(old).copy(name = "House").toBill(today, now)
        assertEquals(old.first, same.first)
        assertEquals(old.id, same.id)
        val moved = BillForm.edit(old).copy(dayOfMonth = 5).toBill(today, now)
        assertEquals(YearMonth.of(2027, 1), moved.first)

        val form = BillForm.edit(old).copy(amountText = "12.")
        assertEquals(form, BillForm.fromTexts(form.toTexts(), listOf(old)))
        assertNull(BillForm.fromTexts(form.toTexts(), emptyList()))
    }

    @Test
    fun anEmptyWalletIsAnAnswer() {
        assertNull(readCounted(""))
        assertEquals(Money.ZERO, readCounted("0"))
        assertEquals(Money.ZERO, readCounted("0.0"))
        assertEquals(Money(50), readCounted("0.5"))
    }

    @Test
    fun daysAreSaidRight() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "30th", "31st"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 30, 31).map(::ordinal),
        )
    }

    @Test
    fun picturesForComparing() {
        val bills = listOf(
            bill("Rent", 9_000, 1), bill("Internet", 1_140, 5), bill("Phone", 450, 31),
        )
        val month = MonthSummary.of(YearMonth.from(today), MadeUp.december)
        val goal = GoalCheck.of(month, Money.rupees(8_000), emptyList())
        for (time in listOf("14:00", "18:40", "21:00")) {
            save("plan-${time.replace(':', '-')}", picture(time, sharpness = 2f) { sky ->
                PlanScreen(goal, bills, Money.rupees(430), today, sky, {}, {}, {}, {}, {})
            })
        }
        save("plan-empty", picture("14:00") { sky ->
            PlanScreen(null, emptyList(), null, today, sky, {}, {}, {}, {}, {})
        })
        save("plan-large-letters", picture("21:00", 360, 740, 1.6f) { sky ->
            PlanScreen(goal, bills, Money.rupees(430), today, sky, {}, {}, {}, {}, {})
        })
        save("bill", picture("14:00") { sky ->
            BillPage(BillForm.edit(bills[2]), sky, {}, {}, {}, {})
        })
        save("goal", picture("21:00") { sky -> GoalPage(Money.rupees(8_000), sky, {}, {}) })
        save("count", picture("14:00") { sky ->
            CountPage(Money.rupees(430), sky, { _, _ -> }, {})
        })
        store.saveAll(MadeUp.december)
        store.saveGoal(Money.rupees(13_000), now)
        for (time in listOf("14:00", "21:00")) {
            val clock = Clock.fixed(Instant.parse("${today}T$time:00+04:00"), ZoneOffset.UTC)
            val model = openModel(store, clock)
            save("home-goal-${time.replace(':', '-')}", draw(390, 844) { App(model, clock) })
        }
    }

    private fun picture(
        time: String, width: Int = 390, height: Int = 844, letters: Float = 1f,
        sharpness: Float = 1f, content: @Composable (Sky) -> Unit,
    ) = draw(width, height, letters = letters, sharpness = sharpness) {
        val sky = Sky.at(Instant.parse("${today}T$time:00+04:00"))
        TokasTheme(sky) { content(sky) }
    }

    private fun bill(name: String, rupees: Long, day: Int) = RegularBill(
        UUID.randomUUID(), name, Money.rupees(rupees), Category.BILLS, PaidWith.BANK, day,
        YearMonth.of(2027, 1), now,
    )

    private fun ComposeUiTest.openPlan() {
        onNodeWithContentDescription("Plan").performClick()
        waitFor("Regular bills")
    }

    private fun ComposeUiTest.type(digits: String) {
        for (digit in digits) {
            // The days of the month have the same numbers, but they are chosen, not pressed.
            onNode(hasText("$digit") and hasClickAction() and !isSelectable())
                .performScrollTo().performClick()
        }
    }

    private fun ComposeUiTest.waitFor(text: String) =
        waitUntil { onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }

    private fun ComposeUiTest.show() {
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        val model = openModel(store, clock)
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) { App(model, clock) }
        }
    }
}
