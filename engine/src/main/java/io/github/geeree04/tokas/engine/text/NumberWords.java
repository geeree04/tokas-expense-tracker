package io.github.geeree04.tokas.engine.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns numbers in words into digits, in English and French: "fifty rupees bus" becomes
 * "50 rupees bus". Numbers are spoken like that, and some phones write them down like that.
 */
final class NumberWords {

    private static final Map<String, Integer> SMALL =
            Map.ofEntries(
                    Map.entry("zero", 0), Map.entry("one", 1), Map.entry("two", 2),
                    Map.entry("three", 3), Map.entry("four", 4), Map.entry("five", 5),
                    Map.entry("six", 6), Map.entry("seven", 7), Map.entry("eight", 8),
                    Map.entry("nine", 9), Map.entry("ten", 10), Map.entry("eleven", 11),
                    Map.entry("twelve", 12), Map.entry("thirteen", 13), Map.entry("fourteen", 14),
                    Map.entry("fifteen", 15), Map.entry("sixteen", 16),
                    Map.entry("seventeen", 17), Map.entry("eighteen", 18),
                    Map.entry("nineteen", 19), Map.entry("un", 1), Map.entry("une", 1),
                    Map.entry("deux", 2), Map.entry("trois", 3), Map.entry("quatre", 4),
                    Map.entry("cinq", 5), Map.entry("sept", 7), Map.entry("huit", 8),
                    Map.entry("neuf", 9), Map.entry("dix", 10), Map.entry("onze", 11),
                    Map.entry("douze", 12), Map.entry("treize", 13), Map.entry("quatorze", 14),
                    Map.entry("quinze", 15), Map.entry("seize", 16));

    private static final Map<String, Integer> TENS =
            Map.ofEntries(
                    Map.entry("twenty", 20), Map.entry("thirty", 30), Map.entry("forty", 40),
                    Map.entry("fifty", 50), Map.entry("sixty", 60), Map.entry("seventy", 70),
                    Map.entry("eighty", 80), Map.entry("ninety", 90), Map.entry("vingt", 20),
                    Map.entry("vingts", 20), Map.entry("trente", 30), Map.entry("quarante", 40),
                    Map.entry("cinquante", 50), Map.entry("soixante", 60),
                    Map.entry("septante", 70), Map.entry("octante", 80),
                    Map.entry("huitante", 80), Map.entry("nonante", 90));

    private static final String BARE_HUNDRED = "cent";
    private static final Set<String> HUNDRED = Set.of("hundred", "cent", "cents");
    private static final Set<String> THOUSAND = Set.of("thousand", "mille");
    private static final Set<String> ONE_AFTER_ET = Set.of("un", "une", "onze");

    private static final Pattern WORD = Pattern.compile("\\p{L}+");
    private static final Pattern BETWEEN = Pattern.compile("[ \\-]+");
    private static final Pattern RUPEES_NEXT =
            Pattern.compile("^\\s*(?:rs|rupees?|roupies?|roupi)\\b", Pattern.CASE_INSENSITIVE);

    /** Smaller ones are also other words: "un" is "a", and "neuf" is "new". */
    private static final int SMALLEST_ALONE = 10;

    private final List<Word> words;

    private NumberWords(List<Word> words) {
        this.words = words;
    }

