package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.Entry;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Forgets everything when it is closed. For tests, and for building screens. */
public final class InMemoryEntryStore implements EntryStore {

    private final Map<UUID, Entry> entries = new HashMap<>();
    private final Map<UUID, Instant> deleted = new HashMap<>();

    @Override
    public synchronized void saveAll(Collection<Entry> changed) {
        // Copied first, so that a null in the list stops the save before anything is changed.
        for (Entry entry : List.copyOf(changed)) {
            entries.put(entry.id(), entry);
            deleted.remove(entry.id());
        }
    }

    @Override
    public synchronized void delete(UUID id, Instant now) {
        if (entries.remove(id) != null) {
            deleted.put(id, now.truncatedTo(ChronoUnit.MILLIS));
        }
    }

    @Override
    public synchronized Optional<Entry> find(UUID id) {
        return Optional.ofNullable(entries.get(id));
    }

    @Override
    public synchronized List<Entry> all() {
        return List.copyOf(entries.values());
    }

    @Override
    public synchronized List<Deleted> deleted() {
        return deleted.entrySet().stream()
                .map(entry -> new Deleted(entry.getKey(), entry.getValue()))
                .collect(Collectors.toList());
    }

    @Override
    public synchronized void close() {
        entries.clear();
        deleted.clear();
    }
}
