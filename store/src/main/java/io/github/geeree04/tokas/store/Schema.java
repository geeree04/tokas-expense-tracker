package io.github.geeree04.tokas.store;

import java.util.List;

/**
 * The tables, as a list of steps. A step that has been released is never edited: a change to the
 * tables is a new step at the end. A database remembers how many steps it has had, so a file
 * from any older version of the app catches up.
 */
final class Schema {

    static final List<List<String>> STEPS =
            List.of(
                    List.of(
                            """
                            CREATE TABLE entry (
                                id TEXT NOT NULL PRIMARY KEY,
                                kind TEXT NOT NULL,
                                cents INTEGER NOT NULL CHECK (cents > 0),
                                day TEXT NOT NULL,
                                category TEXT,
                                paid_with TEXT NOT NULL,
                                note TEXT NOT NULL,
                                changed_at INTEGER NOT NULL
                            )
                            """,
                            """
                            CREATE TABLE deleted_entry (
                                id TEXT NOT NULL PRIMARY KEY,
                                deleted_at INTEGER NOT NULL
                            )
                            """),
                    List.of(
                            """
                            CREATE TABLE regular_bill (
                                id TEXT NOT NULL PRIMARY KEY,
                                name TEXT NOT NULL,
                                cents INTEGER NOT NULL CHECK (cents > 0),
                                category TEXT NOT NULL,
                                paid_with TEXT NOT NULL,
                                day_of_month INTEGER NOT NULL CHECK (day_of_month BETWEEN 1 AND 31),
                                first_month TEXT NOT NULL,
                                changed_at INTEGER NOT NULL
                            )
                            """,
                            """
                            CREATE TABLE deleted_bill (
                                id TEXT NOT NULL PRIMARY KEY,
                                deleted_at INTEGER NOT NULL
                            )
                            """,
                            """
                            CREATE TABLE setting (
                                name TEXT NOT NULL PRIMARY KEY,
                                value TEXT NOT NULL,
                                changed_at INTEGER NOT NULL
                            )
                            """),
                    List.of(
                            """
                            CREATE TABLE draft (
                                id TEXT NOT NULL PRIMARY KEY,
                                source TEXT NOT NULL,
                                kind TEXT NOT NULL,
                                cents INTEGER CHECK (cents > 0),
                                day TEXT NOT NULL,
                                category TEXT,
                                paid_with TEXT NOT NULL,
                                note TEXT NOT NULL,
                                found_at INTEGER NOT NULL
                            )
                            """,
                            """
                            CREATE TABLE settled_draft (
                                id TEXT NOT NULL PRIMARY KEY,
                                settled_at INTEGER NOT NULL
                            )
                            """,
                            """
                            CREATE TABLE seen_by (
                                entry_id TEXT NOT NULL,
                                source TEXT NOT NULL,
                                PRIMARY KEY (entry_id, source)
                            )
                            """),
                    // A draft that was put back can wait again. Other devices have to know that.
                    List.of(
                            """
                            ALTER TABLE settled_draft
                                ADD COLUMN put_back INTEGER NOT NULL DEFAULT 0
                            """));

    private Schema() {}

    static void bringUpToDate(SqlDatabase database, List<List<String>> steps) {
        long done = database.query("PRAGMA user_version", row -> row.number(0)).get(0);
        if (done > steps.size()) {
            throw new StoreException(
                    StoreException.Reason.TOO_NEW,
                    "The data was written by a newer version of ToKas",
                    null);
        }
        for (int step = (int) done; step < steps.size(); step++) {
            List<String> statements = steps.get(step);
            int version = step + 1;
            database.inTransaction(
                    () -> {
                        statements.forEach(database::execute);
                        // PRAGMA takes no arguments; the version is our own number.
                        database.execute("PRAGMA user_version = " + version);
                    });
        }
    }
}
