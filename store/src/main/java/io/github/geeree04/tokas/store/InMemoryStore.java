package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.CashCount;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.RegularBill;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Forgets everything when it is closed. For tests, and for building screens. */
public final class InMemoryStore implements TokasStore {

    private static final String GOAL = "goal";
    private static final String CASH_COUNT = "cash_count";

    private final Map<UUID, Entry> entries = new HashMap<>();
    private final Map<UUID, Instant> deleted = new HashMap<>();
    private final Map<UUID, RegularBill> bills = new HashMap<>();
    private final Map<UUID, Instant> deletedBills = new HashMap<>();
    private final Map<UUID, Draft> drafts = new HashMap<>();
    private final Map<UUID, Snapshot.Answer> answers = new HashMap<>();
    private final Map<UUID, Set<Source>> seenBy = new HashMap<>();
    private final Map<String, Snapshot.Setting> settings = new HashMap<>();
    private boolean lockWanted = true;
    private Set<String> watchedApps = Set.of();

    @Override
    public synchronized void saveAll(Collection<Entry> changed) {
        // Copied first, so that a null in the list stops the save before anything is changed.
        for (Entry entry : List.copyOf(changed)) {
            Entry before = entries.get(entry.id());
            if (entry.equals(before)) {
                continue;
            }
            Instant last = before == null ? deleted.remove(entry.id()) : before.changedAt();
            entries.put(
                    entry.id(), entry.withChangedAt(SyncedStore.laterThan(last, entry.changedAt())));
        }
    }

    @Override
    public synchronized void delete(UUID id, Instant now) {
        Entry entry = entries.remove(id);
        if (entry != null) {
            deleted.put(id, SyncedStore.laterThan(entry.changedAt(), millis(now)));
        }
    }

    @Override
    public synchronized Optional<Entry> find(UUID id) {
        return Optional.ofNullable(entries.get(id));
    }

    @Override
    public synchronized List<Entry> all() {
        return List.copyOf(entries.values());
    }

    @Override
    public synchronized List<Deleted> deleted() {
        return toList(deleted);
    }

    @Override
    public synchronized List<RegularBill> bills() {
        return List.copyOf(bills.values());
    }

    @Override
    public synchronized void saveBill(RegularBill bill) {
        RegularBill before = bills.get(bill.id());
        if (bill.equals(before)) {
            return;
        }
        Instant last = before == null ? deletedBills.remove(bill.id()) : before.changedAt();
        bills.put(bill.id(), bill.withChangedAt(SyncedStore.laterThan(last, bill.changedAt())));
    }

    @Override
    public synchronized void deleteBill(UUID id, Instant now) {
        RegularBill bill = bills.remove(id);
        if (bill != null) {
            deletedBills.put(id, SyncedStore.laterThan(bill.changedAt(), millis(now)));
        }
    }

    @Override
    public synchronized List<Deleted> deletedBills() {
        return toList(deletedBills);
    }

    @Override
    public synchronized Optional<Money> goal() {
        return setting(GOAL).map(SettingText::money);
    }

    @Override
    public synchronized void saveGoal(Money goal, Instant now) {
        saveSetting(GOAL, SettingText.of(goal), now);
    }

    @Override
    public synchronized Optional<CashCount> cashCount() {
        return setting(CASH_COUNT).map(SettingText::cashCount);
    }

    @Override
    public synchronized void saveCashCount(CashCount count, Instant now) {
        saveSetting(CASH_COUNT, SettingText.of(count), now);
    }

    @Override
    public synchronized boolean lockWanted() {
        return lockWanted;
    }

    @Override
    public synchronized void saveLockWanted(boolean wanted, Instant now) {
        lockWanted = wanted;
    }

    @Override
    public synchronized Set<String> watchedApps() {
        return watchedApps;
    }

    @Override
    public synchronized void saveWatchedApps(Set<String> apps, Instant now) {
        watchedApps = Set.copyOf(apps);
    }

