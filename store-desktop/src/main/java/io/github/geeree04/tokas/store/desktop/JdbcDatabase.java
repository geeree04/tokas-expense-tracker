package io.github.geeree04.tokas.store.desktop;

import io.github.geeree04.tokas.store.SqlDatabase;
import io.github.geeree04.tokas.store.StoreException;
import io.github.geeree04.tokas.store.StoreException.Reason;
import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.sqlite.mc.SQLiteMCSqlCipherConfig;

/** An encrypted SQLite file on a computer. */
public final class JdbcDatabase implements SqlDatabase {

    private final Connection connection;

    private JdbcDatabase(Connection connection) {
        this.connection = connection;
    }

    /** Opens the file, or makes it when it does not exist. */
    public static JdbcDatabase open(File file, byte[] key) {
        Connection connection = null;
        try {
            connection =
                    DriverManager.getConnection(
                            "jdbc:sqlite:" + file.getAbsolutePath(),
                            SQLiteMCSqlCipherConfig.getV4Defaults()
                                    .withHexKey(key)
                                    .build()
                                    .toProperties());
            try (var statement = connection.createStatement()) {
                // The key is only tried once something is read.
                statement.executeQuery("SELECT count(*) FROM sqlite_master").close();
                // What is saved survives a crash or a power cut.
                statement.execute("PRAGMA journal_mode = DELETE");
                statement.execute("PRAGMA synchronous = FULL");
                // Deleted entries are overwritten, not only marked as free space.
                statement.execute("PRAGMA secure_delete = ON");
            }
            return new JdbcDatabase(connection);
        } catch (SQLException e) {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException closing) {
                    e.addSuppressed(closing);
                }
            }
            throw new StoreException(Reason.CANNOT_UNLOCK, "The data cannot be unlocked", e);
        }
    }

    @Override
    public void execute(String sql, Object... arguments) {
        try (PreparedStatement statement = prepare(sql, arguments)) {
            statement.execute();
        } catch (SQLException e) {
            throw failed(e);
        }
    }

    @Override
    public <T> List<T> query(String sql, Function<Row, T> mapper, Object... arguments) {
        try (PreparedStatement statement = prepare(sql, arguments);
                ResultSet result = statement.executeQuery()) {
            Row row = new ResultRow(result);
            List<T> found = new ArrayList<>();
            while (result.next()) {
                found.add(mapper.apply(row));
            }
            return found;
        } catch (SQLException e) {
            throw failed(e);
        }
    }

    @Override
    public void inTransaction(Runnable work) {
        execute("BEGIN IMMEDIATE");
        try {
            work.run();
            execute("COMMIT");
        } catch (Throwable e) {
            try {
                execute("ROLLBACK");
            } catch (StoreException rollback) {
                // SQLite has already rolled back by itself, for example when the disk is full.
                e.addSuppressed(rollback);
            }
            throw e;
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw failed(e);
        }
    }

    private PreparedStatement prepare(String sql, Object... arguments) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        try {
            for (int i = 0; i < arguments.length; i++) {
                statement.setObject(i + 1, arguments[i]);
            }
            return statement;
        } catch (SQLException e) {
            statement.close();
            throw e;
        }
    }

    private static StoreException failed(SQLException e) {
        return new StoreException(Reason.FAILED, "The data could not be read or saved", e);
    }

    private record ResultRow(ResultSet result) implements Row {
        @Override
        public String text(int column) {
            try {
                return result.getString(column + 1);
            } catch (SQLException e) {
                throw failed(e);
            }
        }

        @Override
        public long number(int column) {
            try {
                return result.getLong(column + 1);
            } catch (SQLException e) {
                throw failed(e);
            }
        }
    }
}
