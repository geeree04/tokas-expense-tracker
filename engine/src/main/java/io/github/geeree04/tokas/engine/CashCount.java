package io.github.geeree04.tokas.engine;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Objects;

/**
 * What was in the wallet when it was counted. From there the app works out what should be in it
 * now, so a forgotten expense shows up at the next count.
 *
 * @param movedThatDay how much cash the entries of that day had already moved when it was
 *     counted. Entries have a day but no hour, so this tells the ones before the count from the
 *     ones after it.
 */
public record CashCount(Money amount, LocalDate day, Money movedThatDay) {

    public CashCount {
        Objects.requireNonNull(day, "day");
        Objects.requireNonNull(movedThatDay, "movedThatDay");
        if (amount.isNegative()) {
            throw new IllegalArgumentException("A wallet cannot hold less than nothing");
        }
    }

    public static CashCount of(Money amount, LocalDate today, Collection<Entry> entries) {
        return new CashCount(amount, today, moved(entries, today, today));
    }

    /** What should be in the wallet today. Below zero when a withdrawal was not written down. */
    public Money expected(Collection<Entry> entries, LocalDate today) {
        return amount.plus(moved(entries, day, today)).minus(movedThatDay);
    }

    private static Money moved(Collection<Entry> entries, LocalDate from, LocalDate to) {
        Money moved = Money.ZERO;
        for (Entry entry : entries) {
            if (entry.day().isBefore(from) || entry.day().isAfter(to)) {
                continue;
            }
            if (entry.kind() == EntryKind.TO_CASH) {
                moved = moved.plus(entry.amount());
            } else if (entry.kind() == EntryKind.EXPENSE && entry.paidWith() == PaidWith.CASH) {
                moved = moved.minus(entry.amount());
            }
        }
        return moved;
    }
}
