package io.github.geeree04.tokas.store;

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
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Keeps everything in SQLite, the same way on Android and Windows. */
public final class SqlStore implements TokasStore {

    private static final String COLUMNS =
            "id, kind, cents, day, category, paid_with, note, changed_at";
    private static final String BILL_COLUMNS =
            "id, name, cents, category, paid_with, day_of_month, first_month, changed_at";
    private static final String DRAFT_COLUMNS =
            "id, source, kind, cents, day, category, paid_with, note, found_at";
    private static final String GOAL = "goal";
    private static final String CASH_COUNT = "cash_count";
    private static final String LOCK = "lock";
    private static final String WATCHED_APPS = "watched_apps";

    private final SqlDatabase database;

    /** Takes over the database, and closes it when the tables cannot be brought up to date. */
    public SqlStore(SqlDatabase database) {
        this.database = database;
        try {
            Schema.bringUpToDate(database, Schema.STEPS);
        } catch (RuntimeException e) {
            database.close();
            throw e;
        }
    }

    @Override
    public synchronized void saveAll(Collection<Entry> entries) {
        database.inTransaction(
                () -> entries.forEach(this::insert));
    }

    @Override
    public synchronized void delete(UUID id, Instant now) {
        delete("entry", "deleted_entry", id, now);
    }

    @Override
    public synchronized Optional<Entry> find(UUID id) {
        return database
                .query(
                        "SELECT " + COLUMNS + " FROM entry WHERE id = ?",
                        SqlStore::toEntry,
                        id.toString())
                .stream()
                .findFirst();
    }

    @Override
    public synchronized List<Entry> all() {
        return database.query("SELECT " + COLUMNS + " FROM entry", SqlStore::toEntry);
    }

    @Override
    public synchronized List<Deleted> deleted() {
        return deletedFrom("deleted_entry");
    }

    @Override
    public synchronized List<RegularBill> bills() {
        return database.query(
                "SELECT " + BILL_COLUMNS + " FROM regular_bill", SqlStore::toBill);
    }

    @Override
    public synchronized void saveBill(RegularBill bill) {
        String id = bill.id().toString();
        database.inTransaction(
                () -> {
                    database.execute("DELETE FROM deleted_bill WHERE id = ?", id);
                    database.execute(
                            "INSERT OR REPLACE INTO regular_bill (" + BILL_COLUMNS + ")"
                                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                            id,
                            bill.name(),
                            bill.amount().cents(),
                            bill.category().name(),
                            bill.paidWith().name(),
                            (long) bill.dayOfMonth(),
                            bill.first().toString(),
                            bill.changedAt().toEpochMilli());
                });
    }

    @Override
    public synchronized void deleteBill(UUID id, Instant now) {
        delete("regular_bill", "deleted_bill", id, now);
    }

    @Override
    public synchronized List<Deleted> deletedBills() {
        return deletedFrom("deleted_bill");
    }

    @Override
    public synchronized Optional<Money> goal() {
        return setting(GOAL).map(cents -> new Money(Long.parseLong(cents)));
    }

    @Override
    public synchronized void saveGoal(Money goal, Instant now) {
        // An empty value and not a missing line, so that a sync can see when it was taken away.
        saveSetting(GOAL, goal == null ? "" : Long.toString(goal.cents()), now);
    }

    @Override
    public synchronized Optional<CashCount> cashCount() {
        return setting(CASH_COUNT)
                .map(value -> value.split(" "))
                .map(
                        parts ->
                                new CashCount(
                                        new Money(Long.parseLong(parts[0])),
                                        LocalDate.parse(parts[1]),
                                        new Money(Long.parseLong(parts[2]))));
    }

    @Override
    public synchronized void saveCashCount(CashCount count, Instant now) {
        String value =
                count.amount().cents() + " " + count.day() + " " + count.movedThatDay().cents();
        saveSetting(CASH_COUNT, value, now);
    }

    @Override
    public synchronized boolean lockWanted() {
        return setting(LOCK).map(Boolean::parseBoolean).orElse(true);
    }

    @Override
    public synchronized void saveLockWanted(boolean wanted, Instant now) {
        saveSetting(LOCK, Boolean.toString(wanted), now);
    }

    @Override
    public synchronized Set<String> watchedApps() {
        return setting(WATCHED_APPS).stream()
                .flatMap(apps -> Stream.of(apps.split("\n")))
                .filter(app -> !app.isEmpty())
                .collect(Collectors.toSet());
    }

    @Override
    public synchronized void saveWatchedApps(Set<String> apps, Instant now) {
        saveSetting(WATCHED_APPS, String.join("\n", apps), now);
    }

    @Override
    public synchronized List<Draft> drafts() {
        return database.query("SELECT " + DRAFT_COLUMNS + " FROM draft", SqlStore::toDraft);
    }

    @Override
    public synchronized void addDrafts(Collection<Draft> drafts) {
        database.inTransaction(
                () -> {
                    for (Draft draft : drafts) {
                        String id = draft.id().toString();
                        if (!exists("draft", id) && !exists("settled_draft", id)) {
                            insert(draft);
                        }
                    }
                });
    }

    @Override
    public synchronized void changeDraft(Draft draft) {
        database.inTransaction(
                () -> {
                    if (exists("draft", draft.id().toString())) {
                        insert(draft);
                    }
                });
    }

