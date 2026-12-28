package io.github.geeree04.tokas.screens.plan

import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.RegularBill
import io.github.geeree04.tokas.engine.text.AmountText
import io.github.geeree04.tokas.screens.parts.plainText
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** What has been filled in about a regular bill. */
internal data class BillForm(
    val name: String,
    val amountText: String,
    val category: Category,
    val paidWith: PaidWith,
    val dayOfMonth: Int,
    val editing: RegularBill? = null,
) {
    val amount: Money? get() = AmountText.read(amountText).orElse(null)

    val missing: String?
        get() = when {
            name.isBlank() -> "Give it a name"
            amount == null -> "Enter an amount"
            else -> null
        }

    /** Only when nothing is [missing]. */
    fun toBill(today: LocalDate, now: Instant) = RegularBill(
        editing?.id ?: UUID.randomUUID(),
        name,
        checkNotNull(amount),
        category,
        paidWith,
        dayOfMonth,
        // A bill that has not begun yet does not begin earlier because its name was changed.
        editing?.takeIf { it.dayOfMonth == dayOfMonth }?.first
            ?: RegularBill.firstMonth(dayOfMonth, today),
        now,
    )

    fun toTexts(): List<String> = listOf(
        name, amountText, category.name, paidWith.name, "$dayOfMonth",
        editing?.id?.toString().orEmpty(),
    )

    companion object {
        fun new(today: LocalDate) =
            BillForm("", "", Category.BILLS, PaidWith.BANK, today.dayOfMonth)

        fun edit(bill: RegularBill) = BillForm(
            bill.name, plainText(bill.amount), bill.category, bill.paidWith, bill.dayOfMonth, bill,
        )

        /** Null when the bill that was being changed is gone. */
        fun fromTexts(texts: List<String>, bills: List<RegularBill>): BillForm? {
            val editing = texts[5].ifEmpty { null }
                ?.let { id -> bills.find { it.id.toString() == id } ?: return null }
            return BillForm(
                texts[0], texts[1], Category.valueOf(texts[2]), PaidWith.valueOf(texts[3]),
                texts[4].toInt(), editing,
            )
        }
    }
}

/** An empty wallet is an answer too, so here zero is allowed. */
internal fun readCounted(text: String): Money? =
    if (text.isNotEmpty() && text.all { it in "0." }) Money.ZERO
    else AmountText.read(text).orElse(null)
