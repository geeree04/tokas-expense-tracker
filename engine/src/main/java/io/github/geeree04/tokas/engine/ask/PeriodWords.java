package io.github.geeree04.tokas.engine.ask;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Finds the time a question is about, such as "last month" or "since March". */
final class PeriodWords {

    /**
     * @param from {@code null} for ever
     * @param rest the text without the words about the time
     */
    record Found(LocalDate from, LocalDate to, String rest) {}

    private record Days(LocalDate from, LocalDate to) {}

    private record Rule(Pattern words, BiFunction<Matcher, LocalDate, Days> days) {}

    /**
     * English, French and Creole, by the number of the month. Without the Creole "me" and "out",
     * which are found in "tell me" and "going out" too.
     */
    private static final List<List<String>> MONTHS =
            List.of(
                    List.of("january", "jan", "janvier", "zanvie"),
                    List.of("february", "feb", "fevrier", "fevriye"),
                    List.of("march", "mar", "mars"),
                    List.of("april", "apr", "avril"),
                    List.of("may", "mai"),
                    List.of("june", "jun", "juin", "zin"),
                    List.of("july", "jul", "juillet", "zilye"),
                    List.of("august", "aug", "aout"),
                    List.of("september", "sep", "sept", "septembre", "septam"),
                    List.of("october", "oct", "octobre", "oktob"),
                    List.of("november", "nov", "novembre", "novam"),
                    List.of("december", "dec", "decembre", "desam"));

    /** "How much may I spend" is not about May. */
    static final String MONTH =
            "("
                    + MONTHS.stream()
                            .flatMap(List::stream)
                            .sorted((a, b) -> b.length() - a.length())
                            .collect(Collectors.joining("|"))
                    + ")(?<!\\bmay(?= (?:i|we)\\b))";

    private static final Map<String, Integer> NUMBERS =
            Map.of(
                    "two", 2, "three", 3, "four", 4, "five", 5, "six", 6, "deux", 2, "trois", 3,
                    "de", 2, "trwa", 3, "twelve", 12);
    private static final String NUMBER =
            "(\\d{1,3}|" + String.join("|", NUMBERS.keySet()) + ")";

    private static final List<Rule> RULES =
            List.of(
                    rule("today|zordi|aujourd hui", (m, today) -> new Days(today, today)),
                    rule(
                            "yesterday|yer|hier",
                            (m, today) -> new Days(today.minusDays(1), today.minusDays(1))),
                    rule(
                            "(?:in |during |over |dans |pendant )?(?:the |les )?"
                                    + "(?:last|past|previous) " + NUMBER + " days?"
                                    + "|(?:les )?" + NUMBER + " derniers jours",
                            (m, today) -> new Days(today.minusDays(number(m) - 1), today)),
                    rule(
                            "(?:in |during |over |dans |pendant )?(?:the |les )?"
                                    + "(?:last|past|previous) " + NUMBER + " months?"
                                    + "|(?:les )?" + NUMBER + " derniers mois",
                            (m, today) ->
                                    new Days(
                                            YearMonth.from(today).minusMonths(number(m) - 1)
                                                    .atDay(1),
                                            today)),
                    rule(
                            "(?:this|cette|sa) (?:week|semaine|semenn)(?: la)?",
                            (m, today) -> new Days(monday(today), today)),
                    rule(
                            "(?:last|previous) week|(?:la )?semaine (?:derniere|passee)"
                                    + "|semenn dernie",
                            (m, today) ->
                                    new Days(monday(today).minusDays(7), monday(today).minusDays(1))),
                    rule(
                            "(?:so far )?(?:this|ce|sa) (?:month|mois|mwa)(?: ci| la)?(?: so far)?",
                            (m, today) -> new Days(today.withDayOfMonth(1), today)),
                    rule(
                            "(?:the )?(?:last|previous) month|(?:le )?mois (?:dernier|passe)"
                                    + "|mwa dernie",
                            (m, today) -> month(YearMonth.from(today).minusMonths(1), today)),
                    rule(
                            "(?:so far )?(?:this|cette|sa) (?:year|annee|lane)(?: la)?(?: so far)?",
                            (m, today) -> new Days(today.withDayOfYear(1), today)),
                    rule(
                            "(?:last|previous) year|(?:l )?annee (?:derniere|passee)|lane dernie",
                            (m, today) -> year(today.getYear() - 1, today)),
                    rule(
                            "(?:since|depuis|depi) (?:the start of |le debut de )?" + MONTH
                                    + "(?: (20\\d\\d))?",
                            (m, today) -> new Days(monthOf(m, today).atDay(1), today)),
                    rule(
                            "(?:(?:in|during|for|en|pendant|dan) )?(?:(?:the )?month of )?" + MONTH
                                    + "(?: (20\\d\\d))?",
                            (m, today) -> month(monthOf(m, today), today)),
                    rule(
                            "(?:in|during|en|dan) (20\\d\\d)",
                            (m, today) -> year(Integer.parseInt(m.group(1)), today)),
                    rule(
                            "ever|in total|all time|altogether|so far|until now|en tout"
                                    + "|jusqu a maintenant",
                            (m, today) -> new Days(null, today)));

    private static final Pattern NO_TIME = Pattern.compile("\\b0+ (?:days?|months?|dernier)");

    private PeriodWords() {}

    /**
     * @param text small letters, with one space between words
     * @return {@code null} when no time is named, or one that is unclear or still to come
     */
    static Found find(String text, LocalDate today) {
        for (Rule rule : RULES) {
            Matcher matcher = rule.words().matcher(text);
            if (matcher.find()) {
                if (NO_TIME.matcher(matcher.group()).find()) {
                    return null;
                }
                Days days = rule.days().apply(matcher, today);
                if (days.from() != null && days.from().isAfter(days.to())) {
                    return null;
                }
                String rest = text.substring(0, matcher.start()) + " " + text.substring(matcher.end());
                return new Found(days.from(), days.to(), rest.replaceAll("\\s+", " ").strip());
            }
        }
        return null;
    }

    private static Rule rule(String words, BiFunction<Matcher, LocalDate, Days> days) {
        return new Rule(Pattern.compile("\\b(?:" + words + ")\\b"), days);
    }

    private static int number(Matcher matcher) {
        String text = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
        int number = NUMBERS.containsKey(text) ? NUMBERS.get(text) : Integer.parseInt(text);
        return Math.max(1, number);
    }

    private static LocalDate monday(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** Without a year it is the last one that has begun. */
    private static YearMonth monthOf(Matcher matcher, LocalDate today) {
        int number = 1;
        while (!MONTHS.get(number - 1).contains(matcher.group(1))) {
            number++;
        }
        if (matcher.group(2) != null) {
            return YearMonth.of(Integer.parseInt(matcher.group(2)), number);
        }
        YearMonth month = YearMonth.of(today.getYear(), number);
        return month.isAfter(YearMonth.from(today)) ? month.minusYears(1) : month;
    }

    private static Days month(YearMonth month, LocalDate today) {
        return until(month.atDay(1), month.atEndOfMonth(), today);
    }

    private static Days year(int year, LocalDate today) {
        return until(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), today);
    }

    private static Days until(LocalDate from, LocalDate to, LocalDate today) {
        return new Days(from, to.isAfter(today) ? today : to);
    }
}
