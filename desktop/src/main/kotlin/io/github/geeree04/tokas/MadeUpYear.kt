package io.github.geeree04.tokas

import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

private class Habit(
    val note: String,
    val category: Category,
    val paidWith: PaidWith,
    val rupees: IntRange,
    vararg val days: Int,
)

private val HABITS = listOf(
    Habit("Rent", Category.BILLS, PaidWith.BANK, 9_000..9_000, 5),
    Habit("Electricity", Category.BILLS, PaidWith.JUICE, 900..1_500, 18),
    Habit("Internet", Category.BILLS, PaidWith.BANK, 1_140..1_140, 10),
    Habit("Groceries", Category.FOOD, PaidWith.CARD, 1_100..2_300, 4, 13, 24),
    Habit("Dholl puri", Category.FOOD, PaidWith.CASH, 40..120, 3, 9, 16, 21, 27),
    Habit("Bus", Category.TRANSPORT, PaidWith.CASH, 40..80, 2, 6, 11, 15, 20, 25),
    Habit("Taxi", Category.TRANSPORT, PaidWith.JUICE, 250..600, 14),
    Habit("Shoes", Category.SHOPPING, PaidWith.CARD, 900..3_800, 12),
    Habit("Cinema", Category.GOING_OUT, PaidWith.CARD, 400..1_900, 19),
)

/**
 * A year of someone who does not exist, to show the app without showing anyone's money. It is kept
 * in memory only, so the real data is not opened and nothing is saved.
 */
internal fun madeUpYear(today: LocalDate): InMemoryStore {
    // The same figures every time.
    val random = Random(2027)
    val written = Instant.parse("2027-01-01T00:00:00Z")
    val store = InMemoryStore()
    for (monthsAgo in 11L downTo 0L) {
        val month = YearMonth.from(today).minusMonths(monthsAgo)
        val entries = mutableListOf(
            Entry.income(Money.rupees(40_000), month.atDay(1), "Salary", written),
            Entry.toSavings(
                Money.rupees(random.nextLong(3, 9) * 1_000), month.atDay(2), "", written,
            ),
        )
        for (habit in HABITS) {
            for (day in habit.days) {
                val rupees = habit.rupees.random(random).toLong()
                entries += Entry.expense(
                    Money.rupees(rupees), month.atDay(day), habit.category, habit.paidWith,
                    habit.note, written,
                )
            }
        }
        store.saveAll(entries.filter { it.day <= today })
    }
    store.saveGoal(Money.rupees(8_000), written)
    return store
}
