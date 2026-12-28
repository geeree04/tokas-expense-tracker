package io.github.geeree04.tokas.engine;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Works out which regular bills have to be added now, and which are still to come. */
public final class RegularBills {

    /** After a longer pause, older months stay as they are. It also limits a wrong clock. */
    private static final int MONTHS_BACK = 12;

    private RegularBills() {}

    /**
     * The expenses that should be there by now but are not, oldest first.
     *
     * @param known ids of all entries, and of the deleted ones: an expense that someone deleted
     *     must not come back
     */
    public static List<Entry> due(
            Collection<RegularBill> bills, Set<UUID> known, LocalDate today, Instant now) {
        YearMonth thisMonth = YearMonth.from(today);
        List<Entry> due = new ArrayList<>();
        for (RegularBill bill : bills) {
            YearMonth oldest = thisMonth.minusMonths(MONTHS_BACK - 1L);
            YearMonth month = bill.first().isBefore(oldest) ? oldest : bill.first();
            for (; !bill.dayIn(month).isAfter(today); month = month.plusMonths(1)) {
                addUnknown(bill.entryFor(month, now), known, due);
            }
        }
        due.sort(Comparator.comparing(Entry::day));
        return due;
    }

    /** The expenses that will still be added this month, after today. */
    public static List<Entry> stillToCome(
            Collection<RegularBill> bills, Set<UUID> known, LocalDate today, Instant now) {
        YearMonth thisMonth = YearMonth.from(today);
        List<Entry> coming = new ArrayList<>();
        for (RegularBill bill : bills) {
            if (!bill.first().isAfter(thisMonth) && bill.dayIn(thisMonth).isAfter(today)) {
                addUnknown(bill.entryFor(thisMonth, now), known, coming);
            }
        }
        coming.sort(Comparator.comparing(Entry::day));
        return coming;
    }

    private static void addUnknown(Entry entry, Set<UUID> known, List<Entry> list) {
        if (!known.contains(entry.id())) {
            list.add(entry);
        }
    }
}
