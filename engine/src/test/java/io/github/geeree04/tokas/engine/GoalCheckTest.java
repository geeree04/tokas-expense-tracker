package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** With Rs 40,000 in and a goal of Rs 8,000, Rs 32,000 can be spent. */
class GoalCheckTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 5);
    private static final Money GOAL = Money.rupees(8_000);

    @ParameterizedTest
    @CsvSource({
        "0, 0, ON_TRACK, 32000",
        "28000, 0, ON_TRACK, 4000",
        "28001, 0, CLOSE, 3999",
        "26000, 2001, CLOSE, 3999",
        "32000, 0, CLOSE, 0",
        "32001, 0, MISSED, -1",
        "31000, 1001, MISSED, -1"
    })
    void theWarningComesAtTheRightAmount(
            long spent, long toCome, GoalCheck.State state, long room) {
        List<Entry> entries = new ArrayList<>(List.of(salary()));
        if (spent > 0) {
            entries.add(expense(spent));
        }
        List<Entry> bills = toCome > 0 ? List.of(expense(toCome)) : List.of();

        GoalCheck check = GoalCheck.of(december(entries), GOAL, bills);

        assertEquals(state, check.state());
        assertEquals(Money.rupees(room), check.room());
        assertEquals(Money.rupees(toCome), check.billsToCome());
    }

    @Test
    void savingAndTakingCashAreNotSpending() {
        List<Entry> entries =
                List.of(
                        salary(),
                        Entry.toSavings(Money.rupees(8_000), DAY, "", Instant.EPOCH),
                        Entry.toCash(Money.rupees(30_000), DAY, "", Instant.EPOCH));
        GoalCheck check = GoalCheck.of(december(entries), GOAL, List.of());
        assertEquals(GoalCheck.State.ON_TRACK, check.state());
        assertEquals(Money.rupees(32_000), check.room());
    }

    @Test
    void thereIsNoWarningBeforeTheSalary() {
        GoalCheck check = GoalCheck.of(december(List.of(expense(40))), GOAL, List.of());
        assertEquals(GoalCheck.State.WAITING, check.state());
    }

    private static MonthSummary december(List<Entry> entries) {
        return MonthSummary.of(YearMonth.of(2026, 12), entries);
    }

    private static Entry salary() {
        return Entry.income(Money.rupees(40_000), DAY, "Salary", Instant.EPOCH);
    }

    private static Entry expense(long rupees) {
        return Entry.expense(
                Money.rupees(rupees), DAY, Category.OTHER, PaidWith.CARD, "", Instant.EPOCH);
    }
}
