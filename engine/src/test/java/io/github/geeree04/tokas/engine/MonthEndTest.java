package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MonthEndTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 3, 1);
    private final List<Entry> entries = new ArrayList<>();

    @Test
    void whatIsLeftIsOfferedAndThenNothingIsLeft() {
        entries.add(Entry.income(Money.rupees(40_000), LocalDate.of(2027, 2, 1), "Salary", Instant.EPOCH));
        entries.add(spent(31_500, LocalDate.of(2027, 2, 20)));
        // This month does not matter.
        entries.add(spent(100, TODAY));
        MonthEnd end = MonthEnd.of(entries, Set.of(), TODAY).orElseThrow();
        assertEquals(new MonthEnd(YearMonth.of(2027, 2), Money.rupees(8_500)), end);

        Entry saved = end.toSavings(Instant.EPOCH);
        assertEquals(LocalDate.of(2027, 2, 28), saved.day());
        // Asked once: neither after "yes" nor after deleting it.
        assertTrue(MonthEnd.of(entries, Set.of(saved.id()), TODAY).isEmpty());
        entries.add(saved);
        assertEquals(Money.ZERO, MonthSummary.of(YearMonth.of(2027, 2), entries).left());
        assertTrue(MonthEnd.of(entries, Set.of(), TODAY).isEmpty());
    }

    @Test
    void nothingIsOfferedWithoutMoneyLeft() {
        assertTrue(MonthEnd.of(entries, Set.of(), TODAY).isEmpty());
        entries.add(spent(100, LocalDate.of(2027, 2, 20)));
        assertTrue(MonthEnd.of(entries, Set.of(), TODAY).isEmpty());
    }

    private static Entry spent(long rupees, LocalDate day) {
        return Entry.expense(
                Money.rupees(rupees), day, Category.FOOD, PaidWith.CASH, "", Instant.EPOCH);
    }
}
