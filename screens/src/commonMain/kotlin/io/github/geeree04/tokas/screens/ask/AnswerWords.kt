package io.github.geeree04.tokas.screens.ask

import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.ask.Answer
import io.github.geeree04.tokas.engine.ask.Question
import io.github.geeree04.tokas.engine.ask.Question.Measure
import io.github.geeree04.tokas.screens.parts.dayInSentence
import io.github.geeree04.tokas.screens.parts.fullName
import io.github.geeree04.tokas.screens.parts.label
import java.time.LocalDate
import java.time.YearMonth

/** The answer itself, in large letters. */
internal fun headline(answer: Answer, today: LocalDate): String {
    val measure = answer.question.measure
    return when {
        !answer.isKnown -> "I don't know"
        measure == Measure.HOW_OFTEN -> when (val times = answer.entries.size) {
            0 -> "Never"
            1 -> "Once"
            2 -> "Twice"
            else -> "$times times"
        }
        measure == Measure.LATEST ->
            dayInSentence(answer.entries.single().day, today).replaceFirstChar { it.uppercase() }
        else -> answer.amount.format()
    }
}

/**
 * How the question was understood, in full. If it was read wrongly, this shows it. "Spent on
 * Transport by Juice, January 2027".
 */
internal fun understood(question: Question, today: LocalDate): String {
    val what = when (question.measure!!) {
        Measure.SPENT -> "Spent"
        Measure.MONEY_IN -> "Money in"
        Measure.SAVED -> "Put into savings"
        Measure.KEPT -> "Not spent"
        Measure.LEFT -> "Neither spent nor saved"
        Measure.HOW_OFTEN -> "Payments"
        Measure.LARGEST -> "Largest expense"
        Measure.LATEST -> "Last payment"
        Measure.A_MONTH -> "Spent in a month, on average"
    }
    val about = when {
        question.words.isNotEmpty() -> " with \"${question.words.joinToString(" ")}\" in the note"
        else -> ""
    }
    val category = question.category?.let { " on ${it.label.lowercase()}" }.orEmpty()
    val how = when (question.paidWith) {
        null -> ""
        PaidWith.CASH -> " in cash"
        PaidWith.JUICE -> " by Juice"
        PaidWith.CARD -> " by card"
        PaidWith.BANK -> " by bank transfer"
    }
    return "$what$category$how$about, ${period(question, today)}"
}

internal fun period(question: Question, today: LocalDate): String {
    val from = question.from ?: return "everything until today"
    val to = question.to
    val month = YearMonth.from(from)
    return when {
        from == to -> dayInSentence(from, today)
        from == month.atDay(1) && to == month.atEndOfMonth() -> month.fullName
        from.dayOfYear == 1 && to == LocalDate.of(from.year, 12, 31) -> "${from.year}"
        else -> "${dayInSentence(from, today)} to ${dayInSentence(to, today)}"
    }
}

/** Why there is no answer. */
internal fun whyUnknown(question: Question): String =
    if (question.words.isEmpty()) "Nothing is written down for this time."
    else "No note has \"${question.words.joinToString(" ")}\" in it."
