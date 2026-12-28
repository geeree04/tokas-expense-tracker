package io.github.geeree04.tokas.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.MonthSummary
import io.github.geeree04.tokas.engine.Months
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.home.ringParts
import io.github.geeree04.tokas.screens.home.shareLeft
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.look.TokasColors
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.months.MonthsScreen
import io.github.geeree04.tokas.screens.months.monthsInChart
import io.github.geeree04.tokas.store.InMemoryStore
import io.github.geeree04.tokas.store.TokasStore
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@OptIn(ExperimentalTestApi::class)
class DashboardTest {

    @Test
    fun theHomeScreenShowsTheMadeUpMonth() = runComposeUiTest {
        show(MadeUp.december, "14:00")

        onNodeWithText("December").assertIsDisplayed()
        onNodeWithContentDescription("Rs 9,900").assertIsDisplayed()
        onNodeWithText("Rs 40,000").assertIsDisplayed()
        onNodeWithText("Rs 24,100").assertIsDisplayed()
        onAllNodesWithText("Rs 6,000").onFirst().assertIsDisplayed()
        onNodeWithText("8,460", substring = true).assertIsDisplayed()
    }

    @Test
    fun theNightShowsTheSameNumbersAndHowMuchADay() = runComposeUiTest {
        show(MadeUp.december, "21:00")

        onNodeWithText("9,900").assertIsDisplayed()
        onNodeWithText("Rs 2,475 a day").assertIsDisplayed()
        onNodeWithText("4 days to go").assertIsDisplayed()
    }

    @Test
    fun aNewUserIsToldWhatToDo() = runComposeUiTest {
        show(emptyList(), "14:00")

        onNodeWithText("Nothing here yet").assertIsDisplayed()
        onNodeWithContentDescription("Rs 0").assertIsDisplayed()

        onNodeWithText("Months").performClick()
        onNodeWithText("Nothing in this month").assertIsDisplayed()
    }

    @Test
    fun spendingTooMuchIsSaidInWords() = runComposeUiTest {
        show(listOf(income(300), expense(500)), "14:00")

        onNodeWithText("Overspent").assertIsDisplayed()
        onNodeWithContentDescription("-Rs 200").assertIsDisplayed()
    }

    @Test
    fun withoutASalaryYetNobodyHasSpentTooMuch() = runComposeUiTest {
        show(listOf(expense(500)), "14:00")

        onNodeWithText("Spent so far").assertIsDisplayed()
        onNodeWithText("Overspent").assertDoesNotExist()
    }

    @Test
    fun lookingBackGoesFromMonthToMonth() = runComposeUiTest {
        show(MadeUp.halfAYear, "14:00")
        onNodeWithText("Months").performClick()
        onNodeWithText("December 2026").assertIsDisplayed()

        onNodeWithContentDescription("Month before").performClick()
        onNodeWithText("November 2026").assertIsDisplayed()
        onNodeWithContentDescription("Rs 16,400").assertIsDisplayed()
        onNodeWithText("3,700 less").assertIsDisplayed()

        onNodeWithContentDescription("Month after").performClick()
        onNodeWithText("December 2026").assertIsDisplayed()
        onNodeWithContentDescription("Month after").assertDoesNotExist()
    }

    @Test
    fun aMonthListsAllItsEntries() = runComposeUiTest {
        show(MadeUp.halfAYear, "14:00")
        onNodeWithText("Months").performClick()
        for (note in listOf("Dholl puri", "Electricity", "Shoes", "Salary")) {
            onNode(hasScrollToNodeAction()).performScrollToNode(hasText(note))
            onAllNodesWithText(note).onFirst().assertIsDisplayed()
        }
    }

    @Test
    fun theChartEndsWithTheChosenMonthWhenItCan() {
        assertEquals(0..0, monthsInChart(count = 1, chosen = 0))
        assertEquals(0..4, monthsInChart(count = 12, chosen = 0))
        assertEquals(3..7, monthsInChart(count = 12, chosen = 3))
        assertEquals(7..11, monthsInChart(count = 12, chosen = 11))
        assertEquals(0..2, monthsInChart(count = 3, chosen = 2))
    }

    @Test
    fun theRingIsNeverMoreThanFull() {
        val months = listOf(
            emptyList(),
            MadeUp.december,
            listOf(expense(500)),
            listOf(expense(50_000), income(40_000)),
            listOf(income(100), saving(500)),
        )
        for (entries in months) {
            val month = MonthSummary.of(YearMonth.of(2026, 12), entries)
            val parts = ringParts(month, TokasColors.Night::of, TokasColors.Night.saved)
            assert(parts.sumOf { it.share.toDouble() } <= 1.0001)
            assert(shareLeft(month) in 0f..1f)
        }
    }

    @Test
    fun picturesForComparing() {
        for (time in listOf("14:00", "18:40", "19:08", "21:00")) {
            val name = time.replace(':', '-')
            save("home-$name", draw(390, 844, sharpness = 2f) { AppAt(MadeUp.december, time) })
        }
        save("home-empty", draw(390, 844) { AppAt(emptyList(), "10:00") })
        save("home-large-letters", draw(360, 740, letters = 1.6f) { AppAt(MadeUp.december, "14:00") })
        save("home-night-large-letters", draw(360, 740, letters = 1.6f) { AppAt(MadeUp.december, "21:00") })
        val large = listOf(income(123_456_789), expense(98_765_432))
        save("home-large-amounts", draw(320, 640) { AppAt(large, "14:00") })
        for (time in listOf("14:00", "21:00")) {
            val name = time.replace(':', '-')
            save("months-$name", draw(390, 844, sharpness = 2f) { MonthsAt(time) })
        }
        save("home-wide", draw(1100, 720) { AppAt(MadeUp.december, "14:00") })
    }

    @Composable
    private fun MonthsAt(time: String) {
        val today = MadeUp.day(12, 28)
        val sky = Sky.at(Instant.parse("${today}T$time:00+04:00"))
        TokasTheme(sky) {
            MonthsScreen(
                months = Months.all(MadeUp.halfAYear, YearMonth.from(today)),
                chosen = YearMonth.of(2026, 11),
                today = today,
                sky = sky,
                onChoose = {},
                onAsk = {},
                onEntry = {},
            )
        }
    }

    private fun ComposeUiTest.show(entries: List<Entry>, time: String) =
        setContent { FrozenApp(entries, time) }

    private fun income(rupees: Long) =
        Entry.income(Money.rupees(rupees), MadeUp.day(12, 1), "", Instant.EPOCH)

    private fun saving(rupees: Long) =
        Entry.toSavings(Money.rupees(rupees), MadeUp.day(12, 1), "", Instant.EPOCH)

    private fun expense(rupees: Long) =
        MadeUp.spent(rupees, MadeUp.day(12, 5), Category.FOOD, PaidWith.CASH, "")
}

@Composable
private fun FrozenApp(entries: List<Entry>, time: String) =
    CompositionLocalProvider(LocalFrozenMotion provides 0f) {
        AppAt(entries, time)
    }

@Composable
fun AppAt(entries: List<Entry>, time: String) {
    val clock = Clock.fixed(Instant.parse("2026-12-28T$time:00+04:00"), ZoneOffset.UTC)
    App(remember { openModel(InMemoryStore().apply { saveAll(entries) }, clock) }, clock)
}

/** A model that has finished opening, so that a test sees the first screen at once. */
fun openModel(store: TokasStore, clock: Clock): TokasModel =
    TokasModel(clock) { store }.also { model ->
        runBlocking { model.state.first { it is TokasModel.State.Open } }
    }
