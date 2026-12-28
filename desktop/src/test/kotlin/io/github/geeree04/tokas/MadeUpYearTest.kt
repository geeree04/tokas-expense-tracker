package io.github.geeree04.tokas

import io.github.geeree04.tokas.engine.Months
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MadeUpYearTest {

    @Test
    fun everyMonthHasASalaryAndSomethingLeft() {
        val today = LocalDate.of(2027, 2, 28)
        val months = Months.all(madeUpYear(today).all(), YearMonth.from(today))
        assertEquals(12, months.size)
        for (month in months) {
            assertEquals(40_000_00, month.moneyIn().cents())
            assertFalse(month.left().isNegative, "${month.month()}")
        }
    }

    @Test
    fun nothingIsInTheFuture() {
        val today = LocalDate.of(2027, 3, 1)
        assertTrue(madeUpYear(today).all().none { it.day > today })
    }
}