    @Override
    public synchronized List<Draft> drafts() {
        return List.copyOf(drafts.values());
    }

    @Override
    public synchronized void addDrafts(Collection<Draft> added) {
        for (Draft draft : List.copyOf(added)) {
            Snapshot.Answer answer = answers.get(draft.id());
            if (answer == null || answer.open()) {
                drafts.putIfAbsent(draft.id(), draft);
            }
        }
    }

    @Override
    public synchronized void changeDraft(Draft draft) {
        drafts.replace(draft.id(), draft);
    }

    @Override
    public synchronized void keepDraft(UUID draft, Entry entry, Instant now) {
        if (drafts.containsKey(draft)) {
            save(entry);
            seenBy.computeIfAbsent(entry.id(), id -> EnumSet.noneOf(Source.class))
                    .add(drafts.get(draft).source());
            throwAway(draft, now);
        }
    }

    @Override
    public synchronized void throwAway(UUID draft, Instant now) {
        if (drafts.remove(draft) != null) {
            answer(draft, false, now);
        }
    }

    @Override
    public synchronized void putBack(Draft draft, Instant now) {
        answer(draft.id(), true, now);
        drafts.put(draft.id(), draft);
    }

    @Override
    public synchronized Map<UUID, Set<Source>> seenBy() {
        Map<UUID, Set<Source>> copy = new HashMap<>();
        seenBy.forEach((id, sources) -> copy.put(id, EnumSet.copyOf(sources)));
        return copy;
    }

    @Override
    public synchronized Snapshot snapshot() {
        return new Snapshot(entries, deleted, bills, deletedBills, settings, answers, seenBy());
    }

    @Override
    public synchronized Snapshot takeIn(Snapshot others) {
        Snapshot merged = snapshot().mergedWith(others);
        replace(entries, merged.entries());
        replace(deleted, merged.deletedEntries());
        replace(bills, merged.bills());
        replace(deletedBills, merged.deletedBills());
        replace(settings, merged.settings());
        replace(answers, merged.answers());
        replace(seenBy, merged.seenBy());
        // What was answered on another device does not wait here any more.
        List.copyOf(drafts.keySet()).stream()
                .filter(id -> answers.containsKey(id) && !answers.get(id).open())
                .forEach(drafts::remove);
        return merged;
    }

    @Override
    public synchronized void close() {
        List.of(entries, deleted, bills, deletedBills, drafts, answers, seenBy, settings)
                .forEach(Map::clear);
        lockWanted = true;
        watchedApps = Set.of();
    }

    private void answer(UUID draft, boolean open, Instant now) {
        Snapshot.Answer before = answers.get(draft);
        Instant at = SyncedStore.laterThan(before == null ? null : before.at(), millis(now));
        answers.put(draft, new Snapshot.Answer(open, at));
    }

    private Optional<String> setting(String name) {
        return Optional.ofNullable(settings.get(name))
                .map(Snapshot.Setting::value)
                .filter(value -> !value.isEmpty());
    }

    private void saveSetting(String name, String value, Instant now) {
        Snapshot.Setting before = settings.get(name);
        Instant last = before == null ? null : before.changedAt();
        settings.put(
                name, new Snapshot.Setting(value, SyncedStore.laterThan(last, millis(now))));
    }

    /** Storage keeps milliseconds, so the stand-in does too. */
    private static Instant millis(Instant at) {
        return at.truncatedTo(ChronoUnit.MILLIS);
    }

    private static <K, V> void replace(Map<K, V> old, Map<K, V> now) {
        old.clear();
        old.putAll(now);
    }

    private static List<Deleted> toList(Map<UUID, Instant> deleted) {
        List<Deleted> list = new ArrayList<>();
        deleted.forEach((id, at) -> list.add(new Deleted(id, at)));
        return List.copyOf(list);
    }
}
