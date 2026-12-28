package io.github.geeree04.tokas.engine.guess;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.text.QuickText;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Finds out what a payment was for. What the person chose before for the same words comes first,
 * so one correction is enough. Then comes the list of known words, and the model last.
 */
public final class Categories {

    private final Map<String, Category> chosen = new HashMap<>();
    private final CategoryModel model;

    public Categories(Collection<Entry> entries, CategoryModel model) {
        this.model = model;
        entries.stream()
                .filter(entry -> entry.kind() == EntryKind.EXPENSE)
                .sorted(Comparator.comparing(Entry::changedAt))
                // The last choice replaces the ones before it.
                .forEach(entry -> chosen.put(letters(entry.note()), entry.category()));
        chosen.remove("");
    }

    public Optional<Category> of(String text, LocalDate today) {
        Category before = chosen.get(letters(text));
        if (before != null) {
            return Optional.of(before);
        }
        return QuickText.read(text, today).category().or(() -> model.guess(text));
    }

    /** The same draft, with a category if its words say enough. */
    public Draft fill(Draft draft) {
        if (draft.kind() != EntryKind.EXPENSE || draft.note().isEmpty()) {
            return draft;
        }
        Category before = chosen.get(letters(draft.note()));
        if (before == null && draft.category() != null) {
            return draft;
        }
        return new Draft(
                draft.id(),
                draft.source(),
                draft.kind(),
                draft.amount(),
                draft.day(),
                before != null ? before : of(draft.note(), draft.day()).orElse(null),
                draft.paidWith(),
                draft.note(),
                draft.foundAt());
    }

    /** "Corner Shop 12" and "corner shop" are the same shop. */
    private static String letters(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}]+", " ")
                .strip();
    }
}
