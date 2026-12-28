package io.github.geeree04.tokas.engine.text;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Words without accents, capitals and the "s" of several things, so that they can be compared. */
public final class PlainWords {

    private static final Pattern BETWEEN = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final int SHORTEST_WITH_S = 4;

    private PlainWords() {}

    /** All words in small letters and without accents, with one space between them. */
    public static String text(String text) {
        return BETWEEN.matcher(QuickText.plain(text)).replaceAll(" ").strip();
    }

    /** In the order of the text. */
    public static Set<String> of(String text) {
        Set<String> words = new LinkedHashSet<>();
        for (String word : BETWEEN.split(QuickText.plain(text))) {
            if (!word.isEmpty()) {
                words.add(one(word));
            }
        }
        return words;
    }

    /** "taxis" is "taxi", but "bus" stays "bus" and "dress" stays "dress". */
    public static String one(String word) {
        boolean several =
                word.length() > SHORTEST_WITH_S && word.endsWith("s") && !word.endsWith("ss");
        return several ? word.substring(0, word.length() - 1) : word;
    }
}
