package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Keeps entries in SQLite, the same way on Android and Windows. */
public final class SqlEntryStore implements EntryStore {

    private static final String COLUMNS =
            "id, kind, cents, day, category, paid_with, note, changed_at";

    private final SqlDatabase database;

    /** Takes over the database, and closes it when the tables cannot be brought up to date. */
    public SqlEntryStore(SqlDatabase database) {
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
                () -> {
                    for (Entry entry : entries) {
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
                });
    }

    @Override
    public synchronized void delete(UUID id, Instant now) {
        database.inTransaction(
                () -> {
                    database.execute(
                            "INSERT INTO deleted_entry (id, deleted_at)"
                                    + " SELECT id, ? FROM entry WHERE id = ?",
                            now.toEpochMilli(),
                            id.toString());
                    database.execute("DELETE FROM entry WHERE id = ?", id.toString());
                });
    }

    @Override
    public synchronized Optional<Entry> find(UUID id) {
        return database
                .query(
                        "SELECT " + COLUMNS + " FROM entry WHERE id = ?",
                        SqlEntryStore::toEntry,
                        id.toString())
                .stream()
                .findFirst();
    }

    @Override
    public synchronized List<Entry> all() {
        return database.query("SELECT " + COLUMNS + " FROM entry", SqlEntryStore::toEntry);
    }

    @Override
    public synchronized List<Deleted> deleted() {
        return database.query(
                "SELECT id, deleted_at FROM deleted_entry",
                row ->
                        new Deleted(
                                UUID.fromString(row.text(0)), Instant.ofEpochMilli(row.number(1))));
    }

    @Override
    public synchronized void close() {
        database.close();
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
