package io.github.geeree04.tokas.store;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import io.github.geeree04.tokas.engine.Entry;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** What a store in an encrypted file must do on top of {@link StoreContract}. */
public abstract class EncryptedStoreContract extends StoreContract {

    protected static final byte[] KEY = key(1);

    /** The same file for every call within one test, in an empty folder. */
    protected abstract File file();

    protected abstract SqlDatabase openDatabase(File file, byte[] key);

    @Override
    protected final TokasStore open() {
        return new SqlStore(openDatabase(file(), KEY));
    }

    @Test
    public void entriesAreStillThereAfterReopening() {
        Entry kept = lunch(60);
        Entry deleted = lunch(80);
        store.saveAll(List.of(kept, deleted));
        store.delete(deleted.id(), LATER);
        reopen();

        assertEquals(List.of(kept), store.all());
        assertEquals(List.of(new EntryStore.Deleted(deleted.id(), LATER)), store.deleted());
    }

    @Test
    public void nothingInTheFolderCanBeRead() throws Exception {
        store.save(lunch(60));
        assertNothingReadable();
        store.close();
        assertNothingReadable();
        store = open();
    }

    @Test
    public void theWrongKeyIsRefusedAndTheFileIsLeftAlone() throws Exception {
        Entry entry = lunch(60);
        store.save(entry);
        store.close();
        byte[] before = Files.readAllBytes(file().toPath());

        StoreException refused =
                assertThrows(StoreException.class, () -> openDatabase(file(), key(2)));

        assertEquals(StoreException.Reason.CANNOT_UNLOCK, refused.reason());
        assertArrayEquals(before, Files.readAllBytes(file().toPath()));
        store = open();
        assertEquals(List.of(entry), store.all());
    }

    @Test
    public void aDamagedFileIsRefusedAndKept() throws Exception {
        store.close();
        byte[] damaged = new byte[8192];
        Arrays.fill(damaged, (byte) 7);
        Files.write(file().toPath(), damaged);

        StoreException refused = assertThrows(StoreException.class, () -> open());

        assertEquals(StoreException.Reason.CANNOT_UNLOCK, refused.reason());
        assertArrayEquals(damaged, Files.readAllBytes(file().toPath()));
        Files.delete(file().toPath());
        store = open();
    }

    @Test
    public void aFileFromANewerVersionIsRefused() {
        store.save(lunch(60));
        store.close();
        try (SqlDatabase database = openDatabase(file(), KEY)) {
            database.execute("PRAGMA user_version = 999");
        }

        StoreException refused = assertThrows(StoreException.class, () -> open());

        assertEquals(StoreException.Reason.TOO_NEW, refused.reason());
        try (SqlDatabase database = openDatabase(file(), KEY)) {
            database.execute("PRAGMA user_version = " + Schema.STEPS.size());
        }
        store = open();
        assertEquals(1, store.all().size());
    }

    @Test
    public void anOldFileCatchesUpAndKeepsItsData() {
        store.save(lunch(60));
        store.close();
        List<List<String>> newer =
                withOneMore("ALTER TABLE entry ADD COLUMN test_shop TEXT DEFAULT 'none'");

        try (SqlDatabase database = openDatabase(file(), KEY)) {
            Schema.bringUpToDate(database, newer);
            Schema.bringUpToDate(database, newer);
            assertEquals(
                    List.of("none"),
                    database.query("SELECT test_shop FROM entry", row -> row.text(0)));
            database.execute("PRAGMA user_version = " + Schema.STEPS.size());
        }
        store = open();
        assertEquals(1, store.all().size());
    }

    @Test
    public void anUpdateThatFailsChangesNothing() {
        store.save(lunch(60));
        store.close();
        List<List<String>> broken =
                withOneMore("ALTER TABLE entry ADD COLUMN test_shop TEXT", "NOT SQL");

        try (SqlDatabase database = openDatabase(file(), KEY)) {
            assertThrows(StoreException.class, () -> Schema.bringUpToDate(database, broken));
            assertThrows(
                    StoreException.class,
                    () -> database.query("SELECT test_shop FROM entry", row -> row.text(0)));
        }
        store = open();
        assertEquals(1, store.all().size());
    }

    @Test
    public void aFileFromBeforeTheBillsCatchesUp() {
        store.save(lunch(60));
        store.close();
        try (SqlDatabase database = openDatabase(file(), KEY)) {
            for (String table :
                    List.of(
                            "regular_bill", "deleted_bill", "setting", "draft", "settled_draft",
                            "seen_by")) {
                database.execute("DROP TABLE " + table);
            }
            database.execute("PRAGMA user_version = 1");
        }
        store = open();
        assertEquals(1, store.all().size());
        store.saveBill(internet(5));
        assertEquals(1, store.bills().size());
    }

    @Test
    public void aFileFromVersion01CatchesUp() {
        store.save(lunch(60));
        store.saveBill(internet(5));
        store.close();
        try (SqlDatabase database = openDatabase(file(), KEY)) {
            for (String table : List.of("draft", "settled_draft", "seen_by")) {
                database.execute("DROP TABLE " + table);
            }
            database.execute("PRAGMA user_version = 2");
        }
        store = open();
        assertEquals(1, store.all().size());
        assertEquals(1, store.bills().size());
        assertTrue(store.drafts().isEmpty());
    }

    private static List<List<String>> withOneMore(String... statements) {
        List<List<String>> steps = new ArrayList<>(Schema.STEPS);
        steps.add(List.of(statements));
        return steps;
    }

    protected final void reopen() {
        store.close();
        store = open();
    }

    private void assertNothingReadable() throws Exception {
        File[] files = file().getParentFile().listFiles(File::isFile);
        assertTrue(files != null && files.length > 0);
        for (File found : files) {
            String text = new String(Files.readAllBytes(found.toPath()), StandardCharsets.ISO_8859_1);
            assertFalse(found.getName(), text.contains("Dholl puri"));
            assertFalse(found.getName(), text.contains("CREATE TABLE"));
            assertFalse(found.getName(), text.startsWith("SQLite format 3"));
        }
    }

    protected static byte[] key(int seed) {
        byte[] key = new byte[DataKey.BYTES];
        Arrays.fill(key, (byte) seed);
        return key;
    }
}
