package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.CashCount;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.RegularBill;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Forgets everything when it is closed. For tests, and for building screens. */
public final class InMemoryStore implements TokasStore {

    private final Map<UUID, Entry> entries = new HashMap<>();
    private final Map<UUID, Instant> deleted = new HashMap<>();
    private final Map<UUID, RegularBill> bills = new HashMap<>();
    private final Map<UUID, Instant> deletedBills = new HashMap<>();
    private Money goal;
    private CashCount cashCount;
    private boolean lockWanted = true;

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
    public synchronized void close() {
        entries.clear();
        deleted.clear();
        bills.clear();
        deletedBills.clear();
        goal = null;
        cashCount = null;
        lockWanted = true;
    }

    private static List<Deleted> toList(Map<UUID, Instant> deleted) {
        return deleted.entrySet().stream()
                .map(each -> new Deleted(each.getKey(), each.getValue()))
                .collect(Collectors.toList());
    }
}
