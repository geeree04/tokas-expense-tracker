package io.github.geeree04.tokas.engine;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The list of months, for looking back. */
public final class Months {

    private Months() {}

    /**
     * Every month from the first entry to the current month, newest first. Months without
     * entries are included, so there are no holes in the list. Months after the current one
     * appear only if they hold an entry.
     */
    public static List<MonthSummary> all(Collection<Entry> entries, YearMonth current) {
        Map<YearMonth, List<Entry>> byMonth = new HashMap<>();
        YearMonth first = current;
        YearMonth last = current;
        for (Entry entry : entries) {
            YearMonth month = YearMonth.from(entry.day());
            byMonth.computeIfAbsent(month, unused -> new ArrayList<>()).add(entry);
            first = month.isBefore(first) ? month : first;
            last = month.isAfter(last) ? month : last;
        }

        List<MonthSummary> months = new ArrayList<>();
        for (YearMonth month = last; !month.isBefore(first); month = month.minusMonths(1)) {
            List<Entry> found = byMonth.getOrDefault(month, List.of());
            if (month.isAfter(current) && found.isEmpty()) {
                continue;
            }
            months.add(MonthSummary.of(month, found));
        }
        return List.copyOf(months);
    }
}
