package io.github.geeree04.tokas.model;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Turns words into the numbers that the model was trained with. {@code training/train.py} does
 * exactly the same, and a test compares the two.
 */
final class Words {

    static final int BUCKETS = 8192;
    private static final int SHORTEST = 2;
    private static final int LONGEST = 5;

    private Words() {}

    /** Counts the pieces of 2 to 5 letters of each word, so a misspelt word still looks familiar. */
    static float[] features(String text) {
        float[] counts = new float[BUCKETS];
        for (String word : plain(text).split(" ")) {
            if (word.isEmpty()) {
                continue;
            }
            String marked = "<" + word + ">";
            counts[bucket(marked, 0, marked.length())]++;
            for (int size = SHORTEST; size <= LONGEST; size++) {
                for (int start = 0; start + size <= marked.length(); start++) {
                    counts[bucket(marked, start, start + size)]++;
                }
            }
        }
        double squares = 0;
        for (float count : counts) {
            squares += count * count;
        }
        if (squares > 0) {
            float length = (float) Math.sqrt(squares);
            for (int i = 0; i < counts.length; i++) {
                counts[i] /= length;
            }
        }
        return counts;
    }

    static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z]+", " ")
                .strip();
    }

    /** FNV-1a. */
    private static int bucket(String word, int from, int to) {
        int value = 0x811C9DC5;
        for (int i = from; i < to; i++) {
            value = (value ^ word.charAt(i)) * 0x01000193;
        }
        return Integer.remainderUnsigned(value, BUCKETS);
    }
}
