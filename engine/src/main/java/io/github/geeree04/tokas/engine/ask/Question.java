package io.github.geeree04.tokas.engine.ask;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.text.PlainWords;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * A question about money, once it is understood. It says exactly what to add up, so whoever reads
 * the words, a list of rules or an AI model, never does the sum.
 *
 * @param category only expenses of this category, or {@code null}
 * @param paidWith only what was paid this way, or {@code null}
 * @param words only entries whose note has all of these
 * @param from the first day, or {@code null} for everything that was ever written down
 * @param to the last day
 */
public record Question(
        Measure measure,
        Category category,
        PaidWith paidWith,
        List<String> words,
        LocalDate from,
        LocalDate to) {

    public enum Measure {
        SPENT,
        MONEY_IN,
        /** Put into savings, less what was taken out. */
        SAVED,
        /** What was not spent of the money that came in. */
        KEPT,
        /** What is neither spent nor saved, as on the home screen. */
        LEFT,
        HOW_OFTEN,
        LARGEST,
        LATEST,
        /** The spending of a month, on average. */
        A_MONTH
    }

    public Question {
        words = List.copyOf(words);
        if (to == null || (from != null && from.isAfter(to))) {
            throw new IllegalArgumentException("The days are the wrong way round");
        }
        boolean aboutExpenses =
                measure != Measure.MONEY_IN
                        && measure != Measure.SAVED
                        && measure != Measure.KEPT
                        && measure != Measure.LEFT;
        if (!aboutExpenses && (category != null || paidWith != null)) {
            throw new IllegalArgumentException("Only expenses have a category");
        }
        if ((measure == Measure.KEPT || measure == Measure.LEFT) && !words.isEmpty()) {
            throw new IllegalArgumentException("What is kept is not about one thing");
        }
    }

    boolean isAbout(Entry entry) {
        return isInTime(entry) && hasRightKind(entry) && hasDetails(entry);
    }

    boolean isInTime(Entry entry) {
        return (from == null || !entry.day().isBefore(from)) && !entry.day().isAfter(to);
    }

    private boolean hasRightKind(Entry entry) {
        return switch (measure) {
            case MONEY_IN -> entry.kind() == EntryKind.INCOME;
            case SAVED ->
                    entry.kind() == EntryKind.TO_SAVINGS || entry.kind() == EntryKind.FROM_SAVINGS;
            case LEFT -> entry.kind() != EntryKind.TO_CASH;
            case KEPT -> entry.kind() == EntryKind.INCOME || entry.kind() == EntryKind.EXPENSE;
            default -> entry.kind() == EntryKind.EXPENSE;
        };
    }

    private boolean hasDetails(Entry entry) {
        if (category != null && entry.category() != category) {
            return false;
        }
        if (paidWith != null && entry.paidWith() != paidWith) {
            return false;
        }
        Set<String> note = PlainWords.of(entry.note());
        return note.containsAll(words);
    }
}
