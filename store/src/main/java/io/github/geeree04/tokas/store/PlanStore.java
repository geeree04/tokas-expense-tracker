package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.CashCount;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.RegularBill;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps what someone plans and chooses: bills, the goal, the last cash count, the lock and
 * the apps whose notifications are read.
 */
public interface PlanStore {

    /** All bills, in no particular order. */
    List<RegularBill> bills();

    /** Adds the bill, or replaces the one with the same id. */
    void saveBill(RegularBill bill);

    /** Expenses that the bill has added stay. */
    void deleteBill(UUID id, Instant now);

    List<EntryStore.Deleted> deletedBills();

    Optional<Money> goal();

    /** @param goal {@code null} for no goal */
    void saveGoal(Money goal, Instant now);

    Optional<CashCount> cashCount();

    void saveCashCount(CashCount count, Instant now);

    /** Whether the app asks for the fingerprint or PIN. It does until someone turns it off. */
    boolean lockWanted();

    void saveLockWanted(boolean wanted, Instant now);

    /** The apps whose payment notifications are read. None, until someone picks one. */
    Set<String> watchedApps();

    void saveWatchedApps(Set<String> apps, Instant now);
}
