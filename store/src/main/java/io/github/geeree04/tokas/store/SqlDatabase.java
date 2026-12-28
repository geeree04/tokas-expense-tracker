package io.github.geeree04.tokas.store;

import java.util.List;
import java.util.function.Function;

/**
 * The few things {@link SqlEntryStore} needs from a database. Android and Windows reach SQLite
 * in different ways; each has a small class that does just this, and shares everything else.
 *
 * <p>Arguments are {@code String}, {@code Long} or {@code null}. Failures are reported as
 * {@link StoreException}.
 */
public interface SqlDatabase extends AutoCloseable {

    void execute(String sql, Object... arguments);

    <T> List<T> query(String sql, Function<Row, T> mapper, Object... arguments);

    /** Keeps everything the work did or, if it throws, none of it. */
    void inTransaction(Runnable work);

    @Override
    void close();

    /** One line of a result. Columns are counted from 0. */
    interface Row {
        String text(int column);

        long number(int column);
    }
}
