package io.github.geeree04.tokas.screens.add

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.draw
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.openModel
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryEntryStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Uses the whole app with the stand-in storage, the way a finger would. */
@OptIn(ExperimentalTestApi::class)
class AddTest {

    private val store = InMemoryEntryStore()
    private val today = MadeUp.day(12, 28)

    private fun bus(daysAgo: Long) =
        MadeUp.spent(40, today.minusDays(daysAgo), Category.TRANSPORT, PaidWith.CASH, "Bus")

    @Test
    fun aUsualCashExpenseTakesThreeTaps() = runComposeUiTest {
        store.saveAll(listOf(bus(1), bus(2)))
        show()

        onNodeWithContentDescription("Add").performClick()
        onNodeWithText("Bus").performClick()
        onNodeWithText("Save Rs 40").performClick()

        waitUntil { store.all().size == 3 }
        assertEquals(1, store.all().count { it.day == today && it.note == "Bus" })
    }

    @Test
    fun aNewExpenseWithTheButtons() = runComposeUiTest {
        show()
        onNodeWithContentDescription("Add").performClick()
        onNodeWithText("Enter an amount").assertIsNotEnabled()
        for (key in listOf("3", "5", "0")) onNodeWithText(key).performScrollTo().performClick()
        onNodeWithText("Food").performScrollTo().performClick()
        onNodeWithText("Juice").performScrollTo().performClick()
        onNodeWithText("Save Rs 350").performClick()

        waitUntil { store.all().isNotEmpty() }
        val saved = store.all().single()
        assertEquals(Money.rupees(350), saved.amount)
        assertEquals(Category.FOOD, saved.category)
        assertEquals(PaidWith.JUICE, saved.paidWith)
        waitUntil { onAllNodesWithText("Today, Juice").fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun aLineOfWords() = runComposeUiTest {
        show()
        onNodeWithContentDescription("Add").performClick()
        onNodeWithContentDescription("What was it?").performScrollTo().performTextInput("bus 40")
        onNodeWithText("Save Rs 40").performClick()

        waitUntil { store.all().isNotEmpty() }
        assertEquals("bus", store.all().single().note)
    }

    @Test
    fun savingsCanGoBothWays() = runComposeUiTest {
        show()
        onNodeWithContentDescription("Add").performClick()
        onNodeWithText("Savings").performScrollTo().performClick()
        onNodeWithText("Food").assertDoesNotExist()
        onNodeWithText("Take out").performClick()
        onNodeWithText("9").performScrollTo().performClick()
        onNodeWithText("Save Rs 9").performClick()

        waitUntil { store.all().isNotEmpty() }
        assertEquals(EntryKind.FROM_SAVINGS, store.all().single().kind)
    }

    @Test
    fun anEntryCanBeChangedDeletedAndBroughtBack() = runComposeUiTest {
        store.save(MadeUp.spent(60, today, Category.FOOD, PaidWith.CASH, "Dholl puri"))
        show()
        onNodeWithText("Dholl puri").performScrollTo().performClick()
        onNodeWithText("0").performScrollTo().performClick()
        onNodeWithText("Save Rs 600").performClick()
        waitUntil { store.all().single().amount == Money.rupees(600) }

        waitUntil { onAllNodesWithText("Dholl puri").fetchSemanticsNodes().size == 1 }
        onNodeWithText("Dholl puri").performScrollTo().performClick()
        onNodeWithContentDescription("Delete entry").performClick()
        waitUntil { onAllNodesWithText("Deleted Dholl puri").fetchSemanticsNodes().size == 1 }
        assertTrue(store.all().isEmpty())

        onNodeWithText("Undo").performClick()
        waitUntil { store.all().size == 1 }
    }

    @Test
    fun closingSavesNothing() = runComposeUiTest {
        show()
        onNodeWithContentDescription("Add").performClick()
        onNodeWithText("7").performScrollTo().performClick()
        onNodeWithContentDescription("Close").performClick()
        onNodeWithText("Left to spend").assertIsDisplayed()
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun picturesForComparing() {
        val form = EntryForm.new(today).write("taxi 350", today)
        val usual = listOf(
            bus(1),
            MadeUp.spent(60, today, Category.FOOD, PaidWith.CASH, "Dholl puri"),
            MadeUp.spent(120, today, Category.FOOD, PaidWith.JUICE, "Lunch at work"),
        )
        for (time in listOf("14:00", "18:40", "21:00")) {
            save("add-${time.replace(':', '-')}", picture(form, time, usual, sharpness = 2f))
        }
        save("add-empty", picture(EntryForm.new(today), "14:00", emptyList()))
        save("add-edit", picture(EntryForm.edit(usual[1]), "21:00", usual))
        save("add-income", picture(EntryForm.new(today).choose(EntryKind.INCOME), "14:00", usual))
        save("add-large-letters", picture(form, "14:00", usual, 360, 740, letters = 1.6f))
        save("add-wide", picture(form, "14:00", usual, 1100, 720))
    }

    private fun picture(
        form: EntryForm, time: String, usual: List<Entry>,
        width: Int = 390, height: Int = 844, letters: Float = 1f, sharpness: Float = 1f,
    ) = draw(width, height, letters = letters, sharpness = sharpness) {
        val sky = Sky.at(Instant.parse("${today}T$time:00+04:00"))
        TokasTheme(sky) { AddScreen(form, today, sky, usual, {}, {}, {}, {}) }
    }

    private fun ComposeUiTest.show() {
        val clock = Clock.fixed(Instant.parse("${today}T14:00:00+04:00"), ZoneOffset.UTC)
        val model = openModel(store, clock)
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) { App(model, clock) }
        }
    }
}
