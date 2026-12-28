package io.github.geeree04.tokas.engine;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The money that is left when a month is over. The app offers once to put it into savings.
 *
 * @param left always above zero
 */
public record MonthEnd(YearMonth month, Money left) {

    /**
     * Last month, when something was left and nobody has answered yet.
     *
     * @param known ids of all entries, and of the deleted ones
     */
    public static Optional<MonthEnd> of(Collection<Entry> entries, Set<UUID> known, LocalDate today) {
        YearMonth month = YearMonth.from(today).minusMonths(1);
        Money left = MonthSummary.of(month, entries).left();
        return left.cents() > 0 && !known.contains(idFor(month))
                ? Optional.of(new MonthEnd(month, left))
                : Optional.empty();
    }

    /** On the last day, so that it belongs to the month that it comes from. */
    public Entry toSavings(Instant now) {
        return new Entry(
                idFor(month), EntryKind.TO_SAVINGS, left, month.atEndOfMonth(), null, PaidWith.BANK,
                "", now);
    }

    /** Made from the month, so that it is asked once, on every device. */
    private static UUID idFor(YearMonth month) {
        return UUID.nameUUIDFromBytes(("MONTH_END " + month).getBytes(StandardCharsets.UTF_8));
    }
}
