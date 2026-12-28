package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.CashCount;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.RegularBill;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Forgets everything when it is closed. For tests, and for building screens. */
public final class InMemoryStore implements TokasStore {

    private final Map<UUID, Entry> entries = new HashMap<>();
    private final Map<UUID, Instant> deleted = new HashMap<>();
    private final Map<UUID, RegularBill> bills = new HashMap<>();
    private final Map<UUID, Instant> deletedBills = new HashMap<>();
    private final Map<UUID, Draft> drafts = new HashMap<>();
    private final Set<UUID> settledDrafts = new HashSet<>();
    private final Map<UUID, Set<Source>> seenBy = new HashMap<>();
    private Money goal;
    private CashCount cashCount;
    private boolean lockWanted = true;
    private Set<String> watchedApps = Set.of();

    @Override
    public synchronized void saveAll(Collection<Entry> changed) {
        // Copied first, so that a null in the list stops the save before anything is changed.
        for (Entry entry : List.copyOf(changed)) {
            entries.put(entry.id(), entry);
            deleted.remove(entry.id());
        }
    }

    @Override
    public synchronized void delete(UUID id, Instant now) {
        if (entries.remove(id) != null) {
            deleted.put(id, now.truncatedTo(ChronoUnit.MILLIS));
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
        bills.put(bill.id(), bill);
        deletedBills.remove(bill.id());
    }

    @Override
    public synchronized void deleteBill(UUID id, Instant now) {
        if (bills.remove(id) != null) {
            deletedBills.put(id, now.truncatedTo(ChronoUnit.MILLIS));
        }
    }

    @Override
    public synchronized List<Deleted> deletedBills() {
        return toList(deletedBills);
    }

    @Override
    public synchronized Optional<Money> goal() {
        return Optional.ofNullable(goal);
    }

    @Override
    public synchronized void saveGoal(Money goal, Instant now) {
        this.goal = goal;
    }

    @Override
    public synchronized Optional<CashCount> cashCount() {
        return Optional.ofNullable(cashCount);
    }

    @Override
    public synchronized void saveCashCount(CashCount count, Instant now) {
        cashCount = count;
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
            if (!settledDrafts.contains(draft.id())) {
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
            settledDrafts.add(draft);
        }
    }

    @Override
    public synchronized void putBack(Draft draft) {
        settledDrafts.remove(draft.id());
        drafts.put(draft.id(), draft);
    }

    @Override
    public synchronized Map<UUID, Set<Source>> seenBy() {
        Map<UUID, Set<Source>> copy = new HashMap<>();
        seenBy.forEach((id, sources) -> copy.put(id, EnumSet.copyOf(sources)));
        return copy;
    }

    @Override
    public synchronized void close() {
        entries.clear();
        deleted.clear();
        bills.clear();
        deletedBills.clear();
        drafts.clear();
        settledDrafts.clear();
        seenBy.clear();
        goal = null;
        cashCount = null;
        lockWanted = true;
        watchedApps = Set.of();
    }

    private static List<Deleted> toList(Map<UUID, Instant> deleted) {
        return deleted.entrySet().stream()
                .map(each -> new Deleted(each.getKey(), each.getValue()))
                .collect(Collectors.toList());
    }
}
