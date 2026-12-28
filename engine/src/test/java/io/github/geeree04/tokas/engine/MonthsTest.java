package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class MonthsTest {

    @Test
    void theListIsNewestFirstAndHasNoHoles() {
        List<MonthSummary> months =
                Months.all(
                        List.of(income(2026, 11), income(2027, 2)), YearMonth.of(2027, 3));

        assertEquals(
                List.of("2027-03", "2027-02", "2027-01", "2026-12", "2026-11"), names(months));
        assertEquals(Money.ZERO, months.get(2).moneyIn());
        assertEquals(Money.rupees(100), months.get(4).moneyIn());
    }

    @Test
    void aNewUserSeesTheCurrentMonth() {
        assertEquals(List.of("2026-12"), names(Months.all(List.of(), YearMonth.of(2026, 12))));
    }

    @Test
    void aMonthAheadAppearsOnlyWithAnEntry() {
        List<MonthSummary> months =
                Months.all(List.of(income(2027, 2)), YearMonth.of(2026, 12));

        assertEquals(List.of("2027-02", "2026-12"), names(months));
    }

    private static List<String> names(List<MonthSummary> months) {
        return months.stream().map(month -> month.month().toString()).toList();
    }

    private static Entry income(int year, int month) {
        return Entry.income(
                Money.rupees(100), LocalDate.of(year, month, 15), "", MadeUpMonth.NOW);
    }
}
