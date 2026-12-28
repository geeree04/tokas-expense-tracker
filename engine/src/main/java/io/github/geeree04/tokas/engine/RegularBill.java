package io.github.geeree04.tokas.engine;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/**
 * Something that is paid every month, such as the internet. It adds itself on its day.
 *
 * @param dayOfMonth 1 to 31; in a shorter month it is paid on the last day
 * @param first the first month in which it adds itself
 */
public record RegularBill(
        UUID id,
        String name,
        Money amount,
        Category category,
        PaidWith paidWith,
        int dayOfMonth,
        YearMonth first,
        Instant changedAt) {

    public static final int LONGEST_NAME = 60;

    public RegularBill {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(paidWith, "paidWith");
        Objects.requireNonNull(first, "first");
        changedAt = changedAt.truncatedTo(ChronoUnit.MILLIS);
        name = name.strip();
        if (name.isEmpty() || name.length() > LONGEST_NAME) {
            throw new IllegalArgumentException("A bill needs a name of at most " + LONGEST_NAME);
        }
        if (amount.cents() <= 0) {
            throw new IllegalArgumentException("An amount must be above zero");
        }
        if (dayOfMonth < 1 || dayOfMonth > 31) {
            throw new IllegalArgumentException("No month has a day " + dayOfMonth);
        }
    }

    /**
     * The first month for a bill that is made or changed today. A day that has passed is taken as
     * paid, so that nothing is counted twice.
     */
    public static YearMonth firstMonth(int dayOfMonth, LocalDate today) {
        YearMonth month = YearMonth.from(today);
        return dayIn(month, dayOfMonth).isBefore(today) ? month.plusMonths(1) : month;
    }

    public LocalDate dayIn(YearMonth month) {
        return dayIn(month, dayOfMonth);
    }

    /** The next time it adds itself, today included. */
    public LocalDate next(LocalDate today) {
        YearMonth month = firstMonth(dayOfMonth, today);
        return dayIn(month.isBefore(first) ? first : month);
    }

    /**
     * The expense it adds in a month. It always has the same id, so it cannot be added twice, not
     * even by two devices that do not know of each other yet.
     */
    public Entry entryFor(YearMonth month, Instant now) {
        byte[] name = (id + " " + month).getBytes(StandardCharsets.UTF_8);
        return new Entry(
                UUID.nameUUIDFromBytes(name),
                EntryKind.EXPENSE,
                amount,
                dayIn(month),
                category,
                paidWith,
                this.name,
                now);
    }

    private static LocalDate dayIn(YearMonth month, int dayOfMonth) {
        return month.atDay(Math.min(dayOfMonth, month.lengthOfMonth()));
    }
}
