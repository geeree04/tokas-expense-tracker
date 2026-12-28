package io.github.geeree04.tokas.engine.inbox;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/**
 * Something the app read by itself and that waits until someone has looked at it. It counts
 * nowhere before that.
 *
 * @param id the entry made from it gets the same id
 * @param amount {@code null} when it could not be read; the app asks and never guesses
 * @param category for expenses only, and {@code null} when it is not known yet
 * @param foundAt when the app read it
 */
public record Draft(
        UUID id,
        Source source,
        EntryKind kind,
        Money amount,
        LocalDate day,
        Category category,
        PaidWith paidWith,
        String note,
        Instant foundAt) {

    public Draft {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(paidWith, "paidWith");
        foundAt = foundAt.truncatedTo(ChronoUnit.MILLIS);
        note = note.strip();
        if (amount != null && amount.cents() <= 0) {
            throw new IllegalArgumentException("An amount must be above zero");
        }
        if (kind != EntryKind.EXPENSE && category != null) {
            throw new IllegalArgumentException("Only expenses have a category");
        }
        if (note.length() > Entry.LONGEST_NOTE) {
            throw new IllegalArgumentException("The note is too long");
        }
    }

    /**
     * An id made from what the source says about the payment, such as its reference number. So
     * reading the same thing again gives the same draft.
     */
    public static UUID idFor(Source source, String reference) {
        return UUID.nameUUIDFromBytes((source + " " + reference).getBytes(StandardCharsets.UTF_8));
    }

    /** Whether one tap is enough to keep it. */
    public boolean isComplete() {
        return amount != null && (kind != EntryKind.EXPENSE || category != null);
    }

    /** Only when it {@link #isComplete}. */
    public Entry toEntry(Instant now) {
        return new Entry(id, kind, amount, day, category, paidWith, note, now);
    }
}