    /**
     * The text with digits. Nothing changes when there are digits already, because
     * "un sandwich 60" costs 60.
     */
    static String toDigits(String text) {
        if (text.chars().anyMatch(Character::isDigit)) {
            return text;
        }
        List<Word> words = new ArrayList<>();
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            int before = words.isEmpty() ? 0 : words.get(words.size() - 1).end();
            boolean follows = BETWEEN.matcher(text.substring(before, matcher.start())).matches();
            words.add(
                    new Word(
                            QuickText.plain(matcher.group()), matcher.start(), matcher.end(),
                            follows));
        }
        return new NumberWords(words).replaceIn(text);
    }

    private String replaceIn(String text) {
        StringBuilder result = new StringBuilder();
        int from = 0;
        for (int i = 0; i < words.size(); ) {
            Part number = number(i);
            if (number == null) {
                i++;
                continue;
            }
            int end = words.get(number.next() - 1).end();
            boolean rupees = RUPEES_NEXT.matcher(text.substring(end)).find();
            if (number.value() >= SMALLEST_ALONE || rupees) {
                result.append(text, from, words.get(i).start()).append(number.value());
                from = end;
            }
            i = number.next();
        }
        return result.append(text.substring(from)).toString();
    }

    /** Such as "two thousand three hundred and five" or "mille deux cents". */
    private Part number(int i) {
        Part first = isAt(i, THOUSAND) ? new Part(1, i) : belowThousand(i);
        if (first == null || !isNext(first.next(), first.next() == i, THOUSAND)) {
            return first;
        }
        return plus(first.value() * 1000, first.next() + 1, true);
    }

    private Part belowThousand(int i) {
        if (i < words.size()
                && (words.get(i).text().equals("hundred")
                        || words.get(i).text().equals(BARE_HUNDRED))) {
            return plus(100, i + 1, false);
        }
        Part first = belowHundred(i);
        boolean hundreds =
                first != null
                        && first.value() > 0
                        && first.value() < 20
                        && isNext(first.next(), false, HUNDRED);
        return hundreds ? plus(first.value() * 100, first.next() + 1, false) : first;
    }

    /** Adds what follows, if anything does. */
    private Part plus(int value, int next, boolean hundredsToo) {
        int from = isNext(next, false, Set.of("and")) ? next + 1 : next;
        Part more = null;
        if (from < words.size() && words.get(from).follows()) {
            more = hundredsToo ? belowThousand(from) : belowHundred(from);
        }
        return more == null ? new Part(value, next) : new Part(value + more.value(), more.next());
    }

    private Part belowHundred(int i) {
        if (i >= words.size()) {
            return null;
        }
        String word = words.get(i).text();
        if (word.equals("quatre") && isNext(i + 1, false, Set.of("vingt", "vingts"))) {
            return withOnes(80, i + 2, 19);
        }
        if (TENS.containsKey(word)) {
            // "Soixante-dix" is 70 and "soixante-quinze" is 75.
            return withOnes(TENS.get(word), i + 1, word.equals("soixante") ? 19 : 9);
        }
        if (word.equals("dix")) {
            Part more = small(i + 1);
            return more != null && more.value() >= 7 && more.value() <= 9
                    ? new Part(10 + more.value(), more.next())
                    : new Part(10, i + 1);
        }
        return SMALL.containsKey(word) ? new Part(SMALL.get(word), i + 1) : null;
    }

    private Part withOnes(int tens, int next, int largest) {
        boolean et = isNext(next, false, Set.of("et")) && isNext(next + 1, false, ONE_AFTER_ET);
        Part ones = small(et ? next + 1 : next);
        return ones != null && ones.value() >= 1 && ones.value() <= largest
                ? new Part(tens + ones.value(), ones.next())
                : new Part(tens, next);
    }

    /** One to nineteen, right after another number word. */
    private Part small(int i) {
        if (i >= words.size() || !words.get(i).follows()) {
            return null;
        }
        String word = words.get(i).text();
        return word.equals("dix") || SMALL.containsKey(word) ? belowHundred(i) : null;
    }

    private boolean isAt(int i, Set<String> known) {
        return i < words.size() && known.contains(words.get(i).text());
    }

    private boolean isNext(int i, boolean isFirst, Set<String> known) {
        return isAt(i, known) && (isFirst || words.get(i).follows());
    }

    /** @param follows whether only a space or a hyphen stands before it */
    private record Word(String text, int start, int end, boolean follows) {}

    /** @param next the place of the first word after it */
    private record Part(int value, int next) {}
}
