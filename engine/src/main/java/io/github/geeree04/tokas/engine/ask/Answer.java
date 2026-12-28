package io.github.geeree04.tokas.engine.ask;

import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The exact answer to a {@link Question}, always worked out from the entries themselves.
 *
 * @param isKnown false when there is nothing to answer from. That is not the same as Rs 0.
 * @param entries what it was worked out from, newest first
 */
public record Answer(Question question, boolean isKnown, Money amount, List<Entry> entries) {

    private static final Comparator<Entry> NEWEST_FIRST =
            Comparator.comparing(Entry::day)
                    .thenComparing(Entry::changedAt)
                    .thenComparing(Entry::id)
                    .reversed();

    public static Answer to(Question question, Collection<Entry> all) {
        List<Entry> found =
                all.stream()
                        .filter(question::isAbout)
                        .sorted(NEWEST_FIRST)
                        .collect(Collectors.toList());
        switch (question.measure()) {
            case LARGEST -> {
                return found.stream()
                        .max(Comparator.comparing(Entry::amount).thenComparing(Entry::day))
                        .map(entry -> new Answer(question, true, entry.amount(), List.of(entry)))
                        .orElseGet(() -> unknown(question));
            }
            case LATEST -> {
                return found.stream()
                        .findFirst()
                        .map(entry -> new Answer(question, true, entry.amount(), List.of(entry)))
                        .orElseGet(() -> unknown(question));
            }
            default -> {
                if (!canBeKnown(question, all)) {
                    return unknown(question);
                }
            }
        }
        Money sum =
                found.stream()
                        .map(entry -> signed(entry, question.measure()))
                        .reduce(Money.ZERO, Money::plus);
        if (question.measure() == Question.Measure.A_MONTH) {
            long months = months(question, all);
            sum = new Money(Math.round((double) sum.cents() / months));
        }
        return new Answer(question, true, sum, found);
    }

    /**
     * "Nothing spent on taxis" is only true when taxis are written down at all, and "Rs 0 in March"
     * only when March is.
     */
    private static boolean canBeKnown(Question question, Collection<Entry> all) {
        boolean hasTime = all.stream().anyMatch(question::isInTime);
        Question ever =
                new Question(
                        question.measure(), question.category(), question.paidWith(),
                        question.words(), null, question.to());
        boolean hasWords = question.words().isEmpty() || all.stream().anyMatch(ever::isAbout);
        return hasTime && hasWords;
    }

    /** From the first month that has entries, so that months before the app do not count as zero. */
    private static long months(Question question, Collection<Entry> all) {
        YearMonth first =
                all.stream()
                        .filter(question::isInTime)
                        .map(entry -> YearMonth.from(entry.day()))
                        .min(Comparator.naturalOrder())
                        .orElseThrow();
        return ChronoUnit.MONTHS.between(first, YearMonth.from(question.to())) + 1;
    }

    private static Money signed(Entry entry, Question.Measure measure) {
        boolean comesIn =
                switch (measure) {
                    case SAVED -> entry.kind() == EntryKind.TO_SAVINGS;
                    case KEPT -> entry.kind() == EntryKind.INCOME;
                    case LEFT ->
                            entry.kind() == EntryKind.INCOME
                                    || entry.kind() == EntryKind.FROM_SAVINGS;
                    default -> true;
                };
        return comesIn ? entry.amount() : Money.ZERO.minus(entry.amount());
    }

    private static Answer unknown(Question question) {
        return new Answer(question, false, Money.ZERO, List.of());
    }
}
