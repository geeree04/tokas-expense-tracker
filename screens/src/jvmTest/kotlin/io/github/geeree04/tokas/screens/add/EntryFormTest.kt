package io.github.geeree04.tokas.screens.add

import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.screens.MadeUp
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class EntryFormTest {

    private val today = MadeUp.day(12, 28)
    private val now = Instant.parse("2026-12-28T10:00:00Z")
    private val empty = EntryForm.new(today)

    @Test
    fun aLineOfWordsFillsInEverything() {
        val entry = empty.write("taxi 350 juice yesterday", today).toEntry(today, now)

        assertEquals(Money.rupees(350), entry.amount)
        assertEquals(Category.TRANSPORT, entry.category)
        assertEquals(PaidWith.JUICE, entry.paidWith)
        assertEquals(today.minusDays(1), entry.day)
        assertEquals("taxi", entry.note)
    }

    @Test
    fun wordsCanAlsoBeMoneyIn() {
        val entry = empty.write("salary 40,000", today).toEntry(today, now)
        assertEquals(EntryKind.INCOME, entry.kind)
        assertNull(entry.category)
    }

    @Test
    fun wordsNeverChangeWhatWasChosenByHand() {
        val form = empty
            .choose(Category.OTHER).choose(PaidWith.CARD).choose(today.minusDays(3))
            .type("45")
            .write("bus 40 cash yesterday", today)

        assertEquals("45", form.amountText)
        assertEquals(Category.OTHER, form.category)
        assertEquals(PaidWith.CARD, form.paidWith)
        assertEquals(today.minusDays(3), form.day)
    }

    @Test
    fun takingTheWordsAwayTakesTheirMeaningAway() {
        assertEquals(empty, empty.write("salary 40,000 yesterday", today).write("", today))
    }

    @Test
    fun theFirstKeyReplacesTheAmountOfTheWords() {
        assertEquals("5", empty.write("bus 40", today).press(Key.FIVE).amountText)
    }

    @Test
    fun changingAnEntryKeepsItsIdAndItsAmount() {
        val old = MadeUp.december.last()
        val form = EntryForm.edit(old)
        assertEquals(old.amount, form.toEntry(today, now).amount)

        // In an old entry a number in the note is only a note.
        val changed = form.write("2 dholl puri 70", today).toEntry(today, now)
        assertEquals(old.id, changed.id)
        assertEquals(Money.rupees(60), changed.amount)
        assertEquals("2 dholl puri 70", changed.note)
        assertEquals("601", form.press(Key.ONE).amountText)
    }

    @Test
    fun everyEntryStaysTheSameWhenNothingIsChanged() {
        val entries = MadeUp.december + Entry.fromSavings(Money(12_345_605), today, "", now)
        for (entry in entries) {
            val again = EntryForm.edit(entry).toEntry(today, entry.changedAt)
            assertEquals(entry.copyWithBank(), again.copyWithBank())
        }
    }

    @Test
    fun repeatingFillsInAllButTheDay() {
        val bus = MadeUp.spent(40, today.minusDays(5), Category.TRANSPORT, PaidWith.CASH, "Bus")
        val entry = empty.repeat(bus).toEntry(today, now)
        assertNotEquals(bus.id, entry.id)
        assertEquals(today, entry.day)
        assertEquals("Bus", entry.note)
        assertEquals(bus.amount, entry.amount)
    }

    @Test
    fun itSaysWhatIsMissing() {
        assertEquals("Enter an amount", empty.missing)
        assertEquals("Enter an amount", empty.type("0.00").missing)
        assertEquals("Choose what it was for", empty.type("40").missing)
        assertNull(empty.type("40").choose(Category.FOOD).missing)
        assertNull(empty.type("40").choose(EntryKind.TO_SAVINGS).missing)
    }

    @Test
    fun theKeysAllowOnlyAmounts() {
        assertEquals("60.55", empty.type("60.555").amountText)
        assertEquals("0.5", empty.type(".5").amountText)
        assertEquals("7", empty.type("007").amountText)
        assertEquals("1.2", empty.type("1..2").amountText)
        assertEquals("12345678", empty.type("123456789").amountText)
        assertEquals("6", empty.type("65").press(Key.DELETE).amountText)
        assertEquals("", empty.press(Key.DELETE).amountText)
    }

    @Test
    fun thousandsGetACommaWhileTyping() {
        assertEquals("0", withCommas(""))
        assertEquals("999", withCommas("999"))
        assertEquals("1,285.", withCommas("1285."))
        assertEquals("12,345,678.05", withCommas("12345678.05"))
    }

    @Test
    fun aHalfFilledFormCanBeKeptAsTexts() {
        val old = MadeUp.december.last()
        val forms = listOf(
            empty,
            empty.type("12.").choose(Category.GOING_OUT).write("cinema, 2 tickets", today),
            EntryForm.edit(old).choose(PaidWith.JUICE),
        )
        for (form in forms) {
            assertEquals(form, EntryForm.fromTexts(form.toTexts(), MadeUp.december))
        }
        assertNull(EntryForm.fromTexts(EntryForm.edit(old).toTexts(), emptyList()))
    }

    private fun EntryForm.type(keys: String): EntryForm =
        keys.fold(this) { form, label -> form.press(Key.entries.first { it.label == "$label" }) }

    /** How income and savings were paid is not asked, so it is not compared either. */
    private fun Entry.copyWithBank() = Entry(
        id, kind, amount, day, category,
        if (kind == EntryKind.EXPENSE) paidWith else PaidWith.BANK, note, changedAt,
    )

    @Test
    fun aGuessFillsInTheCategoryButNeverChangesAChoice() {
        val today = LocalDate.of(2026, 12, 28)
        val guess = { words: String -> Category.SHOPPING.takeIf { words == "corner shop" } }
        val written = EntryForm.new(today).write("corner shop 40", today, guess)
        assertEquals(Category.SHOPPING, written.category)
        assertEquals(null, written.write("corner", today, guess).category)
        val chosen = written.choose(Category.FOOD).write("corner shop 50", today, guess)
        assertEquals(Category.FOOD, chosen.category)
        assertEquals(null, EntryForm.new(today).write("salary 40,000", today) { Category.FOOD }.category)
    }
}
