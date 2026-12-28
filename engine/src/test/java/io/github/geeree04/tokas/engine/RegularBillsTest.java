package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RegularBillsTest {

    private static final Instant NOW = Instant.parse("2026-12-28T10:00:00Z");

    @ParameterizedTest
    @CsvSource({
        "2027-01, 31, 2027-01-31", "2027-02, 31, 2027-02-28", "2028-02, 31, 2028-02-29",
        "2028-02, 30, 2028-02-29", "2027-04, 31, 2027-04-30", "2027-04, 5, 2027-04-05"
    })
    void aLateDayBecomesTheLastDayOfAShortMonth(YearMonth month, int day, LocalDate expected) {
        assertEquals(expected, bill(day, "2026-01").dayIn(month));
    }

    @Test
    void theThirtyFirstComesOnceInEveryMonth() {
        List<Entry> due =
                RegularBills.due(
                        List.of(bill(31, "2027-01")), Set.of(), LocalDate.of(2027, 5, 1), NOW);
        assertEquals(
                List.of("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30"),
                due.stream().map(entry -> entry.day().toString()).toList());
    }

    @Test
    void itIsDueOnItsDayAndNotBefore() {
        List<RegularBill> bills = List.of(bill(28, "2027-02"));
        assertTrue(RegularBills.due(bills, Set.of(), LocalDate.of(2027, 2, 27), NOW).isEmpty());
        Entry due = RegularBills.due(bills, Set.of(), LocalDate.of(2027, 2, 28), NOW).get(0);
        assertEquals(Money.rupees(1_140), due.amount());
        assertEquals("Internet", due.note());
        assertEquals(EntryKind.EXPENSE, due.kind());
    }

    @Test
    void nothingIsAddedTwiceOrComesBackAfterDeleting() {
        List<RegularBill> bills = List.of(bill(5, "2026-10"));
        LocalDate today = LocalDate.of(2026, 12, 28);
        Set<UUID> known = new HashSet<>();
        List<Entry> due = RegularBills.due(bills, known, today, NOW);
        assertEquals(3, due.size());
        due.forEach(entry -> known.add(entry.id()));
        assertTrue(RegularBills.due(bills, known, today, NOW.plusSeconds(60)).isEmpty());

        RegularBill dearer =
                new RegularBill(
                        bills.get(0).id(), "Internet", Money.rupees(1_300), Category.BILLS,
                        PaidWith.BANK, 20, YearMonth.of(2026, 12), NOW);
        assertTrue(RegularBills.due(List.of(dearer), known, today, NOW).isEmpty());
    }

    @Test
    void anOldBillFillsInAtMostAYear() {
        List<Entry> due =
                RegularBills.due(
                        List.of(bill(1, "2001-01")), Set.of(), LocalDate.of(2026, 12, 28), NOW);
        assertEquals(12, due.size());
        assertEquals(LocalDate.of(2026, 1, 1), due.get(0).day());
    }

    @Test
    void aNewBillStartsWithItsNextDay() {
        LocalDate today = LocalDate.of(2027, 2, 15);
        assertEquals(YearMonth.of(2027, 3), RegularBill.firstMonth(14, today));
        assertEquals(YearMonth.of(2027, 2), RegularBill.firstMonth(15, today));
        assertEquals(YearMonth.of(2027, 2), RegularBill.firstMonth(31, LocalDate.of(2027, 2, 28)));
        assertEquals(LocalDate.of(2027, 2, 28), bill(31, "2026-01").next(today));
        assertEquals(LocalDate.of(2027, 6, 30), bill(31, "2027-06").next(today));
    }

    @Test
    void whatIsStillToComeStopsAtTheEndOfTheMonth() {
        LocalDate today = LocalDate.of(2027, 2, 15);
        List<RegularBill> bills =
                List.of(bill(31, "2026-01"), bill(15, "2026-01"), bill(20, "2027-03"));
        List<Entry> coming = RegularBills.stillToCome(bills, Set.of(), today, NOW);
        assertEquals(1, coming.size());
        assertEquals(LocalDate.of(2027, 2, 28), coming.get(0).day());
        assertTrue(
                RegularBills.stillToCome(bills, Set.of(coming.get(0).id()), today, NOW).isEmpty());
    }

    @Test
    void billsThatMakeNoSenseAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> bill(0, "2027-01"));
        assertThrows(IllegalArgumentException.class, () -> bill(32, "2027-01"));
        assertThrows(IllegalArgumentException.class, () -> named(" "));
        assertThrows(IllegalArgumentException.class, () -> named("x".repeat(61)));
    }

    private static RegularBill named(String name) {
        return new RegularBill(
                UUID.randomUUID(), name, Money.rupees(5), Category.BILLS, PaidWith.BANK, 1,
                YearMonth.of(2027, 1), NOW);
    }

    private static RegularBill bill(int day, String first) {
        return new RegularBill(
                UUID.randomUUID(), "Internet", Money.rupees(1_140), Category.BILLS, PaidWith.BANK,
                day, YearMonth.parse(first), NOW);
    }
}
