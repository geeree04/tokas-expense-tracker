package io.github.geeree04.tokas.engine.inbox;

import io.github.geeree04.tokas.engine.Entry;
import java.time.Instant;

/**
 * An entry that is probably the same payment as a draft. The app asks; it never joins two
 * payments by itself.
 *
 * @param entry already saved, or a regular bill that has not added itself yet
 * @param expected whether a regular bill made it, and no real payment has been seen for it
 */
public record Match(Entry entry, boolean expected) {

    /**
     * The one entry for both. What someone typed stays as it is. An expected bill gets the amount
     * and day of the real payment, and keeps its id, so the bill does not add itself again.
     */
    public Entry joinedWith(Draft draft, Instant now) {
        if (!expected) {
            return entry;
        }
        return new Entry(
                entry.id(),
                entry.kind(),
                draft.amount(),
                draft.day(),
                entry.category(),
                draft.paidWith(),
                entry.note(),
                now);
    }
}
