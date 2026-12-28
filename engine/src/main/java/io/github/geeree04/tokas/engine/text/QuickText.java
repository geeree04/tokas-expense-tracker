package io.github.geeree04.tokas.engine.text;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Understands a short line such as {@code bus 40} or {@code taxi 350 juice yesterday}. It knows
 * common English, French and Creole words, and numbers in words, because they are spoken.
 *
 * <p>It only reports what it is sure of. Anything else stays empty for the person to fill in; an
 * amount in particular is never guessed.
 *
 * @param amount empty when there is no number, or when it is unclear which number is the amount
 * @param kind empty when the words do not say so; a category always means an expense
 * @param note the words without the amount, the way of paying and the day
 */
public record QuickText(
        Optional<Money> amount,
        Optional<EntryKind> kind,
        Optional<Category> category,
        Optional<PaidWith> paidWith,
        Optional<LocalDate> day,
        String note) {

    private static final Pattern NUMBER =
            Pattern.compile(
                    "(?<![\\p{L}\\d.,])((?:rs\\.?|₹)\\s*)?(" + AmountText.SHAPE + ")"
                            + "(\\s*(?:rs|rupees|rupee|roupies|roupie|roupi)\\b)?(?![\\p{L}\\d]|[.,]\\d)",
                    Pattern.CASE_INSENSITIVE);

    /** "12 rupees 50" at the end, or "12 rupees 50 cents" anywhere. */
    private static final Pattern CENTS =
            Pattern.compile(
                    "(?<![\\d.,])(\\d+)(\\s*(?:rupees?|roupies?|roupi))(?:\\s+(?:and|et))?"
                            + "\\s+(\\d{2})(?:\\s+(?:cents?|sous?)\\b|\\s*$)",
                    Pattern.CASE_INSENSITIVE);

    /** "12 rupees 50 bread" can be 12 or 12.50, so it is asked. */
    private static final Pattern MAYBE_CENTS =
            Pattern.compile(
                    "\\d\\s*(?:rupees?|roupies?|roupi)(?:\\s+(?:and|et))?\\s+\\d{2}(?!\\d)",
                    Pattern.CASE_INSENSITIVE);

    /** "Rs 1 500": a space between thousands, but only where "Rs" says that it is one amount. */
    private static final Pattern SPACED =
            Pattern.compile(
                    "((?:rs\\.?|₹)\\s*)(\\d{1,3}(?:[ \\u00a0\\u202f]\\d{3})+)(?![\\p{L}\\d])"
                            + "|(?<![\\p{L}\\d.,])(\\d{1,3}(?:[ \\u00a0\\u202f]\\d{3})+)"
                            + "(?=\\s*(?:rs|rupees?|roupies?|roupi)\\b)",
                    Pattern.CASE_INSENSITIVE);

    /** "40k" is 40,000. */
    private static final Pattern THOUSANDS =
            Pattern.compile(
                    "(?<![\\p{L}\\d.,])(\\d{1,3})(?:[.,](\\d))?k(?![\\p{L}\\d])",
                    Pattern.CASE_INSENSITIVE);

    private static final Map<EntryKind, List<String>> KINDS =
            Map.of(
                    EntryKind.INCOME,
                    List.of("salary", "salaire", "saler", "bonus", "refund", "lapey"),
                    EntryKind.FROM_SAVINGS,
                    List.of("from savings", "out of savings"),
                    EntryKind.TO_SAVINGS,
                    List.of("savings", "saving", "saved", "epargne"));

    private static final Map<Category, List<String>> CATEGORIES =
            Map.of(
                    Category.FOOD,
                    List.of(
                            "food", "lunch", "dinner", "breakfast", "groceries", "grocery",
                            "supermarket", "supermarche", "bread", "pain", "dipin", "manze",
                            "manger", "dejeuner", "diner", "dholl puri", "dal puri", "roti",
                            "farata", "mine frite", "minn frir", "boulette", "boulet", "briani",
                            "samoussa", "gato pima", "gateau piment", "coffee", "cafe", "tea",
                            "vegetables", "legim", "legumes", "fruit", "fruits", "snack", "pizza",
                            "burger", "boutik", "laboutik"),
                    Category.BILLS,
                    List.of(
                            "bill", "bills", "electricity", "electricite", "kouran", "ceb",
                            "water", "cwa", "internet", "wifi", "phone", "telephone", "rent",
                            "loyer", "insurance", "assurance", "loan", "gas", "gaz"),
                    Category.TRANSPORT,
                    List.of(
                            "bus", "bis", "taxi", "metro", "petrol", "essence", "lesans", "diesel",
                            "fuel", "parking", "transport"),
                    Category.SHOPPING,
                    List.of(
                            "shopping", "clothes", "linz", "vetements", "shoes", "soulie",
                            "chaussures", "shirt", "dress", "gift", "kado", "cadeau"),
                    Category.GOING_OUT,
                    List.of(
                            "cinema", "sinema", "movie", "movies", "restaurant", "restoran", "bar",
                            "party", "concert", "going out", "sorti", "sortie"));

    private static final Map<PaidWith, List<String>> PAID_WITH =
            Map.of(
                    PaidWith.CASH, List.of("cash", "kass", "especes"),
                    PaidWith.JUICE, List.of("juice", "by juice"),
                    PaidWith.CARD, List.of("card", "kart", "carte"),
                    PaidWith.BANK, List.of("bank transfer", "transfer", "virement"));

    private static final Map<Integer, List<String>> DAYS_AGO =
            Map.of(
                    0, List.of("today", "zordi", "aujourd'hui"),
                    1, List.of("yesterday", "yer", "hier"));

    /** Little words that are left over once the amount or the way of paying is taken out. */
    private static final Pattern LOOSE_ENDS =
            Pattern.compile("^(?:for|pour|pou|by|with|in|par|en|,|-|:|\\s)+$", Pattern.CASE_INSENSITIVE);

    /** What stays of "50/- taxi" and "bus: 40" next to the words. */
    private static final String EDGES = "^[\\s,.:;/=-]+|[\\s,.:;/=-]+$";

    /** Every word that means something here, so that a speech reader can listen for them. */
    public static List<String> knownWords() {
        return Stream.of(KINDS, CATEGORIES, PAID_WITH, DAYS_AGO)
                .flatMap(known -> known.values().stream())
                .flatMap(List::stream)
                .sorted()
                .collect(Collectors.toList());
    }

    /**
     * The one of several guesses about spoken words that makes most sense. They come with the most
     * likely one first.
     */
    public static String best(List<String> heard, LocalDate today) {
        List<String> withAmount =
                heard.stream()
                        .filter(text -> read(text, today).amount().isPresent())
                        .collect(Collectors.toList());
        return withAmount.stream()
                .filter(text -> read(text, today).kind().isPresent())
                .findFirst()
                .orElseGet(
                        () ->
                                withAmount.isEmpty()
                                        ? heard.stream().findFirst().orElse("")
                                        : withAmount.get(0));
    }

    public static QuickText read(String written, LocalDate today) {
        String text = CENTS.matcher(NumberWords.toDigits(written)).replaceAll("$1.$3$2");
        text = replace(SPACED, text, QuickText::together);
        text = replace(THOUSANDS, text, QuickText::inFull);
        List<Found> amounts = amounts(text);
        Optional<Found> amount = amounts.size() == 1 ? Optional.of(amounts.get(0)) : Optional.empty();
        String words = plain(text);

        Optional<Match<PaidWith>> paidWith = find(PAID_WITH, words);
        Optional<Match<Integer>> daysAgo = find(DAYS_AGO, words);
        Optional<EntryKind> kind = find(KINDS, words).map(Match::meaning);
        Optional<Category> category =
                kind.isPresent() ? Optional.empty() : find(CATEGORIES, words).map(Match::meaning);

        List<int[]> remove = new ArrayList<>();
        amount.ifPresent(found -> remove.add(new int[] {found.start(), found.end()}));
        // "Juice 40" is a drink; only after the amount is it a way of paying.
        boolean paidWithIsClear =
                paidWith.isPresent() && amount.isPresent()
                        && paidWith.get().start() >= amount.get().end();
        if (paidWithIsClear) {
            remove.add(new int[] {paidWith.get().start(), paidWith.get().end()});
        }
        daysAgo.ifPresent(found -> remove.add(new int[] {found.start(), found.end()}));

        return new QuickText(
                amount.flatMap(found -> AmountText.read(found.text())),
                category.isPresent() ? Optional.of(EntryKind.EXPENSE) : kind,
                category,
                paidWithIsClear ? Optional.of(paidWith.get().meaning()) : Optional.empty(),
                daysAgo.map(found -> today.minusDays(found.meaning())),
                without(text, remove));
    }

    /** Matcher can do this by itself only from Android 14. */
    private static String replace(
            Pattern pattern, String text, Function<MatchResult, String> replacement) {
        StringBuilder replaced = new StringBuilder();
        int from = 0;
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            replaced.append(text, from, matcher.start()).append(replacement.apply(matcher));
            from = matcher.end();
        }
        return replaced.append(text.substring(from)).toString();
    }

    private static String together(MatchResult found) {
        String before = found.group(1) == null ? "" : found.group(1);
        String amount = found.group(2) == null ? found.group(3) : found.group(2);
        return before + amount.replaceAll("\\D", "");
    }

    private static String inFull(MatchResult found) {
        return found.group(1) + (found.group(2) == null ? "0" : found.group(2)) + "00";
    }

    /** The numbers that can be the amount. One with "Rs" next to it beats all others. */
    private static List<Found> amounts(String text) {
        List<Found> all = new ArrayList<>();
        List<Found> marked = new ArrayList<>();
        if (MAYBE_CENTS.matcher(text).find()) {
            return all;
        }
        Matcher numbers = NUMBER.matcher(text);
        while (numbers.find()) {
            Found found = new Found(numbers.group(2), numbers.start(), numbers.end());
            all.add(found);
            if (numbers.group(1) != null || numbers.group(3) != null) {
                marked.add(found);
            }
        }
        return marked.isEmpty() ? all : marked;
    }

    /** The meaning of the longest known word or phrase; the first one when they are as long. */
    private static <T> Optional<Match<T>> find(Map<T, List<String>> known, String words) {
        Match<T> best = null;
        for (Map.Entry<T, List<String>> each : known.entrySet()) {
            for (String phrase : each.getValue()) {
                int start = indexOfWord(words, phrase);
                if (start < 0) {
                    continue;
                }
                Match<T> match = new Match<>(each.getKey(), start, start + phrase.length());
                if (best == null
                        || match.length() > best.length()
                        || (match.length() == best.length() && match.start() < best.start())) {
                    best = match;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static int indexOfWord(String words, String phrase) {
        int start = words.indexOf(phrase);
        while (start >= 0) {
            int end = start + phrase.length();
            boolean begins = start == 0 || !Character.isLetterOrDigit(words.charAt(start - 1));
            boolean ends = end == words.length() || !Character.isLetterOrDigit(words.charAt(end));
            if (begins && ends) {
                return start;
            }
            start = words.indexOf(phrase, start + 1);
        }
        return -1;
    }

    /** Small letters without accents. Every character keeps its place. */
    static String plain(String text) {
        StringBuilder plain = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            String letter = Normalizer.normalize(text.substring(i, i + 1), Normalizer.Form.NFD);
            plain.append(letter.isEmpty() ? ' ' : letter.charAt(0));
        }
        String small = plain.toString().toLowerCase(Locale.ROOT);
        return small.length() == text.length() ? small : plain.toString();
    }

    private static String without(String text, List<int[]> parts) {
        parts.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<String> kept = new ArrayList<>();
        int from = 0;
        for (int[] part : parts) {
            if (part[0] >= from) {
                kept.add(text.substring(from, part[0]));
                from = part[1];
            }
        }
        kept.add(text.substring(from));
        String note =
                String.join(
                        " ",
                        kept.stream()
                                .map(String::strip)
                                .filter(piece -> !piece.isEmpty())
                                .filter(piece -> !LOOSE_ENDS.matcher(piece).matches())
                                .collect(Collectors.toList()));
        return note.replaceAll("\\s+", " ").replaceAll(EDGES, "").strip();
    }

    private record Found(String text, int start, int end) {}

    private record Match<T>(T meaning, int start, int end) {
        int length() {
            return end - start;
        }
    }
}
