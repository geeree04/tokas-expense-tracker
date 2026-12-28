package io.github.geeree04.tokas.engine.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.MonthSummary;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.RegularBill;
import io.github.geeree04.tokas.engine.RegularBills;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The rules that keep one payment from being counted twice. All payments are made up. */
class MatcherTest {

    private static final Instant NOW = Instant.parse("2027-02-10T10:00:00Z");
    private static final YearMonth FEBRUARY = YearMonth.of(2027, 2);

    private final List<Entry> entries = new ArrayList<>();
    private final List<RegularBill> bills = new ArrayList<>();
    private final Set<UUID> deleted = new HashSet<>();
    private final Map<UUID, Set<Source>> seenBy = new HashMap<>();

    @Test
    void onePaymentReportedThreeWaysIsCountedOnce() {
        keepOrJoin(draft(Source.JUICE, 350, 10, Category.TRANSPORT, "Taxi"));
        keepOrJoin(draft(Source.NOTIFICATION, 350, 10, null, "Payment"));
        keepOrJoin(draft(Source.STATEMENT, 350, 12, null, "Transfer"));

        assertEquals(1, entries.size());
        assertEquals("Taxi", entries.get(0).note());
        assertEquals(Money.rupees(350), MonthSummary.of(FEBRUARY, entries).spent());
    }

    @Test
    void twoBusTicketsOnOneStatementAreTwoPayments() {
        entries.add(typed(40, 10, "Bus"));
        keepOrJoin(draft(Source.STATEMENT, 40, 10, Category.TRANSPORT, "Bus A"));
        keepOrJoin(draft(Source.STATEMENT, 40, 10, Category.TRANSPORT, "Bus B"));
        assertEquals(2, entries.size());
    }

    @ParameterizedTest
    @CsvSource({"8, true", "9, true", "10, true", "12, true", "13, false", "7, false"})
    void theSamePaymentIsAtMostTwoDaysAway(int day, boolean found) {
        entries.add(typed(350, 10, "Taxi"));
        assertEquals(found, find(draft(Source.JUICE, 350, day, null, "")).isPresent());
    }

    @Test
    void anotherAmountOrDirectionIsAnotherPayment() {
        entries.add(typed(350, 10, "Taxi"));
        assertTrue(find(draft(Source.JUICE, 351, 10, null, "Taxi")).isEmpty());
        assertTrue(find(of(Source.STATEMENT, EntryKind.INCOME, 350, 10)).isEmpty());
    }

    @Test
    void theClosestDayIsTaken() {
        entries.add(typed(350, 8, "Taxi there"));
        entries.add(typed(350, 9, "Taxi back"));
        assertEquals("Taxi back", find(draft(Source.JUICE, 350, 10, null, "")).get().entry().note());
    }

    @Test
    void aTypedSalaryIsNotAddedAgain() {
        entries.add(Entry.income(Money.rupees(40_000), day(1), "Salary", NOW));
        Draft onStatement = of(Source.STATEMENT, EntryKind.INCOME, 40_000, 2);
        keepOrJoin(onStatement);
        assertEquals(Money.rupees(40_000), MonthSummary.of(FEBRUARY, entries).moneyIn());
    }

    @Test
    void cashFromTheAtmAndSavingsAreNotSpent() {
        keepOrJoin(of(Source.STATEMENT, EntryKind.TO_CASH, 1_000, 3));
        keepOrJoin(of(Source.STATEMENT, EntryKind.TO_SAVINGS, 5_000, 4));
        MonthSummary month = MonthSummary.of(FEBRUARY, entries);
        assertEquals(Money.ZERO, month.spent());
        assertEquals(Money.rupees(5_000), month.saved());
    }

    @Test
    void theRealPaymentReplacesABillThatAddedItself() {
        bills.add(bill("Electricity", 1_100, 8));
        entries.addAll(RegularBills.due(bills, Set.of(), day(10), NOW));

        keepOrJoin(draft(Source.JUICE, 1_265, 10, Category.BILLS, "CEB"));

        Entry only = entries.get(0);
        assertEquals(1, entries.size());
        assertEquals(Money.rupees(1_265), only.amount());
        assertEquals(day(10), only.day());
        assertEquals("Electricity", only.note());
        assertEquals(PaidWith.JUICE, only.paidWith());
    }

    @Test
    void aBillThatIsPaidEarlyDoesNotAddItselfLater() {
        bills.add(bill("Internet", 1_140, 15));
        keepOrJoin(draft(Source.JUICE, 1_140, 10, null, ""));

        assertEquals("Internet", entries.get(0).note());
        assertTrue(RegularBills.due(bills, known(), day(28), NOW).isEmpty());
    }

    @Test
    void aBillPaidAcrossTheEndOfTheMonthIsFound() {
        bills.add(bill("Rent", 9_000, 1));
        Draft early = draft(Source.STATEMENT, 9_000, 27, null, "");
        assertEquals(LocalDate.of(2027, 3, 1), find(early).get().entry().day());
    }

    @Test
    void aBillIsReplacedOnlyOnce() {
        bills.add(bill("Phone", 450, 9));
        entries.addAll(RegularBills.due(bills, Set.of(), day(10), NOW));
        keepOrJoin(draft(Source.JUICE, 480, 10, Category.BILLS, "Phone"));
        // The bank writes it down a day later. The real day stays.
        keepOrJoin(draft(Source.STATEMENT, 480, 11, Category.BILLS, "Phone"));
        assertEquals(1, entries.size());
        assertEquals(day(10), entries.get(0).day());

        keepOrJoin(draft(Source.JUICE, 480, 12, Category.BILLS, "Phone of a friend"));
        assertEquals(2, entries.size());
    }

