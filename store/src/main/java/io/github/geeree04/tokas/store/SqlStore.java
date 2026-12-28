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
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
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
    /** The others belong to one device. */
    private static final Set<String> SHARED = Set.of(GOAL, CASH_COUNT);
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
                () -> entries.forEach(this::change));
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
        database.inTransaction(
                () -> {
                    if (bills().contains(bill)) {
                        return;
                    }
                    Instant before = lastChange("regular_bill", "deleted_bill", bill.id());
                    insert(bill.withChangedAt(SyncedStore.laterThan(before, bill.changedAt())));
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
                        if (!exists("draft", id) && !isSettled(id)) {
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
                    change(entry);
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
    public synchronized void putBack(Draft draft, Instant now) {
        database.inTransaction(
                () -> {
                    answer(draft.id().toString(), true, now);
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

    @Override
    public synchronized Snapshot snapshot() {
        Snapshot[] read = new Snapshot[1];
        // In a transaction, so that it never holds half of a change.
        database.inTransaction(() -> read[0] = read());
        return read[0];
    }

    @Override
    public synchronized Snapshot takeIn(Snapshot others) {
        Snapshot[] merged = new Snapshot[1];
        database.inTransaction(
                () -> {
                    Snapshot before = read();
                    merged[0] = before.mergedWith(others);
                    write(before, merged[0]);
                });
        return merged[0];
    }

    private Snapshot read() {
        Map<String, Snapshot.Setting> settings = new HashMap<>();
        database.query(
                "SELECT name, value, changed_at FROM setting",
                row -> SHARED.contains(row.text(0))
                        ? settings.put(row.text(0), new Snapshot.Setting(row.text(1), at(row, 2)))
                        : null);
        Map<UUID, Snapshot.Answer> answers = new HashMap<>();
        database.query(
                "SELECT id, put_back, settled_at FROM settled_draft",
                row ->
                        answers.put(
                                UUID.fromString(row.text(0)),
                                new Snapshot.Answer(row.number(1) != 0, at(row, 2))));
        return new Snapshot(
                byId(all(), Entry::id),
                times(deleted()),
                byId(bills(), RegularBill::id),
                times(deletedBills()),
                settings,
                answers,
                seenBy());
    }

    /** Writes only what is different, because most of the time that is almost nothing. */
    private void write(Snapshot before, Snapshot after) {
        after.entries().values().stream()
                .filter(entry -> !entry.equals(before.entries().get(entry.id())))
                .forEach(this::insert);
        after.bills().values().stream()
                .filter(bill -> !bill.equals(before.bills().get(bill.id())))
                .forEach(this::insert);
        writeDeleted("entry", "deleted_entry", before.deletedEntries(), after.deletedEntries());
        writeDeleted("regular_bill", "deleted_bill", before.deletedBills(), after.deletedBills());
        after.settings()
                .forEach(
                        (name, setting) -> {
                            if (!setting.equals(before.settings().get(name))) {
                                writeSetting(name, setting.value(), setting.changedAt());
                            }
                        });
        after.answers()
                .forEach(
                        (id, answer) -> {
                            if (!answer.equals(before.answers().get(id))) {
                                writeAnswer(id.toString(), answer.open(), answer.at());
                            }
                        });
        after.seenBy()
                .forEach((id, sources) -> sources.forEach(source -> addSeenBy(id, source)));
    }

    private void writeDeleted(
            String table, String deletedTable, Map<UUID, Instant> before, Map<UUID, Instant> after) {
        after.forEach(
                (id, at) -> {
                    if (!at.equals(before.get(id))) {
                        String text = id.toString();
                        database.execute("DELETE FROM " + table + " WHERE id = ?", text);
                        database.execute(
                                "INSERT OR REPLACE INTO " + deletedTable
                                        + " (id, deleted_at) VALUES (?, ?)",
                                text,
                                at.toEpochMilli());
                    }
                });
    }

    private void addSeenBy(UUID entry, Source source) {
        database.execute(
                "INSERT OR IGNORE INTO seen_by (entry_id, source) VALUES (?, ?)",
                entry.toString(),
                source.name());
    }

    private static <T> Map<UUID, T> byId(List<T> list, Function<T, UUID> id) {
        return list.stream().collect(Collectors.toMap(id, each -> each));
    }

    private static Map<UUID, Instant> times(List<Deleted> list) {
        return list.stream().collect(Collectors.toMap(Deleted::id, Deleted::at));
    }

    private static Instant at(SqlDatabase.Row row, int column) {
        return Instant.ofEpochMilli(row.number(column));
    }

    /** Something that was changed on this device. */
    private void change(Entry entry) {
        if (find(entry.id()).filter(entry::equals).isPresent()) {
            return;
        }
        Instant before = lastChange("entry", "deleted_entry", entry.id());
        insert(entry.withChangedAt(SyncedStore.laterThan(before, entry.changedAt())));
    }

    /** When it was last changed or deleted, or {@code null} if it is new. */
    private Instant lastChange(String table, String deletedTable, UUID id) {
        return database
                .query(
                        "SELECT changed_at FROM " + table + " WHERE id = ?"
                                + " UNION SELECT deleted_at FROM " + deletedTable + " WHERE id = ?",
                        row -> at(row, 0),
                        id.toString(),
                        id.toString())
                .stream()
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    private void insert(RegularBill bill) {
        String id = bill.id().toString();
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
        answer(draft, false, now);
    }

    private void answer(String draft, boolean open, Instant now) {
        Instant before =
                database
                        .query(
                                "SELECT settled_at FROM settled_draft WHERE id = ?",
                                row -> at(row, 0),
                                draft)
                        .stream()
                        .findFirst()
                        .orElse(null);
        writeAnswer(draft, open, SyncedStore.laterThan(before, now));
    }

    private void writeAnswer(String draft, boolean open, Instant at) {
        database.execute(
                "INSERT OR REPLACE INTO settled_draft (id, settled_at, put_back) VALUES (?, ?, ?)",
                draft,
                at.toEpochMilli(),
                open ? 1L : 0L);
        if (!open) {
            database.execute("DELETE FROM draft WHERE id = ?", draft);
        }
    }

    private boolean isSettled(String draft) {
        return !database
                .query(
                        "SELECT id FROM settled_draft WHERE id = ? AND put_back = 0",
                        row -> row.text(0),
                        draft)
                .isEmpty();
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
                    if (exists(table, id.toString())) {
                        Instant before = lastChange(table, deletedTable, id);
                        database.execute("DELETE FROM " + table + " WHERE id = ?", id.toString());
                        database.execute(
                                "INSERT INTO " + deletedTable + " (id, deleted_at) VALUES (?, ?)",
                                id.toString(),
                                SyncedStore.laterThan(before, now).toEpochMilli());
                    }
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
        database.inTransaction(
                () -> {
                    Instant before =
                            database
                                    .query(
                                            "SELECT changed_at FROM setting WHERE name = ?",
                                            row -> at(row, 0),
                                            name)
                                    .stream()
                                    .findFirst()
                                    .orElse(null);
                    writeSetting(name, value, SyncedStore.laterThan(before, now));
                });
    }

    private void writeSetting(String name, String value, Instant at) {
        database.execute(
                "INSERT OR REPLACE INTO setting (name, value, changed_at) VALUES (?, ?, ?)",
                name,
                value,
                at.toEpochMilli());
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
