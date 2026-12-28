package io.github.geeree04.tokas.engine.inbox;

import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.RegularBill;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds the entry that a draft may be about, so that one payment is not counted twice. The same
 * payment can come from Juice, from a notification and from the bank statement.
 */
public final class Matcher {

    /** A bank can write a payment down two days later. */
    private static final int DAYS = 2;

    /** Bills are often paid some days before or after their day. */
    private static final int DAYS_FOR_BILLS = 7;

    /** An electricity bill is not the same every month. A quarter more or less is still likely. */
    private static final int PART_OF_BILL = 4;

    private static final Pattern NOT_LETTERS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final int SHORTEST_WORD = 3;

    private final Collection<Entry> entries;
    private final Collection<RegularBill> bills;
    private final Set<UUID> known;
    private final Map<UUID, Set<Source>> seenBy;

    /**
     * @param known ids of all entries, and of the deleted ones
     * @param seenBy which sources have already reported an entry. A source reports a payment
     *     once, so two bus tickets on one statement are two payments.
     */
    public Matcher(
            Collection<Entry> entries,
            Collection<RegularBill> bills,
            Set<UUID> known,
            Map<UUID, Set<Source>> seenBy) {
        this.entries = entries;
        this.bills = bills;
        this.known = known;
        this.seenBy = seenBy;
    }

    /** The most likely entry. Nothing is found without an amount, because that has to be asked. */
    public Optional<Match> find(Draft draft) {
        if (draft.amount() == null) {
            return Optional.empty();
        }
        Comparator<Match> closest =
                Comparator.<Match>comparingLong(match -> daysApart(match.entry(), draft.day()))
                        // The same id every time when two are equally close.
                        .thenComparing(match -> match.entry().id());
        Map<UUID, Entry> expected = expected(draft.day());
        Optional<Match> same =
                entries.stream()
                        .filter(entry -> !expected.containsKey(entry.id()))
                        .filter(entry -> !seenBy(entry.id()).contains(draft.source()))
                        .filter(entry -> isSamePayment(entry, draft))
                        .map(entry -> new Match(entry, false))
                        .min(closest);
        if (same.isPresent() || draft.kind() != EntryKind.EXPENSE) {
            return same;
        }
        return expected.values().stream()
                .filter(entry -> isLikelyBill(entry, draft))
                .map(entry -> new Match(entry, true))
                .min(closest);
    }

    /**
     * An entry that the app read by itself and that may be the payment someone now writes down by
     * hand. Two that are both written by hand are not compared: that is rarely an accident.
     */
    public static Optional<Entry> alreadyRead(
            Collection<Entry> entries, Set<UUID> read, EntryKind kind, Money amount, LocalDate day) {
        return entries.stream()
                .filter(entry -> read.contains(entry.id()))
                .filter(entry -> entry.kind() == kind && entry.amount().equals(amount))
                .filter(entry -> daysApart(entry, day) <= DAYS)
                .min(
                        Comparator.<Entry>comparingLong(entry -> daysApart(entry, day))
                                .thenComparing(Entry::id));
    }

    /** Bills around this day for which no real payment has been seen, added already or not. */
    private Map<UUID, Entry> expected(LocalDate day) {
        Map<UUID, Entry> saved = new HashMap<>();
        entries.forEach(entry -> saved.put(entry.id(), entry));
        Map<UUID, Entry> expected = new HashMap<>();
        for (RegularBill bill : bills) {
            for (int months = -1; months <= 1; months++) {
                YearMonth month = YearMonth.from(day).plusMonths(months);
                Entry entry = bill.entryFor(month, Instant.EPOCH);
                boolean stillToCome = !known.contains(entry.id()) && !month.isBefore(bill.first());
                if (saved.containsKey(entry.id()) && seenBy(entry.id()).isEmpty()) {
                    expected.put(entry.id(), saved.get(entry.id()));
                } else if (stillToCome) {
                    expected.put(entry.id(), entry);
                }
            }
        }
        return expected;
    }

    private Set<Source> seenBy(UUID id) {
        return seenBy.getOrDefault(id, Set.of());
    }

    private static boolean isSamePayment(Entry entry, Draft draft) {
        return entry.kind() == draft.kind()
                && entry.amount().equals(draft.amount())
                && daysApart(entry, draft.day()) <= DAYS;
    }

    private static boolean isLikelyBill(Entry bill, Draft draft) {
        if (daysApart(bill, draft.day()) > DAYS_FOR_BILLS) {
            return false;
        }
        long difference = Math.abs(bill.amount().cents() - draft.amount().cents());
        boolean similar =
                bill.category() == draft.category()
                        && difference <= bill.amount().cents() / PART_OF_BILL;
        return difference == 0 || similar || shareAWord(bill.note(), draft.note());
    }

    private static long daysApart(Entry entry, LocalDate day) {
        return Math.abs(ChronoUnit.DAYS.between(entry.day(), day));
    }

    private static boolean shareAWord(String one, String other) {
        Set<String> words = words(one);
        words.retainAll(words(other));
        return !words.isEmpty();
    }

    private static Set<String> words(String text) {
        return NOT_LETTERS
                .splitAsStream(text.toLowerCase(Locale.ROOT))
                .filter(word -> word.length() >= SHORTEST_WORD)
                .collect(Collectors.toCollection(HashSet::new));
    }
}
