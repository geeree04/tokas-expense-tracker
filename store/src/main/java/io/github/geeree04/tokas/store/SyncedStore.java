package io.github.geeree04.tokas.store;

import java.time.Instant;

/** What is needed to keep several devices the same. */
public interface SyncedStore {

    Snapshot snapshot();

    /**
     * Merges what other devices have into this store, all of it or nothing.
     *
     * @return what is in the store now
     */
    Snapshot takeIn(Snapshot others);

    /**
     * The time for a change, always after the one it replaces. A clock that was wrong once would
     * otherwise win against every later change.
     *
     * @param before the time of the last change, or {@code null}
     */
    static Instant laterThan(Instant before, Instant now) {
        return before == null || now.isAfter(before) ? now : before.plusMillis(1);
    }
}
