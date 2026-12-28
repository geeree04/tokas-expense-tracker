package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.MonthSummary.CategoryTotal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MonthSummaryTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);

    @Test
    void theMonthFromThePicturesAddsUp() {
        MonthSummary summary = MonthSummary.of(DECEMBER, MadeUpMonth.december());

        assertEquals(Money.rupees(40_000), summary.moneyIn());
        assertEquals(Money.rupees(24_100), summary.spent());
        assertEquals(Money.rupees(6_000), summary.saved());
        assertEquals(Money.rupees(9_900), summary.left());
        assertEquals(
                List.of(
                        new CategoryTotal(Category.FOOD, Money.rupees(8_460)),
                        new CategoryTotal(Category.BILLS, Money.rupees(6_215)),
                        new CategoryTotal(Category.SHOPPING, Money.rupees(4_350)),
                        new CategoryTotal(Category.TRANSPORT, Money.rupees(3_180)),
                        new CategoryTotal(Category.GOING_OUT, Money.rupees(1_895))),
                summary.byCategory());
        assertEquals(Money.rupees(15_900), summary.kept());
        assertEquals(Money.rupees(8_460), summary.spentOn(Category.FOOD));
        assertEquals(Money.ZERO, summary.spentOn(Category.OTHER));
        assertEquals(OptionalInt.of(4), summary.daysToGo(MadeUpMonth.day(28)));
        assertEquals(Money.rupees(2_475), summary.leftPerDay(MadeUpMonth.day(28)));
    }

    @Test
    void theOrderOfTheEntriesDoesNotMatter() {
        List<Entry> shuffled = new ArrayList<>(MadeUpMonth.december());
        MonthSummary expected = MonthSummary.of(DECEMBER, shuffled);
        Random random = new Random(7);
        for (int i = 0; i < 50; i++) {
            Collections.shuffle(shuffled, random);
            assertEquals(expected, MonthSummary.of(DECEMBER, shuffled));
        }
    }

    @Test
    void anEmptyMonthIsAllZeros() {
        MonthSummary summary = MonthSummary.of(DECEMBER, List.of());

        assertEquals(Money.ZERO, summary.left());
        assertTrue(summary.byCategory().isEmpty());
        assertTrue(summary.entries().isEmpty());
        assertEquals(Money.ZERO, summary.leftPerDay(MadeUpMonth.day(28)));
    }

    @Test
    void onlyDaysInsideTheMonthCount() {
        List<Entry> entries =
                List.of(
                        income(LocalDate.of(2026, 11, 30)),
                        income(LocalDate.of(2026, 12, 1)),
                        income(LocalDate.of(2026, 12, 31)),
                        income(LocalDate.of(2027, 1, 1)),
                        income(LocalDate.of(2025, 12, 15)));

        MonthSummary summary = MonthSummary.of(DECEMBER, entries);

        assertEquals(Money.rupees(200), summary.moneyIn());
        assertEquals(LocalDate.of(2026, 12, 31), summary.entries().get(0).day());
    }

    @Test
    void spendingMoreThanCameInShowsBelowZero() {
        MonthSummary summary =
                MonthSummary.of(DECEMBER, List.of(MadeUpMonth.spent(250, 4, Category.FOOD)));

        assertEquals("-Rs 250", summary.left().format());
        assertEquals(Money.ZERO, summary.leftPerDay(MadeUpMonth.day(4)));
    }

    @Test
    void moneyTakenOutOfSavingsCanBeSpentAgain() {
        LocalDate day = MadeUpMonth.day(9);
        MonthSummary summary =
                MonthSummary.of(
                        DECEMBER,
                        List.of(
                                Entry.toSavings(Money.rupees(500), day, "", MadeUpMonth.NOW),
                                Entry.fromSavings(Money.rupees(800), day, "", MadeUpMonth.NOW)));

        assertEquals(Money.rupees(-300), summary.saved());
        assertEquals(Money.rupees(300), summary.left());
        assertEquals(Money.ZERO, summary.moneyIn());
    }

    @Test
    void whatIsLeftPerDayIsNeverRoundedUp() {
        MonthSummary summary =
                MonthSummary.of(DECEMBER, List.of(income(MadeUpMonth.day(1))));

        // Rs 100 over 3 days is 33.33 a day.
        assertEquals(Money.rupees(33), summary.leftPerDay(MadeUpMonth.day(29)));
        assertEquals(Money.rupees(100), summary.leftPerDay(MadeUpMonth.day(31)));
    }

    @Test
    void aMonthThatIsOverHasNoDaysToGo() {
        MonthSummary summary = MonthSummary.of(DECEMBER, MadeUpMonth.december());

        assertEquals(OptionalInt.empty(), summary.daysToGo(LocalDate.of(2027, 1, 1)));
        assertEquals(OptionalInt.empty(), summary.daysToGo(LocalDate.of(2025, 12, 28)));
        assertEquals(Money.ZERO, summary.leftPerDay(LocalDate.of(2027, 1, 1)));
    }

    @ParameterizedTest
    @CsvSource({
        "2026-02-01, 28",
        "2028-02-01, 29", // a leap year
        "2028-02-29, 1",
        "2026-04-30, 1",
        "2026-12-01, 31",
    })
    void daysToGoIncludesToday(LocalDate today, int expected) {
        MonthSummary summary = MonthSummary.of(YearMonth.from(today), List.of());

        assertEquals(OptionalInt.of(expected), summary.daysToGo(today));
    }

    private static Entry income(LocalDate day) {
        return Entry.income(Money.rupees(100), day, "", MadeUpMonth.NOW);
    }
}
