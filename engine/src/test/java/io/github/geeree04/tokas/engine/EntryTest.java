package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EntryTest {

    private static final LocalDate DAY = MadeUpMonth.day(28);

    @Test
    void anAmountMustBeAboveZero() {
        assertThrows(IllegalArgumentException.class, () -> expense(Money.ZERO, ""));
        assertThrows(IllegalArgumentException.class, () -> expense(new Money(-1), ""));
    }

    @Test
    void onlyExpensesHaveACategory() {
        assertThrows(
                IllegalArgumentException.class, () -> entry(EntryKind.EXPENSE, null));
        assertThrows(
                IllegalArgumentException.class, () -> entry(EntryKind.INCOME, Category.FOOD));
    }

    @Test
    void notesAreTidiedAndHaveALimit() {
        assertEquals("Dholl puri", expense(Money.rupees(60), "  Dholl puri \n").note());
        String tooLong = "a".repeat(Entry.LONGEST_NOTE + 1);
        assertThrows(
                IllegalArgumentException.class, () -> expense(Money.rupees(60), tooLong));
    }

    private static Entry expense(Money amount, String note) {
        return Entry.expense(amount, DAY, Category.FOOD, PaidWith.CASH, note, MadeUpMonth.NOW);
    }

    private static Entry entry(EntryKind kind, Category category) {
        return new Entry(
                UUID.randomUUID(), kind, Money.rupees(1), DAY, category, PaidWith.CASH, "",
                MadeUpMonth.NOW);
    }
}
