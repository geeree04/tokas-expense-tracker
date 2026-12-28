package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CashCountTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    @Test
    void onlyCashAfterTheCountMovesIt() {
        List<Entry> entries =
                new ArrayList<>(List.of(paid(100, 0, PaidWith.CASH), paid(50, 1, PaidWith.CASH)));
        CashCount count = CashCount.of(Money.rupees(500), TODAY, entries);
        assertEquals(Money.rupees(500), count.expected(entries, TODAY));

        entries.add(paid(60, 0, PaidWith.CASH));
        entries.add(paid(999, 0, PaidWith.JUICE));
        entries.add(paid(70, 3, PaidWith.CASH));
        assertEquals(Money.rupees(440), count.expected(entries, TODAY));

        entries.add(Entry.toCash(Money.rupees(1_000), TODAY.plusDays(1), "", Instant.EPOCH));
        assertEquals(Money.rupees(440), count.expected(entries, TODAY));
        assertEquals(Money.rupees(1_440), count.expected(entries, TODAY.plusDays(1)));
    }

    @Test
    void aForgottenWithdrawalGoesBelowZero() {
        CashCount count = CashCount.of(Money.rupees(20), TODAY, List.of());
        assertEquals(
                Money.rupees(-40), count.expected(List.of(paid(60, 0, PaidWith.CASH)), TODAY));
        assertThrows(
                IllegalArgumentException.class,
                () -> CashCount.of(Money.rupees(-1), TODAY, List.of()));
    }

    private static Entry paid(long rupees, int daysAgo, PaidWith with) {
        return Entry.expense(
                Money.rupees(rupees), TODAY.minusDays(daysAgo), Category.FOOD, with, "", Instant.EPOCH);
    }
}