    @ParameterizedTest
    @CsvSource({
        "1375, BILLS, '', true", "1376, BILLS, '', false", "825, BILLS, '', true",
        "1200, FOOD, '', false", "1100, FOOD, '', true", "2500, , 'ELECTRICITY bill', true",
        "2500, , 'el', false"
    })
    void aBillIsKnownByItsAmountOrItsName(
            long rupees, Category category, String note, boolean found) {
        bills.add(bill("Electricity", 1_100, 8));
        assertEquals(
                found, find(draft(Source.JUICE, rupees, 10, category, note)).isPresent());
    }

    @Test
    void aTypedPaymentGoesBeforeABillWithTheSameAmount() {
        bills.add(bill("Phone", 350, 10));
        entries.add(typed(350, 9, "Taxi"));
        assertEquals("Taxi", find(draft(Source.JUICE, 350, 10, null, "")).get().entry().note());
    }

    @Test
    void aBillThatWasDeletedOrHasNotBegunIsNotExpected() {
        RegularBill phone = bill("Phone", 450, 9);
        bills.add(phone);
        deleted.add(phone.entryFor(FEBRUARY, NOW).id());
        Draft paid = draft(Source.JUICE, 450, 9, Category.BILLS, "Phone");
        assertTrue(find(paid).isEmpty());

        deleted.clear();
        bills.set(0, new RegularBill(
                phone.id(), "Phone", phone.amount(), Category.BILLS, PaidWith.BANK, 9,
                FEBRUARY.plusMonths(1), NOW));
        assertTrue(find(paid).isEmpty());
    }

    @Test
    void anUnclearAmountIsAskedAndNeverGuessed() {
        entries.add(typed(350, 10, "Taxi"));
        Draft unclear =
                new Draft(
                        UUID.randomUUID(), Source.RECEIPT, EntryKind.EXPENSE, null, day(10),
                        Category.TRANSPORT, PaidWith.CASH, "Taxi", NOW);
        assertTrue(find(unclear).isEmpty());
        assertFalse(unclear.isComplete());
        assertThrows(NullPointerException.class, () -> unclear.toEntry(NOW));
    }

    @Test
    void theSameReferenceGivesTheSameDraft() {
        assertEquals(Draft.idFor(Source.JUICE, "A1"), Draft.idFor(Source.JUICE, "A1"));
        assertFalse(Draft.idFor(Source.JUICE, "A1").equals(Draft.idFor(Source.STATEMENT, "A1")));
    }

    /** What the app does when someone says yes to every question. */
    private void keepOrJoin(Draft draft) {
        Entry kept = find(draft).map(match -> match.joinedWith(draft, NOW))
                .orElseGet(
                        () ->
                                new Entry(
                                        draft.id(), draft.kind(), draft.amount(), draft.day(),
                                        draft.kind() != EntryKind.EXPENSE ? null
                                                : draft.category() == null ? Category.OTHER
                                                : draft.category(),
                                        draft.paidWith(), draft.note(), NOW));
        entries.removeIf(entry -> entry.id().equals(kept.id()));
        entries.add(kept);
        seenBy.computeIfAbsent(kept.id(), id -> new HashSet<>()).add(draft.source());
    }

    private Optional<Match> find(Draft draft) {
        return new Matcher(entries, bills, known(), seenBy).find(draft);
    }

    private Set<UUID> known() {
        Set<UUID> known = new HashSet<>(deleted);
        entries.forEach(entry -> known.add(entry.id()));
        return known;
    }

    private static Draft draft(Source source, long rupees, int day, Category category, String note) {
        return new Draft(
                UUID.randomUUID(), source, EntryKind.EXPENSE, Money.rupees(rupees), day(day),
                category, PaidWith.JUICE, note, NOW);
    }

    private static Draft of(Source source, EntryKind kind, long rupees, int day) {
        return new Draft(
                UUID.randomUUID(), source, kind, Money.rupees(rupees), day(day), null,
                PaidWith.BANK, "", NOW);
    }

    private static Entry typed(long rupees, int day, String note) {
        return Entry.expense(
                Money.rupees(rupees), day(day), Category.TRANSPORT, PaidWith.CASH, note, NOW);
    }

    private static RegularBill bill(String name, long rupees, int day) {
        return new RegularBill(
                UUID.randomUUID(), name, Money.rupees(rupees), Category.BILLS, PaidWith.BANK, day,
                FEBRUARY, NOW);
    }

    private static LocalDate day(int day) {
        return FEBRUARY.atDay(day);
    }

    @Test
    void writingDownWhatWasReadBeforeIsNoticed() {
        Entry read = draft(Source.JUICE, 350, 10, Category.TRANSPORT, "Taxi").toEntry(Instant.EPOCH);
        Set<UUID> ids = Set.of(read.id());
        List<Entry> all = List.of(read);
        LocalDate day = read.day().plusDays(1);
        assertEquals(
                Optional.of(read),
                Matcher.alreadyRead(all, ids, EntryKind.EXPENSE, read.amount(), day));
        assertTrue(Matcher.alreadyRead(all, Set.of(), EntryKind.EXPENSE, read.amount(), day).isEmpty());
        assertTrue(Matcher.alreadyRead(all, ids, EntryKind.INCOME, read.amount(), day).isEmpty());
        assertTrue(
                Matcher.alreadyRead(all, ids, EntryKind.EXPENSE, read.amount(), day.plusDays(2))
                        .isEmpty());
    }
}
