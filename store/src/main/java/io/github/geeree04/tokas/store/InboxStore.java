package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Keeps what the app read by itself until someone has looked at it. */
public interface InboxStore {

    /** The drafts that wait, in no particular order. */
    List<Draft> drafts();

    /**
     * Adds the drafts that are new. One that waits already, or that was kept or thrown away
     * before, is left out: reading the same statement twice adds nothing.
     */
    void addDrafts(Collection<Draft> drafts);

    /** Replaces a draft that waits. If it does not wait any more, nothing happens. */
    void changeDraft(Draft draft);

    /**
     * Saves the entry and takes the draft out of the inbox, both or neither. If the draft does not
     * wait any more, nothing happens.
     *
     * @param entry made from the draft, or the one that was there already for the same payment
     */
    void keepDraft(UUID draft, Entry entry, Instant now);

    void throwAway(UUID draft, Instant now);

    /** Lets a draft wait again that was thrown away. */
    void putBack(Draft draft, Instant now);

    /** Which sources have reported an entry. Entries that were only typed are not in it. */
    Map<UUID, Set<Source>> seenBy();
}
