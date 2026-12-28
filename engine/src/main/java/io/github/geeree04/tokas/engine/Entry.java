package io.github.geeree04.tokas.engine;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/**
 * One line in the tracker. An entry never changes: editing makes a new one with the same id.
 *
 * @param id stays the same through every edit, on every device
 * @param amount always above zero; {@code kind} says which way the money went
 * @param day the day it was paid, not the day it was typed
 * @param category set for expenses only, otherwise {@code null}
 * @param note free text, may be empty
 * @param changedAt when it was last edited, so that the newest edit can win during a sync
 */
public record Entry(
        UUID id,
        EntryKind kind,
        Money amount,
        LocalDate day,
        Category category,
        PaidWith paidWith,
        String note,
        Instant changedAt) {

    public static final int LONGEST_NOTE = 200;

    public Entry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(paidWith, "paidWith");
        // Storage keeps milliseconds, so an entry is the same before and after it is saved.
        changedAt = changedAt.truncatedTo(ChronoUnit.MILLIS);
        note = Objects.requireNonNull(note, "note").strip();
        if (amount.cents() <= 0) {
            throw new IllegalArgumentException("An amount must be above zero");
        }
        if ((kind == EntryKind.EXPENSE) != (category != null)) {
            throw new IllegalArgumentException("Expenses, and only expenses, have a category");
        }
        if (note.length() > LONGEST_NOTE) {
            throw new IllegalArgumentException("A note has at most " + LONGEST_NOTE + " characters");
        }
    }

    public static Entry expense(
            Money amount, LocalDate day, Category category, PaidWith paidWith, String note, Instant now) {
        return new Entry(
                UUID.randomUUID(), EntryKind.EXPENSE, amount, day, category, paidWith, note, now);
    }

    public static Entry income(Money amount, LocalDate day, String note, Instant now) {
        return new Entry(
                UUID.randomUUID(), EntryKind.INCOME, amount, day, null, PaidWith.BANK, note, now);
    }

    public static Entry toSavings(Money amount, LocalDate day, String note, Instant now) {
        return new Entry(
                UUID.randomUUID(), EntryKind.TO_SAVINGS, amount, day, null, PaidWith.BANK, note, now);
    }

    public static Entry fromSavings(Money amount, LocalDate day, String note, Instant now) {
        return new Entry(
                UUID.randomUUID(), EntryKind.FROM_SAVINGS, amount, day, null, PaidWith.BANK, note, now);
    }

    public static Entry toCash(Money amount, LocalDate day, String note, Instant now) {
        return new Entry(
                UUID.randomUUID(), EntryKind.TO_CASH, amount, day, null, PaidWith.BANK, note, now);
    }

    /** The same, changed at another time. */
    public Entry withChangedAt(Instant at) {
        return new Entry(id, kind, amount, day, category, paidWith, note, at);
    }
}
