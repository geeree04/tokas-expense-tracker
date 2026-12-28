package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.Entry;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Where entries are kept. The rest of the app knows only this, not the database behind it.
 *
 * <p>When a method returns, the change is on the disk. When it throws {@link StoreException},
 * nothing was changed. A store may be used from any thread.
 */
public interface EntryStore extends AutoCloseable {

    /** Adds the entry, or replaces the one with the same id. */
    default void save(Entry entry) {
        saveAll(List.of(entry));
    }

    /** Saves all of them or, if one fails, none. */
    void saveAll(Collection<Entry> entries);

    /**
     * Removes the entry and everything in it. Only its id and the time stay behind, so that a
     * sync cannot bring it back from another device. Unknown ids are ignored.
     */
    void delete(UUID id, Instant now);

    Optional<Entry> find(UUID id);

    /** All entries, in no particular order. */
    List<Entry> all();

    /** The ids that were deleted, with the time. */
    List<Deleted> deleted();

    @Override
    void close();

    record Deleted(UUID id, Instant at) {}
}
