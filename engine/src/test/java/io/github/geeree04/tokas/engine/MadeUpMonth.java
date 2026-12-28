package io.github.geeree04.tokas.engine;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** The made-up December from the design pictures, whose totals were worked out by hand. */
final class MadeUpMonth {

    static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");

    private MadeUpMonth() {}

    static List<Entry> december() {
        return List.of(
                Entry.income(Money.rupees(40_000), day(1), "Salary", NOW),
                Entry.toSavings(Money.rupees(6_000), day(2), "", NOW),
                spent(8_400, 5, Category.FOOD),
                spent(60, 28, Category.FOOD),
                spent(6_215, 3, Category.BILLS),
                spent(3_180, 10, Category.TRANSPORT),
                spent(4_350, 12, Category.SHOPPING),
                spent(1_895, 19, Category.GOING_OUT));
    }

    static Entry spent(long rupees, int dayOfDecember, Category category) {
        return Entry.expense(
                Money.rupees(rupees), day(dayOfDecember), category, PaidWith.CASH, "", NOW);
    }

    static LocalDate day(int dayOfDecember) {
        return LocalDate.of(2026, 12, dayOfDecember);
    }
}
