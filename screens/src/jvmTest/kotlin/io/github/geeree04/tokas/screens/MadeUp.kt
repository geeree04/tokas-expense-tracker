package io.github.geeree04.tokas.screens

import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import java.time.Instant
import java.time.LocalDate

/** The made-up months of the design pictures. */
object MadeUp {

    private val changed: Instant = Instant.parse("2026-12-28T06:00:00Z")

    val december: List<Entry> = listOf(
        Entry.income(Money.rupees(40_000), day(12, 1), "Salary", changed),
        Entry.toSavings(Money.rupees(6_000), day(12, 2), "", changed),
        spent(7_115, day(12, 9), Category.FOOD, PaidWith.CARD, "Food of the month"),
        spent(5_075, day(12, 3), Category.BILLS, PaidWith.BANK, "Internet and phone"),
        spent(3_180, day(12, 10), Category.TRANSPORT, PaidWith.CASH, "Bus"),
        spent(4_350, day(12, 12), Category.SHOPPING, PaidWith.CARD, "Shoes"),
        spent(1_895, day(12, 19), Category.GOING_OUT, PaidWith.CASH, ""),
        spent(1_140, day(12, 26), Category.BILLS, PaidWith.JUICE, "Electricity"),
        spent(1_285, day(12, 27), Category.FOOD, PaidWith.CARD, "Groceries"),
        spent(60, day(12, 28), Category.FOOD, PaidWith.CASH, "Dholl puri"),
    )

    val halfAYear: List<Entry> = december +
        month(11, 9_120, 6_090, 3_540, 2_380, 2_470) +
        month(10, 9_870, 6_120, 3_610, 4_900, 2_800) +
        month(9, 12_000, 6_200, 4_000, 7_000, 3_500) +
        month(8, 11_000, 6_050, 3_500, 6_000, 3_000) +
        month(7, 11_500, 6_100, 3_500, 7_000, 3_000)

    private fun month(month: Int, vararg rupees: Long): List<Entry> =
        listOf(Entry.income(Money.rupees(40_000), day(month, 1), "Salary", changed)) +
            rupees.zip(Category.entries).map { (amount, category) ->
                spent(amount, day(month, 15), category, PaidWith.CARD, "")
            }

    fun spent(
        rupees: Long,
        day: LocalDate,
        category: Category,
        paidWith: PaidWith,
        note: String,
    ): Entry = Entry.expense(Money.rupees(rupees), day, category, paidWith, note, changed)

    fun day(month: Int, day: Int): LocalDate = LocalDate.of(2026, month, day)
}
