package io.github.geeree04.tokas.screens.parts

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.inbox.Draft
import io.github.geeree04.tokas.engine.inbox.Source
import io.github.geeree04.tokas.screens.look.Icons
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

internal val Category.label: String
    get() = when (this) {
        Category.FOOD -> "Food"
        Category.BILLS -> "Bills"
        Category.TRANSPORT -> "Transport"
        Category.SHOPPING -> "Shopping"
        Category.GOING_OUT -> "Going out"
        Category.OTHER -> "Other"
    }

internal val Category.icon: ImageVector
    get() = when (this) {
        Category.FOOD -> Icons.ForkKnife
        Category.BILLS -> Icons.Lightning
        Category.TRANSPORT -> Icons.Bus
        Category.SHOPPING -> Icons.ShoppingBag
        Category.GOING_OUT -> Icons.Popcorn
        Category.OTHER -> Icons.Tag
    }

internal val PaidWith.label: String
    get() = when (this) {
        PaidWith.CASH -> "Cash"
        PaidWith.JUICE -> "Juice"
        PaidWith.CARD -> "Card"
        PaidWith.BANK -> "Bank"
    }

internal val EntryKind.label: String
    get() = when (this) {
        EntryKind.INCOME -> "Money in"
        EntryKind.EXPENSE -> "Expense"
        EntryKind.TO_SAVINGS -> "Put into savings"
        EntryKind.FROM_SAVINGS -> "Taken from savings"
        EntryKind.TO_CASH -> "Cash from the ATM"
    }

internal val Entry.icon: ImageVector
    get() = when (kind) {
        EntryKind.EXPENSE -> category!!.icon
        EntryKind.INCOME -> Icons.Briefcase
        EntryKind.TO_CASH -> Icons.Wallet
        else -> Icons.PiggyBank
    }

internal val Draft.title: String
    get() = note.ifEmpty { category?.label ?: kind.label }

/** Where a draft comes from. */
internal val Source.label: String
    get() = when (this) {
        Source.RECEIPT -> "Receipt"
        Source.JUICE -> "Juice"
        Source.NOTIFICATION -> "Notification"
        Source.STATEMENT -> "Bank statement"
    }

/** The note if there is one, otherwise what the entry is. */
internal val Entry.title: String
    get() = note.ifEmpty { category?.label ?: kind.label }

/** "Today, cash" or "26 Dec, put into savings". */
internal fun Entry.details(today: LocalDate): String {
    val how = if (kind == EntryKind.EXPENSE) paidWith.label else kind.label
    // Juice is a name; the others are ordinary words here.
    val word = if (paidWith == PaidWith.JUICE) how else how.replaceFirstChar { it.lowercase() }
    return "${dayLabel(day, today)}, $word"
}

internal fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> day.format(if (day.year == today.year) ShortDay else ShortDayAndYear)
}

/** With a plus when the money can be spent, so that income does not look like an expense. */
internal fun Entry.signedAmount(): String = when (kind) {
    EntryKind.INCOME, EntryKind.FROM_SAVINGS -> "+" + amount.format()
    else -> amount.format()
}

/** Without "Rs", for places where that is already clear. */
internal fun Money.bare(): String = format().replace("Rs ", "")

/** Without "Rs" and commas, so that the number keys can go on where the amount stops. */
internal fun plainText(amount: Money): String = amount.bare().replace(",", "")

/** 1st, 2nd, 3rd, 4th, 11th, 21st. */
internal fun ordinal(number: Int): String = "$number" + when {
    number % 100 in 11..13 -> "th"
    number % 10 == 1 -> "st"
    number % 10 == 2 -> "nd"
    number % 10 == 3 -> "rd"
    else -> "th"
}

internal val YearMonth.fullName: String
    get() = "${month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.ENGLISH)} $year"

internal val YearMonth.monthName: String
    get() = month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.ENGLISH)

internal val YearMonth.shortName: String
    get() = month.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.ENGLISH)

private val ShortDay = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val ShortDayAndYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** "today" and "yesterday" are small inside a sentence; "3 Feb" stays. */
internal fun dayInSentence(day: LocalDate, today: LocalDate): String =
    dayLabel(day, today).replaceFirstChar { it.lowercase() }
