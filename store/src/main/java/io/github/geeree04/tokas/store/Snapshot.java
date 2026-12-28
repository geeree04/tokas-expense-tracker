package io.github.geeree04.tokas.store;

import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.RegularBill;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BinaryOperator;
import java.util.function.Function;

/**
 * Everything that all devices of one person should agree on. What belongs to one device stays out:
 * its lock, the apps whose notifications it reads, and the drafts that still wait there.
 *
 * <p>Two snapshots can always be merged, and the result does not depend on who merges, in which
 * order, or how often. So devices that were offline end up the same once each has seen the others.
 */
public record Snapshot(
        Map<UUID, Entry> entries,
        Map<UUID, Instant> deletedEntries,
        Map<UUID, RegularBill> bills,
        Map<UUID, Instant> deletedBills,
        Map<String, Setting> settings,
        Map<UUID, Answer> answers,
        Map<UUID, Set<Source>> seenBy) {

    public static final Snapshot EMPTY =
            new Snapshot(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());

    /** @param value empty when it was taken away */
    public record Setting(String value, Instant changedAt) {}

    /**
     * What someone decided about a draft.
     *
     * @param open it was put back, so it may wait again
     */
    public record Answer(boolean open, Instant at) {}

    public Snapshot {
        entries = Map.copyOf(entries);
        deletedEntries = Map.copyOf(deletedEntries);
        bills = Map.copyOf(bills);
        deletedBills = Map.copyOf(deletedBills);
        settings = Map.copyOf(settings);
        answers = Map.copyOf(answers);
        seenBy = Map.copyOf(seenBy);
    }

    /** The newest change wins, and deleting is a change too. */
    public Snapshot mergedWith(Snapshot other) {
        Map<UUID, Instant> goneEntries =
                union(deletedEntries, other.deletedEntries, Snapshot::later);
        Map<UUID, Instant> goneBills = union(deletedBills, other.deletedBills, Snapshot::later);
        Map<UUID, Entry> liveEntries =
                union(entries, other.entries, newest(Entry::changedAt));
        Map<UUID, RegularBill> liveBills =
                union(bills, other.bills, newest(RegularBill::changedAt));
        settle(liveEntries, goneEntries, Entry::changedAt);
        settle(liveBills, goneBills, RegularBill::changedAt);
        return new Snapshot(
                liveEntries,
                goneEntries,
                liveBills,
                goneBills,
                union(settings, other.settings, newest(Setting::changedAt)),
                union(answers, other.answers, newest(Answer::at)),
                union(seenBy, other.seenBy, Snapshot::both));
    }

    /** Each id is either there or deleted. When both happened at the same time, it is deleted. */
    private static <T> void settle(
            Map<UUID, T> live, Map<UUID, Instant> gone, Function<T, Instant> changedAt) {
        for (UUID id : new HashSet<>(gone.keySet())) {
            T value = live.get(id);
            if (value != null && changedAt.apply(value).isAfter(gone.get(id))) {
                gone.remove(id);
            } else {
                live.remove(id);
            }
        }
    }

    private static <K, V> Map<K, V> union(Map<K, V> one, Map<K, V> two, BinaryOperator<V> choose) {
        Map<K, V> all = new HashMap<>(one);
        two.forEach((key, value) -> all.merge(key, value, choose));
        return all;
    }

    private static Instant later(Instant one, Instant two) {
        return one.isAfter(two) ? one : two;
    }

    private static Set<Source> both(Set<Source> one, Set<Source> two) {
        Set<Source> all = EnumSet.noneOf(Source.class);
        all.addAll(one);
        all.addAll(two);
        return all;
    }

    /** With the same time, every device has to choose the same one, no matter which. */
    private static <T> BinaryOperator<T> newest(Function<T, Instant> changedAt) {
        return (one, two) -> {
            int order = changedAt.apply(one).compareTo(changedAt.apply(two));
            if (order == 0) {
                order = Objects.toString(one).compareTo(Objects.toString(two));
            }
            return order >= 0 ? one : two;
        };
    }
}
