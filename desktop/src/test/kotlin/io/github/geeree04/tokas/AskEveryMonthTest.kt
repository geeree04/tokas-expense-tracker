package io.github.geeree04.tokas

import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.Months
import io.github.geeree04.tokas.engine.ask.Answer
import io.github.geeree04.tokas.engine.ask.PlainQuestions
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** Questions add up the entries on their own. They have to agree with the months on the screen. */
class AskEveryMonthTest {

    private val today = LocalDate.of(2027, 2, 28)
    private val entries = madeUpYear(today).all()
    private val questions = PlainQuestions(entries)
    private val months = Months.all(entries, YearMonth.from(today))

    @Test
    fun everyAnswerIsWhatTheMonthShows() {
        for (month in months) {
            val name = month.month().format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
            assertEquals(month.spent(), ask("How much did I spend in $name?"))
            assertEquals(month.moneyIn(), ask("How much did I earn in $name?"))
            assertEquals(month.saved(), ask("How much did I save in $name?"))
            assertEquals(month.left(), ask("How much was left in $name?"))
            assertEquals(month.kept(), ask("How much did I keep in $name?"))
            for ((category, word) in Words) {
                assertEquals(
                    month.spentOn(category), ask("How much did I spend on $word in $name?"),
                    "$category in $name",
                )
            }
        }
    }

    @Test
    fun theWholeYearIsTheSumOfItsMonths() {
        val spent = months.fold(Money.ZERO) { sum, month -> sum.plus(month.spent()) }
        assertEquals(spent, ask("How much did I spend in the last 12 months?"))
        assertEquals(spent, ask("How much have I spent in total?"))
        assertEquals(
            Money(Math.round(spent.cents() / 12.0)),
            ask("How much do I spend on average per month?"),
        )
    }

    private fun ask(text: String): Money {
        val question = questions.read(text, today).orElseThrow { AssertionError(text) }
        return Answer.to(question, entries).amount
    }

    private companion object {
        val Words = mapOf(
            Category.FOOD to "food",
            Category.BILLS to "bills",
            Category.TRANSPORT to "transport",
            Category.SHOPPING to "shopping",
            Category.GOING_OUT to "going out",
        )
    }
}
