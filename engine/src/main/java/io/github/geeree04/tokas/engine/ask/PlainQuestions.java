package io.github.geeree04.tokas.engine.ask;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.text.PlainWords;
import io.github.geeree04.tokas.engine.text.QuickText;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the usual questions with a list of rules, without any AI, so it also works on a phone. It
 * has to understand every word. With one word left over it gives up, because "food" and "not food"
 * differ by one word only.
 */
public final class PlainQuestions {

    /** Tried in this order; the first that is found counts. */
    private static final List<Map.Entry<Question.Measure, Pattern>> MEASURES =
            List.of(
                    measure(
                            Question.Measure.A_MONTH,
                            "(?:how much |what )?(?:do i |i )?(?:usually |normally )?"
                                    + "(?:spend |spent )?(?:on )?(?:average|usually|normally)"
                                    + "(?: (?:a|per|each|every) month)?"
                                    + "|(?:how much )?(?:do i spend )?(?:a|per|each|every) month"
                                    + "|(?:combien )?(?:je depense )?(?:en moyenne)?(?: )?par mois"),
                    measure(
                            Question.Measure.HOW_OFTEN,
                            "how often|how many times|number of|combien de fois|komie fwa"
                                    + "|konbien fwa"),
                    measure(
                            Question.Measure.LARGEST,
                            "(?:what (?:was|is|s) )?(?:my |the |mon |la |ma )?"
                                    + "(?:largest|biggest|highest|most expensive|plus grosse"
                                    + "|plus grande|pli gro)"
                                    + "(?: (?:expense|payment|purchase|thing|one|depense|depans))?"),
                    measure(
                            Question.Measure.LATEST,
                            "when (?:did i last|was (?:my |the )?last)"
                                    + "|(?:what (?:was|is|s) )?(?:my |the )?(?:last|latest)"
                                    + " (?:expense|payment|purchase)|when last"),
                    measure(
                            Question.Measure.LEFT,
                            "(?:can i )?(?:still )?(?:have )?(?:got )?left(?: over)?(?: to spend)?"),
                    measure(
                            Question.Measure.KEPT,
                            "(?:how much )?(?:did i |have i |do i |i )?(?:keep|kept)"),
                    measure(
                            Question.Measure.SAVED,
                            "(?:did i |have i |i )?(?:save|saved|put aside|put into savings)"
                                    + "|savings|epargne|(?:mo finn )?met de kote"),
                    measure(
                            Question.Measure.MONEY_IN,
                            "(?:did i |have i |i )?(?:earn|earned|get paid|receive|received)"
                                    + "|money in|came in|my income|income|gagne"),
                    measure(
                            Question.Measure.SPENT,
                            "spend|spent|spending|pay|paid|expenses|cost|costs|depense"
                                    + "|depenses|depanse|depans|paye"));

    /** The names of the categories. Other words, such as "bus", are looked for in the notes. */
    private static final Map<Category, Pattern> CATEGORIES =
            Map.of(
                    Category.FOOD, whole("food|eating|nourriture|manze|manger"),
                    Category.BILLS, whole("bills|bill|factures|facture|bil"),
                    Category.TRANSPORT, whole("transport|travel|transportation"),
                    Category.SHOPPING, whole("shopping"),
                    Category.GOING_OUT, whole("going out|sorties|sorti"),
                    Category.OTHER, whole("other things|other stuff"));

    private static final Map<PaidWith, Pattern> PAID_WITH =
            Map.of(
                    PaidWith.CASH, whole("(?:in |with |by |en |an )?(?:cash|especes|kass)"),
                    PaidWith.JUICE, whole("(?:with|by|via|using|through|par|avec|par|ar) juice"),
                    PaidWith.CARD,
                    whole("(?:with |by |using |par |avec |ar )(?:my |the |a )?(?:card|carte|kart)"),
                    PaidWith.BANK,
                    whole("(?:by|with|from|par) (?:the |my )?(?:bank transfer|bank|virement)"));

