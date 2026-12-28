package io.github.geeree04.tokas.screens.add

import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.inbox.Draft
import io.github.geeree04.tokas.engine.text.AmountText
import io.github.geeree04.tokas.engine.text.QuickText
import io.github.geeree04.tokas.screens.parts.plainText
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * What has been filled in on the add screen. It holds no colours or buttons, so all its rules can
 * be tested without a screen.
 *
 * Words fill in the amount, category, way of paying and day by themselves, but never something
 * that the person has already chosen with a button ([byHand]).
 */
internal data class EntryForm(
    val kind: EntryKind,
    val amountText: String,
    val category: Category?,
    val paidWith: PaidWith,
    val day: LocalDate,
    val words: String,
    val editing: Entry? = null,
    private val byHand: Set<Field> = emptySet(),
) {
    enum class Field { KIND, AMOUNT, CATEGORY, PAID_WITH, DAY }

    val amount: Money? get() = AmountText.read(amountText).orElse(null)

    /** What still has to be filled in, or null when the entry can be saved. */
    val missing: String?
        get() = when {
            amount == null -> "Enter an amount"
            kind == EntryKind.EXPENSE && category == null -> "Choose what it was for"
            else -> null
        }

    fun choose(kind: EntryKind) = copy(kind = kind, byHand = byHand + Field.KIND)

    fun choose(category: Category) = copy(category = category, byHand = byHand + Field.CATEGORY)

    fun choose(paidWith: PaidWith) = copy(paidWith = paidWith, byHand = byHand + Field.PAID_WITH)

    fun choose(day: LocalDate) = copy(day = day, byHand = byHand + Field.DAY)

    fun press(key: Key): EntryForm {
        // The first key replaces an amount that came from the words.
        val before = if (Field.AMOUNT in byHand || editing != null) amountText else ""
        return copy(amountText = key.after(before), byHand = byHand + Field.AMOUNT)
    }

    /** Fills in something that was paid before. Only the day stays as it is. */
    fun repeat(usual: Entry) = copy(
        kind = usual.kind,
        amountText = plainText(usual.amount),
        category = usual.category,
        paidWith = usual.paidWith,
        words = usual.note,
        byHand = byHand + setOf(Field.KIND, Field.AMOUNT, Field.CATEGORY, Field.PAID_WITH),
    )

    /** @param guess what it was for, when the known words do not say it */
    fun write(text: String, today: LocalDate, guess: (String) -> Category? = { null }): EntryForm {
        val words = text.replace('\n', ' ').take(Entry.LONGEST_NOTE)
        // The words of an old entry are only a note; changing a letter must not change its amount.
        if (editing != null) return copy(words = words)

        val read = QuickText.read(words, today)
        val free = { field: Field -> field !in byHand }
        val category = if (free(Field.CATEGORY)) read.categoryOr(guess) else category
        return copy(
            words = words,
            kind = if (free(Field.KIND)) read.kind.orElse(EntryKind.EXPENSE) else kind,
            amountText = if (free(Field.AMOUNT)) read.amount.map(::plainText).orElse("") else amountText,
            category = category,
            paidWith = if (free(Field.PAID_WITH)) read.paidWith.orElse(PaidWith.CASH) else paidWith,
            day = if (free(Field.DAY)) read.day.orElse(today) else day,
        )
    }

    /** Fills in what was said. What was chosen by hand stays. */
    fun hear(guesses: List<String>, today: LocalDate, guess: (String) -> Category? = { null }) =
        write(QuickText.best(guesses, today), today, guess)

    private fun QuickText.categoryOr(guess: (String) -> Category?): Category? {
        val isExpense = kind.orElse(EntryKind.EXPENSE) == EntryKind.EXPENSE
        // What was chosen before for these words beats the known ones.
        return if (isExpense) guess(note) ?: category.orElse(null) else null
    }

    /** Only when nothing is [missing]. */
    fun toEntry(today: LocalDate, now: Instant): Entry {
        val note = when {
            editing != null -> words
            // The amount in the words is taken out only if it is the amount that is saved.
            else -> QuickText.read(words, today)
                .let { if (it.amount.orElse(null) == amount) it.note else words }
        }
        val isExpense = kind == EntryKind.EXPENSE
        return Entry(
            editing?.id ?: UUID.randomUUID(),
            kind,
            checkNotNull(amount),
            day,
            if (isExpense) checkNotNull(category) else null,
            if (isExpense) paidWith else PaidWith.BANK,
            note,
            now,
        )
    }

    /** The draft with what was filled in here. Only when nothing is [missing]. */
    fun toDraft(draft: Draft, today: LocalDate): Draft {
        val entry = toEntry(today, draft.foundAt)
        return Draft(
            draft.id, draft.source, entry.kind, entry.amount, entry.day, entry.category,
            entry.paidWith, entry.note, draft.foundAt,
        )
    }

    /** The form as plain texts, so that Android can keep it when it closes the app for a while. */
    fun toTexts(): List<String> = listOf(
        kind.name,
        amountText,
        category?.name.orEmpty(),
        paidWith.name,
        day.toString(),
        words,
        editing?.id?.toString().orEmpty(),
        byHand.joinToString(",") { it.name },
    )

    companion object {
        /** Null when the entry that was being changed is gone. */
        fun fromTexts(texts: List<String>, entries: List<Entry>): EntryForm? {
            val editing = texts[6].ifEmpty { null }
                ?.let { id -> entries.find { it.id.toString() == id } ?: return null }
            return EntryForm(
                kind = EntryKind.valueOf(texts[0]),
                amountText = texts[1],
                category = texts[2].ifEmpty { null }?.let(Category::valueOf),
                paidWith = PaidWith.valueOf(texts[3]),
                day = LocalDate.parse(texts[4]),
                words = texts[5],
                editing = editing,
                byHand = texts[7].split(',').filter { it.isNotEmpty() }.map(Field::valueOf).toSet(),
            )
        }

        fun new(today: LocalDate) = EntryForm(
            kind = EntryKind.EXPENSE,
            amountText = "",
            category = null,
            paidWith = PaidWith.CASH,
            day = today,
            words = "",
        )

        /** What was read counts as chosen, so that writing a note does not change it. */
        fun fillIn(draft: Draft) = EntryForm(
            kind = draft.kind,
            amountText = draft.amount?.let(::plainText).orEmpty(),
            category = draft.category,
            paidWith = if (draft.kind == EntryKind.EXPENSE) draft.paidWith else PaidWith.CASH,
            day = draft.day,
            words = draft.note,
            byHand = setOfNotNull(
                Field.KIND, Field.PAID_WITH, Field.DAY,
                Field.AMOUNT.takeIf { draft.amount != null },
                Field.CATEGORY.takeIf { draft.category != null },
            ),
        )

        fun edit(entry: Entry) = EntryForm(
            kind = entry.kind,
            amountText = plainText(entry.amount),
            category = entry.category,
            paidWith = if (entry.kind == EntryKind.EXPENSE) entry.paidWith else PaidWith.CASH,
            day = entry.day,
            words = entry.note,
            editing = entry,
        )
    }
}

/** The keys under the amount. */
internal enum class Key(val label: String) {
    ONE("1"), TWO("2"), THREE("3"),
    FOUR("4"), FIVE("5"), SIX("6"),
    SEVEN("7"), EIGHT("8"), NINE("9"),
    POINT("."), ZERO("0"), DELETE("Erase");

    /** The text after this key is pressed. A key that would make no sense does nothing. */
    fun after(text: String): String {
        val next = when (this) {
            DELETE -> return text.dropLast(1)
            POINT -> if (text.isEmpty()) "0." else "$text."
            else -> if (text == "0") label else text + label
        }
        return if (next.matches(Unfinished)) next else text
    }

    private companion object {
        /** At most Rs 99,999,999.99, and possibly not finished yet, such as "60.". */
        val Unfinished = Regex("""\d{1,8}(\.\d{0,2})?""")
    }
}
