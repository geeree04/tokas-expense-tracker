package io.github.geeree04.tokas.engine;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Finds what someone pays again and again, such as the bus, so that one tap can fill it in. */
public final class Usual {

    /** Long enough for a weekly habit, short enough to forget an old price. */
    private static final int DAYS = 60;

    private static final int AT_LEAST = 2;

    private Usual() {}

    /**
     * The expenses that came back at least twice lately, most frequent first. For each, the newest
     * entry is given.
     */
    public static List<Entry> of(Collection<Entry> entries, LocalDate today, int limit) {
        Map<Same, List<Entry>> groups = new LinkedHashMap<>();
        for (Entry entry : entries) {
            boolean lately =
                    entry.day().isAfter(today.minusDays(DAYS)) && !entry.day().isAfter(today);
            if (lately && entry.kind() == EntryKind.EXPENSE) {
                groups.computeIfAbsent(Same.as(entry), same -> new ArrayList<>()).add(entry);
            }
        }
        Comparator<Entry> byDay = Comparator.comparing(Entry::day).thenComparing(Entry::changedAt);
        return groups.values().stream()
                .filter(group -> group.size() >= AT_LEAST)
                .sorted(
                        Comparator.<List<Entry>>comparingInt(List::size)
                                .thenComparing(group -> group.stream().max(byDay).orElseThrow(), byDay)
                                .reversed())
                .limit(limit)
                .map(group -> group.stream().max(byDay).orElseThrow())
                .collect(Collectors.toList());
    }

    /** What makes two expenses the same habit. "Bus" and "bus" are the same. */
    private record Same(Money amount, Category category, PaidWith paidWith, String note) {
        static Same as(Entry entry) {
            return new Same(
                    entry.amount(),
                    entry.category(),
                    entry.paidWith(),
                    entry.note().strip().toLowerCase(Locale.ROOT));
        }
    }
}
