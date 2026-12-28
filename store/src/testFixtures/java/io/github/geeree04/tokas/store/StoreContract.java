package io.github.geeree04.tokas.store;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import io.github.geeree04.tokas.engine.CashCount;
import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.RegularBill;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * What every store must do. The stand-in, the Windows database and the Android database all run
 * these same tests, so a part that works with one works with the others.
 */
public abstract class StoreContract {

    protected static final Instant NOW = Instant.parse("2026-12-28T10:00:00.123Z");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 28);

    protected TokasStore store;

    protected abstract TokasStore open() throws Exception;

    @Before
    public final void openStore() throws Exception {
        store = open();
    }

    @After
    public final void closeStore() {
        store.close();
    }

    @Test
    public void aNewStoreIsEmpty() {
        assertTrue(store.all().isEmpty());
        assertTrue(store.deleted().isEmpty());
    }

    @Test
    public void everyKindOfEntryComesBackTheSame() {
        List<Entry> entries = new ArrayList<>();
        for (PaidWith paidWith : PaidWith.values()) {
            for (Category category : Category.values()) {
                entries.add(entry(EntryKind.EXPENSE, category, paidWith, "é, ', \", 🍜; DROP"));
            }
        }
        for (EntryKind kind : EntryKind.values()) {
            if (kind != EntryKind.EXPENSE) {
                entries.add(entry(kind, null, PaidWith.BANK, ""));
            }
        }

        store.saveAll(entries);

        assertEquals(new HashSet<>(entries), new HashSet<>(store.all()));
        assertEquals(entries.size(), store.all().size());
    }

    @Test
    public void largeAmountsAndOldDaysComeBackTheSame() {
        Entry entry =
                new Entry(
                        UUID.randomUUID(), EntryKind.INCOME, new Money(Long.MAX_VALUE),
                        LocalDate.of(1970, 1, 1), null, PaidWith.CASH, "", Instant.EPOCH);
        store.save(entry);
        assertEquals(Optional.of(entry), store.find(entry.id()));
    }

    @Test
    public void anEditReplacesTheEntry() {
        Entry before = lunch(60);
        Entry after =
                new Entry(
                        before.id(), EntryKind.EXPENSE, Money.rupees(75), DAY.minusDays(1),
                        Category.GOING_OUT, PaidWith.JUICE, "With a drink", NOW.plusSeconds(5));
        store.save(before);
        store.save(after);

        assertEquals(List.of(after), store.all());
    }

    @Test
    public void aDeletedEntryLeavesOnlyItsId() {
        Entry entry = lunch(60);
        Entry other = lunch(80);
        store.saveAll(List.of(entry, other));

        store.delete(entry.id(), NOW.plusSeconds(9));

        assertEquals(List.of(other), store.all());
        assertEquals(Optional.empty(), store.find(entry.id()));
        assertEquals(
                List.of(new EntryStore.Deleted(entry.id(), NOW.plusSeconds(9))), store.deleted());
    }

    @Test
    public void deletingTwiceKeepsTheFirstTime() {
        Entry entry = lunch(60);
        store.save(entry);
        store.delete(entry.id(), NOW);
        store.delete(entry.id(), NOW.plusSeconds(60));

        assertEquals(List.of(new EntryStore.Deleted(entry.id(), NOW)), store.deleted());
    }

    @Test
    public void deletingSomethingUnknownDoesNothing() {
        store.delete(UUID.randomUUID(), NOW);
        assertTrue(store.deleted().isEmpty());
    }

    @Test
    public void undoBringsAnEntryBack() {
        Entry entry = lunch(60);
        store.save(entry);
        store.delete(entry.id(), NOW);
        store.save(entry);

        assertEquals(List.of(entry), store.all());
        assertTrue(store.deleted().isEmpty());
    }

    @Test
    public void whenOneFailsNoneAreSaved() {
        assertThrows(
                NullPointerException.class,
                () -> store.saveAll(Arrays.asList(lunch(60), null, lunch(80))));

        assertTrue(store.all().isEmpty());
        store.save(lunch(20));
        assertEquals(1, store.all().size());
    }

    @Test
    public void severalThreadsCanSaveAtOnce() throws Exception {
        List<Thread> threads = new ArrayList<>();
        Set<UUID> expected = new HashSet<>();
        for (int t = 0; t < 4; t++) {
            List<Entry> mine = new ArrayList<>();
            for (int i = 1; i <= 25; i++) {
                Entry entry = lunch(i);
                mine.add(entry);
                expected.add(entry.id());
            }
            Thread thread = new Thread(() -> mine.forEach(store::save));
            threads.add(thread);
            thread.start();
        }
        for (Thread thread : threads) {
            thread.join();
        }

        Set<UUID> found = new HashSet<>();
        store.all().forEach(entry -> found.add(entry.id()));
        assertEquals(expected, found);
    }

    protected static Entry lunch(long rupees) {
        return Entry.expense(
                Money.rupees(rupees), DAY, Category.FOOD, PaidWith.CASH, "Dholl puri", NOW);
    }

    private static Entry entry(
            EntryKind kind, Category category, PaidWith paidWith, String note) {
        return new Entry(
                UUID.randomUUID(), kind, new Money(6_050), DAY, category, paidWith, note, NOW);
    }

    @Test
    public void billsComeBackTheSame() {
        RegularBill bill = internet(31);
        store.saveBill(bill);
        assertEquals(List.of(bill), store.bills());

        RegularBill dearer =
                new RegularBill(
                        bill.id(), "Internet and phone", new Money(130_050), Category.OTHER,
                        PaidWith.CARD, 1, YearMonth.of(2027, 2), NOW.plusSeconds(5));
        store.saveBill(dearer);
        assertEquals(List.of(dearer), store.bills());
    }

    @Test
    public void aDeletedBillLeavesOnlyItsIdAndCanComeBack() {
        RegularBill bill = internet(5);
        store.saveBill(bill);
        store.deleteBill(bill.id(), NOW);
        store.deleteBill(UUID.randomUUID(), NOW);
        assertTrue(store.bills().isEmpty());
        assertEquals(List.of(new EntryStore.Deleted(bill.id(), NOW)), store.deletedBills());

        store.saveBill(bill);
        assertEquals(List.of(bill), store.bills());
        assertTrue(store.deletedBills().isEmpty());
    }

    @Test
    public void theGoalCanBeSetAndTakenAway() {
        assertEquals(Optional.empty(), store.goal());
        store.saveGoal(Money.rupees(8_000), NOW);
        assertEquals(Optional.of(Money.rupees(8_000)), store.goal());
        store.saveGoal(null, NOW);
        assertEquals(Optional.empty(), store.goal());
    }

    @Test
    public void theLastCashCountIsKept() {
        assertEquals(Optional.empty(), store.cashCount());
        store.saveCashCount(new CashCount(Money.rupees(500), DAY, Money.ZERO), NOW);
        CashCount newer = new CashCount(Money.ZERO, DAY.plusDays(1), Money.rupees(-140));
        store.saveCashCount(newer, NOW);
        assertEquals(Optional.of(newer), store.cashCount());
    }

    @Test
    public void theLockIsOnUntilItIsTurnedOff() {
        assertTrue(store.lockWanted());
        store.saveLockWanted(false, NOW);
        assertEquals(false, store.lockWanted());
        store.saveLockWanted(true, NOW);
        assertTrue(store.lockWanted());
    }

    @Test
    public void onlyPickedAppsAreWatched() {
        assertEquals(Set.of(), store.watchedApps());
        store.saveWatchedApps(Set.of("made.up.bank", "made.up.wallet"), NOW);
        assertEquals(Set.of("made.up.bank", "made.up.wallet"), store.watchedApps());
        store.saveWatchedApps(Set.of(), NOW);
        assertEquals(Set.of(), store.watchedApps());
    }

    @Test
    public void draftsComeBackTheSameAndCountNowhere() {
        Draft whole = draft(Money.rupees(350), Category.TRANSPORT);
        Draft unclear = draft(null, null);
        store.addDrafts(List.of(whole, unclear));
        assertEquals(Set.of(whole, unclear), new HashSet<>(store.drafts()));
        assertTrue(store.all().isEmpty());

        Draft filledIn =
                new Draft(
                        unclear.id(), Source.JUICE, EntryKind.INCOME, new Money(5), DAY, null,
                        PaidWith.BANK, "Gift", NOW);
        store.changeDraft(filledIn);
        assertEquals(Set.of(whole, filledIn), new HashSet<>(store.drafts()));
    }

    @Test
    public void aKeptDraftBecomesOneEntryAndIsNotReadAgain() {
        Draft draft = draft(Money.rupees(350), Category.TRANSPORT);
        store.addDrafts(List.of(draft));
        store.keepDraft(draft.id(), draft.toEntry(NOW), NOW);
        store.keepDraft(draft.id(), lunch(60), NOW);

        store.addDrafts(List.of(draft));
        store.changeDraft(draft);

        assertTrue(store.drafts().isEmpty());
        assertEquals(List.of(draft.toEntry(NOW)), store.all());
        assertEquals(Map.of(draft.id(), Set.of(Source.JUICE)), store.seenBy());
    }

    @Test
    public void anEntryRemembersEverySourceThatReportedIt() {
        Entry typed = lunch(60);
        store.save(typed);
        Draft juice = draft(Money.rupees(60), Category.FOOD);
        Draft receipt =
                new Draft(
                        UUID.randomUUID(), Source.RECEIPT, EntryKind.EXPENSE, Money.rupees(60), DAY,
                        Category.FOOD, PaidWith.CASH, "", NOW);
        store.addDrafts(List.of(juice, receipt));
        store.keepDraft(juice.id(), typed, NOW);
        store.keepDraft(receipt.id(), typed, NOW);

        assertEquals(List.of(typed), store.all());
        assertEquals(Map.of(typed.id(), Set.of(Source.JUICE, Source.RECEIPT)), store.seenBy());
    }

    @Test
    public void aThrownAwayDraftStaysAwayUntilItIsPutBack() {
        Draft draft = draft(Money.rupees(350), null);
        store.addDrafts(List.of(draft));
        store.throwAway(draft.id(), NOW);
        store.throwAway(draft.id(), NOW);
        store.throwAway(UUID.randomUUID(), NOW);
        store.addDrafts(List.of(draft));
        assertTrue(store.drafts().isEmpty());
        assertTrue(store.all().isEmpty());

        store.putBack(draft);
        assertEquals(List.of(draft), store.drafts());
        store.throwAway(draft.id(), NOW);
        assertTrue(store.drafts().isEmpty());
    }

    private static Draft draft(Money amount, Category category) {
        return new Draft(
                UUID.randomUUID(), Source.JUICE, EntryKind.EXPENSE, amount, DAY, category,
                PaidWith.JUICE, "Taxi, é 🚕", NOW);
    }

    protected static RegularBill internet(int day) {
        return new RegularBill(
                UUID.randomUUID(), "Internet", Money.rupees(1_140), Category.BILLS, PaidWith.BANK,
                day, YearMonth.of(2027, 1), NOW);
    }
}
