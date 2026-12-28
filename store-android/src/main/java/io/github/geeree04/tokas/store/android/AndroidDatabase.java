package io.github.geeree04.tokas.store.android;

import android.database.Cursor;
import android.database.SQLException;
import io.github.geeree04.tokas.store.SqlDatabase;
import io.github.geeree04.tokas.store.StoreException;
import io.github.geeree04.tokas.store.StoreException.Reason;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.zetetic.database.DatabaseErrorHandler;
import net.zetetic.database.sqlcipher.SQLiteDatabase;

/** An encrypted SQLite file on a phone. */
public final class AndroidDatabase implements SqlDatabase {

    /** The usual handler deletes a file it cannot read. Money data is never thrown away. */
    private static final DatabaseErrorHandler KEEP_THE_FILE = (database, exception) -> {};

    static {
        System.loadLibrary("sqlcipher");
    }

    private final SQLiteDatabase database;

    private AndroidDatabase(SQLiteDatabase database) {
        this.database = database;
    }

    /** Opens the file, or makes it when it does not exist. */
    public static AndroidDatabase open(File file, byte[] key) {
        SQLiteDatabase database = null;
        try {
            database =
                    SQLiteDatabase.openOrCreateDatabase(file, rawKey(key), null, KEEP_THE_FILE);
            // The key is only tried once something is read.
            read(database, "SELECT count(*) FROM sqlite_master");
            // What is saved survives a crash or an empty battery.
            read(database, "PRAGMA journal_mode = DELETE");
            database.execSQL("PRAGMA synchronous = FULL");
            // Deleted entries are overwritten, not only marked as free space.
            read(database, "PRAGMA secure_delete = ON");
            return new AndroidDatabase(database);
        } catch (SQLException e) {
            if (database != null) {
                database.close();
            }
            throw new StoreException(Reason.CANNOT_UNLOCK, "The data cannot be unlocked", e);
        }
    }

    @Override
    public void execute(String sql, Object... arguments) {
        try {
            database.execSQL(sql, arguments);
        } catch (SQLException e) {
            throw failed(e);
        }
    }

    @Override
    public <T> List<T> query(String sql, Function<Row, T> mapper, Object... arguments) {
        String[] texts = new String[arguments.length];
        for (int i = 0; i < arguments.length; i++) {
            texts[i] = String.valueOf(arguments[i]);
        }
        try (Cursor cursor = database.rawQuery(sql, texts)) {
            Row row = new CursorRow(cursor);
            List<T> found = new ArrayList<>();
            while (cursor.moveToNext()) {
                found.add(mapper.apply(row));
            }
            return found;
        } catch (SQLException e) {
            throw failed(e);
        }
    }

    @Override
    public void inTransaction(Runnable work) {
        try {
            database.beginTransaction();
            try {
                work.run();
                database.setTransactionSuccessful();
            } finally {
                database.endTransaction();
            }
        } catch (SQLException e) {
            throw failed(e);
        }
    }

    @Override
    public void close() {
        database.close();
    }

    private static void read(SQLiteDatabase database, String sql) {
        try (Cursor cursor = database.rawQuery(sql, new String[0])) {
            cursor.moveToFirst();
        }
    }

    /** SQLCipher uses a key written like this directly, instead of treating it as a password. */
    private static byte[] rawKey(byte[] key) {
        StringBuilder text = new StringBuilder("x'");
        for (byte b : key) {
            text.append(Character.forDigit((b >> 4) & 0xF, 16));
            text.append(Character.forDigit(b & 0xF, 16));
        }
        return text.append('\'').toString().getBytes(StandardCharsets.US_ASCII);
    }

    private static StoreException failed(SQLException e) {
        return new StoreException(Reason.FAILED, "The data could not be read or saved", e);
    }

    private static final class CursorRow implements Row {
        private final Cursor cursor;

        CursorRow(Cursor cursor) {
            this.cursor = cursor;
        }

        @Override
        public String text(int column) {
            return cursor.getString(column);
        }

        @Override
        public long number(int column) {
            return cursor.getLong(column);
        }
    }
}