    private static final Pattern SHOPS = whole("shops?|stores?|magasins?|magazins?");
    private static final Pattern CASH = whole("cash|coins|notes|wallet|especes|liquide|kass");
    private static final Pattern JUICE = whole("juice");
    private static final Pattern CARD = whole("cards?|cartes?|kart");
    private static final Pattern BANK = whole("bank|transfers?|virements?|labank|banque");

    private static final Set<String> LITTLE =
            Set.of(
                    "how", "much", "many", "what", "whats", "did", "do", "have", "has", "had",
                    "was", "is", "were", "are", "i", "my", "me", "the", "a", "an", "of", "s", "ve",
                    "money", "rupees", "rs", "total", "tell", "show", "please", "all", "it",
                    "combien", "ai", "j", "je", "est", "ce", "que", "mes", "mon", "ma", "la", "le",
                    "les", "l", "de", "du", "d", "des", "komie", "konbien", "komye", "mo", "finn",
                    "inn", "kas", "larzan", "argent", "time", "times", "go", "went", "buy",
                    "bought", "take", "took", "use", "used", "get", "got");

    private static final Pattern A_MONTH = whole("(?:a|per|each|every) month|par mois");

    /** What comes after these is what the money was for, also when it was never written down. */
    private static final Set<String> BEFORE_A_THING =
            Set.of("on", "for", "at", "to", "in", "pour", "en", "chez", "dans", "pou", "lor", "dan");

    /**
     * These change what is asked, so a question with one of them is not about a thing called that.
     * A day or month is here because it was not understood as a time.
     */
    private static final Pattern CHANGES_THE_QUESTION =
            whole(
                    "and|or|but|not|no|except|without|besides|everything|anything|nothing|else"
                            + "|other|more|less|than|before|after|between|until|every|each|only"
                            + "|next|will|should|et|ou|sauf|sans|pas|plus|moins|avant|apres"
                            + "|entre|chaque|prochain|prochaine|ek|san|pa|avan|"
                            + "mondays?|tuesdays?|wednesdays?|thursdays?|fridays?|saturdays?"
                            + "|sundays?|weekends?|weekdays?|mornings?|evenings?|nights?|days?"
                            + "|weeks?|months?|years?|tomorrow|\\d+(?:st|nd|rd|th)?|may|" + PeriodWords.MONTH);

    private static final int MOST_WORDS = 3;

    private final Set<String> known = new HashSet<>();

    /** @param entries only their notes are used, to know which words mean something here */
    public PlainQuestions(Collection<Entry> entries) {
        entries.forEach(entry -> known.addAll(PlainWords.of(entry.note())));
    }

