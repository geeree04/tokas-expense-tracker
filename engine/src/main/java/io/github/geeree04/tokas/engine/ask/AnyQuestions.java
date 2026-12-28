package io.github.geeree04.tokas.engine.ask;

import io.github.geeree04.tokas.engine.text.PlainWords;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads a question by the rules, and lets an AI model say it in simpler words when that does not
 * work. The simpler words go through the same strict rules, so a model that talks nonsense leads
 * to "I don't know" and not to a wrong amount.
 */
public final class AnyQuestions {

    /** A model likes to drop these, and then the question means something else. */
    private static final Pattern TOO_EASY_TO_LOSE =
            Pattern.compile(
                    "\\b(?:not|no|never|except|excluding|without|besides|minus|than|versus|vs"
                            + "|compared?|will|would|should|could|can|next|tomorrow|before|after"
                            + "|between|until|why|and|or|only|don t|didn t|sauf|sans|pas|jamais"
                            + "|pourquoi|avant|apres|entre|et|ou|demain|pa|san|kifer|avan|apre"
                            + "|ant|who|whose|where|price|worth|cheapest|smallest|lowest|least"
                            + "|(?:which|what) (?:day|week|month|year))\\b");

    /** Something about a time, in words that the rules do not know. */
    private static final Pattern NAMES_A_TIME =
            Pattern.compile(
                    "\\b(?:days?|weeks?|months?|years?|lately|recently|since|jours?|semaines?"
                            + "|mois|ans?|annees?|zour|semenn|mwa|lane)\\b");

    private static final int LONGEST = 200;

    private final PlainQuestions plain;
    private final Rephraser rephraser;

    public AnyQuestions(PlainQuestions plain, Rephraser rephraser) {
        this.plain = plain;
        this.rephraser = rephraser;
    }

    /** Can take some seconds when there is a model. */
    public Optional<Question> read(String text, LocalDate today) {
        Optional<Question> question = plain.read(text, today);
        String words = PlainWords.text(text);
        if (question.isPresent()
                || words.isEmpty()
                || words.length() > LONGEST
                || TOO_EASY_TO_LOSE.matcher(words).find()) {
            return question;
        }
        return rephraser
                .inSimpleWords(text.strip())
                .filter(simple -> hasTheSameNumbers(simple, text))
                .flatMap(simple -> plain.read(simple, today))
                .filter(read -> inventsNothing(read, text, today))
                .filter(read -> read.words().containsAll(plain.knownThings(text, today)))
                .filter(read -> hasTheSameTime(read, text, today));
    }

    /** "The last 3 months" cannot come from a question without a 3. */
    private static boolean hasTheSameNumbers(String simple, String text) {
        return numbers(text).containsAll(numbers(simple));
    }

    private static Set<String> numbers(String text) {
        Set<String> numbers = new HashSet<>(PlainWords.of(text));
        numbers.removeIf(word -> !Character.isDigit(word.charAt(0)));
        return numbers;
    }

    private boolean inventsNothing(Question read, String text, LocalDate today) {
        if (read.category() != null
                && !PlainQuestions.isNamed(read.category(), text, today)) {
            return false;
        }
        if (read.paidWith() != null && !PlainQuestions.isNamed(read.paidWith(), text)) {
            return false;
        }
        Set<String> asked = PlainWords.of(text);
        return read.words().stream().allMatch(word -> asked.contains(word) || plain.knows(word));
    }

    /** A time that the rules can read themselves has to stay, and none may appear from nowhere. */
    private static boolean hasTheSameTime(Question read, String text, LocalDate today) {
        String words = PlainWords.text(text);
        PeriodWords.Found asked = PeriodWords.find(words, today);
        if (asked != null) {
            return Objects.equals(asked.from(), read.from()) && asked.to().equals(read.to());
        }
        boolean isUsual =
                read.from() == null
                        || (read.from().equals(today.withDayOfMonth(1)) && read.to().equals(today));
        return isUsual || NAMES_A_TIME.matcher(words).find();
    }
}
