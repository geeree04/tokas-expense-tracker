package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class UsualTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    @Test
    void whatComesBackMostIsFirst() {
        List<Entry> entries =
                List.of(
                        paid(60, 1, "Dholl puri"), paid(60, 2, "Dholl puri"),
                        paid(40, 1, "Bus"), paid(40, 3, "bus "), paid(40, 5, "Bus"),
                        paid(900, 4, "Shoes"));

        assertEquals(List.of("Bus", "Dholl puri"), notes(Usual.of(entries, TODAY, 4)));
        assertEquals(List.of("Bus"), notes(Usual.of(entries, TODAY, 1)));
    }

    @Test
    void theNewestOneIsGiven() {
        List<Entry> usual = Usual.of(List.of(paid(40, 9, "Bus"), paid(40, 2, "Bus")), TODAY, 4);
        assertEquals(TODAY.minusDays(2), usual.get(0).day());
    }

    @Test
    void anotherPriceIsAnotherHabit() {
        assertEquals(List.of(), Usual.of(List.of(paid(40, 1, "Bus"), paid(44, 2, "Bus")), TODAY, 4));
    }

    @Test
    void oldAndFutureExpensesAndIncomeDoNotCount() {
        Entry salary = Entry.income(Money.rupees(40_000), TODAY, "Salary", Instant.EPOCH);
        List<Entry> entries =
                List.of(
                        paid(40, 60, "Bus"), paid(40, 61, "Bus"),
                        paid(50, -1, "Bus"), paid(50, -2, "Bus"),
                        salary, salary);
        assertEquals(List.of(), Usual.of(entries, TODAY, 4));
    }

    private static Entry paid(long rupees, int daysAgo, String note) {
        return Entry.expense(
                Money.rupees(rupees),
                TODAY.minusDays(daysAgo),
                Category.OTHER,
                PaidWith.CASH,
                note,
                Instant.EPOCH);
    }

    private static List<String> notes(List<Entry> entries) {
        return entries.stream().map(Entry::note).toList();
    }
}