    public Optional<Question> read(String written, LocalDate today) {
        String text = PlainWords.text(written);
        PeriodWords.Found time = PeriodWords.find(text, today);
        String rest = time == null ? text : time.rest();

        Question.Measure measure = null;
        for (Map.Entry<Question.Measure, Pattern> each : MEASURES) {
            Matcher matcher = each.getValue().matcher(rest);
            if (matcher.find() && !matcher.group().isBlank()) {
                measure = each.getKey();
                rest = without(rest, matcher);
                break;
            }
        }
        if (measure == null && isOnlyAThing(rest)) {
            measure = Question.Measure.SPENT;
        }
        if (measure == null) {
            return Optional.empty();
        }
        // "How often did I pay" and "average spending" say twice that it is about expenses.
        if (measure != Question.Measure.SPENT && isAboutExpenses(measure)) {
            rest = MEASURES.get(MEASURES.size() - 1).getValue().matcher(rest).replaceAll(" ");
        }
        if (measure == Question.Measure.A_MONTH) {
            rest = A_MONTH.matcher(rest).replaceAll(" ");
        }
        PaidWith paidWith = null;
        Category category = null;
        if (isAboutExpenses(measure)) {
            for (Map.Entry<PaidWith, Pattern> each : PAID_WITH.entrySet()) {
                Matcher matcher = each.getValue().matcher(rest);
                if (matcher.find()) {
                    paidWith = each.getKey();
                    rest = without(rest, matcher);
                    break;
                }
            }
            for (Map.Entry<Category, Pattern> each : CATEGORIES.entrySet()) {
                Matcher matcher = each.getValue().matcher(rest);
                if (matcher.find()) {
                    category = each.getKey();
                    rest = without(rest, matcher);
                    break;
                }
            }
        }
        Optional<List<String>> words = things(rest);
        if (words.isEmpty()) {
            return Optional.empty();
        }
        // The largest or latest one is meant of all, and the rest of the current month.
        boolean ever =
                measure == Question.Measure.LATEST || measure == Question.Measure.A_MONTH;
        LocalDate from =
                time != null ? time.from() : ever ? null : today.withDayOfMonth(1);
        LocalDate to = time != null ? time.to() : today;
        try {
            return Optional.of(new Question(measure, category, paidWith, words.get(), from, to));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Whether this word is in a note. */
    boolean knows(String word) {
        return known.contains(word);
    }

    /** The words of this question that are in notes, such as "taxi". They say what it is about. */
    Set<String> knownThings(String written, LocalDate today) {
        String text = PlainWords.text(written);
        PeriodWords.Found time = PeriodWords.find(text, today);
        String rest = time == null ? text : time.rest();
        for (Pattern category : CATEGORIES.values()) {
            rest = category.matcher(rest).replaceAll(" ");
        }
        Set<String> things = PlainWords.of(rest);
        things.removeAll(LITTLE);
        things.removeAll(BEFORE_A_THING);
        things.retainAll(known);
        return things;
    }

    /** Whether a question names this category, or something that belongs to it. */
    static boolean isNamed(Category category, String written, LocalDate today) {
        String text = PlainWords.text(written);
        return CATEGORIES.get(category).matcher(text).find()
                || QuickText.read(written, today).category().filter(category::equals).isPresent()
                || (category == Category.SHOPPING && SHOPS.matcher(text).find());
    }

    /** Whether a question names this way of paying, in any words. */
    static boolean isNamed(PaidWith paidWith, String written) {
        return (switch (paidWith) {
                    case CASH -> CASH;
                    case JUICE -> JUICE;
                    case CARD -> CARD;
                    case BANK -> BANK;
                })
                .matcher(PlainWords.text(written))
                .find();
    }

    /** "Food last month" and "how much on taxis" can only be about spending. */
    private boolean isOnlyAThing(String rest) {
        String things = rest.replaceAll("^how much (?:on|for) ", "");
        Set<String> words = PlainWords.of(things);
        return !words.isEmpty()
                && (CATEGORIES.values().stream().anyMatch(name -> name.matcher(things).matches())
                        || known.containsAll(words) && words.stream().noneMatch(LITTLE::contains));
    }

    /** Empty when there is a word that nobody understands. */
    private Optional<List<String>> things(String rest) {
        if (CHANGES_THE_QUESTION.matcher(rest).find()) {
            return Optional.empty();
        }
        List<String> things = new ArrayList<>();
        boolean named = false;
        for (String word : rest.split(" ")) {
            if (BEFORE_A_THING.contains(word)) {
                named = true;
            } else if (!word.isEmpty() && !LITTLE.contains(word)) {
                String one = PlainWords.one(word);
                if (!named && !known.contains(one)) {
                    return Optional.empty();
                }
                things.add(one);
            }
        }
        return things.size() > MOST_WORDS ? Optional.empty() : Optional.of(things);
    }

    private static boolean isAboutExpenses(Question.Measure measure) {
        return measure != Question.Measure.MONEY_IN
                && measure != Question.Measure.SAVED
                && measure != Question.Measure.KEPT
                && measure != Question.Measure.LEFT;
    }

    private static String without(String text, Matcher found) {
        String rest = text.substring(0, found.start()) + " " + text.substring(found.end());
        return rest.replaceAll("\\s+", " ").strip();
    }

    private static Map.Entry<Question.Measure, Pattern> measure(
            Question.Measure measure, String words) {
        return Map.entry(measure, whole(words));
    }

    private static Pattern whole(String words) {
        return Pattern.compile("\\b(?:" + words + ")\\b");
    }
}