    @Override
    public synchronized void keepDraft(UUID draft, Entry entry, Instant now) {
        String id = draft.toString();
        database.inTransaction(
                () -> {
                    if (!exists("draft", id)) {
                        return;
                    }
                    insert(entry);
                    database.execute(
                            "INSERT OR IGNORE INTO seen_by (entry_id, source)"
                                    + " SELECT ?, source FROM draft WHERE id = ?",
                            entry.id().toString(),
                            id);
                    settle(id, now);
                });
    }

    @Override
    public synchronized void throwAway(UUID draft, Instant now) {
        String id = draft.toString();
        database.inTransaction(
                () -> {
                    if (exists("draft", id)) {
                        settle(id, now);
                    }
                });
    }

    @Override
    public synchronized void putBack(Draft draft) {
        database.inTransaction(
                () -> {
                    database.execute(
                            "DELETE FROM settled_draft WHERE id = ?", draft.id().toString());
                    insert(draft);
                });
    }

    @Override
    public synchronized Map<UUID, Set<Source>> seenBy() {
        Map<UUID, Set<Source>> seen = new HashMap<>();
        database.query(
                "SELECT entry_id, source FROM seen_by",
                row ->
                        seen.computeIfAbsent(
                                        UUID.fromString(row.text(0)),
                                        id -> EnumSet.noneOf(Source.class))
                                .add(Source.valueOf(row.text(1))));
        return seen;
    }

    @Override
    public synchronized void close() {
        database.close();
    }

    private void insert(Entry entry) {
        String id = entry.id().toString();
        database.execute("DELETE FROM deleted_entry WHERE id = ?", id);
        database.execute(
                "INSERT OR REPLACE INTO entry (" + COLUMNS + ")"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id,
                entry.kind().name(),
                entry.amount().cents(),
                entry.day().toString(),
                entry.category() == null ? null : entry.category().name(),
                entry.paidWith().name(),
                entry.note(),
                entry.changedAt().toEpochMilli());
    }

    private void insert(Draft draft) {
        database.execute(
                "INSERT OR REPLACE INTO draft (" + DRAFT_COLUMNS + ")"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                draft.id().toString(),
                draft.source().name(),
                draft.kind().name(),
                draft.amount() == null ? null : draft.amount().cents(),
                draft.day().toString(),
                draft.category() == null ? null : draft.category().name(),
                draft.paidWith().name(),
                draft.note(),
                draft.foundAt().toEpochMilli());
    }

    /** Only the id stays, so that the same draft is not read again. */
    private void settle(String draft, Instant now) {
        database.execute(
                "INSERT INTO settled_draft (id, settled_at) VALUES (?, ?)",
                draft,
                now.toEpochMilli());
        database.execute("DELETE FROM draft WHERE id = ?", draft);
    }

    private boolean exists(String table, String id) {
        return !database
                .query("SELECT id FROM " + table + " WHERE id = ?", row -> row.text(0), id)
                .isEmpty();
    }

    /** Leaves only the id and the time behind. */
    private void delete(String table, String deletedTable, UUID id, Instant now) {
        database.inTransaction(
                () -> {
                    database.execute(
                            "INSERT INTO " + deletedTable + " (id, deleted_at)"
                                    + " SELECT id, ? FROM " + table + " WHERE id = ?",
                            now.toEpochMilli(),
                            id.toString());
                    database.execute("DELETE FROM " + table + " WHERE id = ?", id.toString());
                });
    }

    private List<Deleted> deletedFrom(String table) {
        return database.query(
                "SELECT id, deleted_at FROM " + table,
                row ->
                        new Deleted(
                                UUID.fromString(row.text(0)), Instant.ofEpochMilli(row.number(1))));
    }

    private Optional<String> setting(String name) {
        return database
                .query("SELECT value FROM setting WHERE name = ?", row -> row.text(0), name)
                .stream()
                .filter(value -> !value.isEmpty())
                .findFirst();
    }

    private void saveSetting(String name, String value, Instant now) {
        database.execute(
                "INSERT OR REPLACE INTO setting (name, value, changed_at) VALUES (?, ?, ?)",
                name,
                value,
                now.toEpochMilli());
    }

    private static RegularBill toBill(SqlDatabase.Row row) {
        return new RegularBill(
                UUID.fromString(row.text(0)),
                row.text(1),
                new Money(row.number(2)),
                Category.valueOf(row.text(3)),
                PaidWith.valueOf(row.text(4)),
                (int) row.number(5),
                YearMonth.parse(row.text(6)),
                Instant.ofEpochMilli(row.number(7)));
    }

    private static Draft toDraft(SqlDatabase.Row row) {
        String category = row.text(5);
        return new Draft(
                UUID.fromString(row.text(0)),
                Source.valueOf(row.text(1)),
                EntryKind.valueOf(row.text(2)),
                // SQLite gives 0 for an empty number, and a draft never has 0 as its amount.
                row.number(3) == 0 ? null : new Money(row.number(3)),
                LocalDate.parse(row.text(4)),
                category == null ? null : Category.valueOf(category),
                PaidWith.valueOf(row.text(6)),
                row.text(7),
                Instant.ofEpochMilli(row.number(8)));
    }

    private static Entry toEntry(SqlDatabase.Row row) {
        String category = row.text(4);
        return new Entry(
                UUID.fromString(row.text(0)),
                EntryKind.valueOf(row.text(1)),
                new Money(row.number(2)),
                LocalDate.parse(row.text(3)),
                category == null ? null : Category.valueOf(category),
                PaidWith.valueOf(row.text(5)),
                row.text(6),
                Instant.ofEpochMilli(row.number(7)));
    }
}
