package io.github.geeree04.tokas.engine.receipt;

import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.text.AmountText;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds amounts, days and words in a row of text. */
final class RowText {

    static final String MONEY = "\\d{1,3}(?:[, ]\\d{3})+(?:[.,]\\d{2})?|\\d+(?:[.,]\\d{1,2})?";
    private static final Pattern AMOUNT_AT_END =
            Pattern.compile("(?:^|[\\s:=])(?:rs\\.?|mur)?\\s*(" + MONEY + ")\\s*(?:rs|mur)?$");

    private static final Pattern DAY_FIRST =
            Pattern.compile("(?<!\\d)(\\d{1,2})([/.-])(\\d{1,2})\\2(\\d{4}|\\d{2})(?!\\d)");
    private static final Pattern YEAR_FIRST =
            Pattern.compile("(?<!\\d)(\\d{4})[/.-](\\d{1,2})[/.-](\\d{1,2})(?!\\d)");
    private static final Pattern MONTH_IN_LETTERS =
            Pattern.compile("(?<!\\d)(\\d{1,2})[ -]([a-z]{3})[a-z]*[ ,-]+(\\d{4}|\\d{2})(?!\\d)");
    static final List<String> MONTHS =
            List.of(
                    "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov",
                    "dec");

    static final Pattern TIME = Pattern.compile("(?<!\\d)([01]?\\d|2[0-3]):[0-5]\\d");

    private static final int DAYS_BACK = 366;

    private static final Pattern REFERENCE =
            Pattern.compile(
                    "(?<![a-z])(?:ref|reference|transaction|receipt|confirmation)"
                            + "(?:\\s*(?:id|no|nr|number|code|ref|reference))*[ .:#]+"
                            + "([a-z0-9-]*\\d[a-z0-9-]*)(?![/.:\\w])");
    private static final int SHORTEST_REFERENCE = 5;
    private static final Pattern DATE = Pattern.compile("\\d{1,4}-\\d{1,2}-\\d{1,4}");

    /** The whole number or nothing: "Rs 1,2?5" is not one rupee. */
    private static final String NUMBER_ENDS = "(?=[.,;)]?(?:\\s|$))(?!\\s\\d)";
    private static final Pattern WITH_CURRENCY =
            Pattern.compile(
                    "(?<![a-z])(?:rs\\.?|mur)\\s*(" + MONEY + ")" + NUMBER_ENDS
                            + "|(?<![^\\s:(])(?<![^a-z:.]\\s)(" + MONEY
                            + ")\\s*(?:rs|mur)(?![a-z])");

    static final Pattern NOT_THE_AMOUNT =
            words("balance", "solde", "fees?", "charges?", "frais", "limit", "cashback", "points?");

    private RowText() {}

    static Optional<Money> amountIn(String row) {
        Matcher matcher = AMOUNT_AT_END.matcher(row);
        return matcher.find()
                ? AmountText.read(matcher.group(1).replace(" ", ""))
                : Optional.empty();
    }

    static Optional<Money> onlyAmount(String row) {
        boolean nothingElse = row.matches("(?:rs\\.?|mur)?\\s*(?:" + MONEY + ")");
        return nothingElse ? amountIn(row) : Optional.empty();
    }

    static Optional<LocalDate> day(List<String> rows, LocalDate today) {
        // A "best before" lies in the future, and an old date is more likely read wrong.
        return days(rows).stream()
                .filter(day -> !day.isAfter(today) && day.isAfter(today.minusDays(DAYS_BACK)))
                .findFirst();
    }

    static List<LocalDate> days(List<String> rows) {
        List<LocalDate> days = new ArrayList<>();
        for (String row : rows) {
            for (Matcher m = YEAR_FIRST.matcher(row); m.find(); ) {
                add(days, m.group(1), number(m.group(2)), m.group(3));
            }
            for (Matcher m = DAY_FIRST.matcher(row); m.find(); ) {
                add(days, m.group(4), number(m.group(3)), m.group(1));
            }
            for (Matcher m = MONTH_IN_LETTERS.matcher(row); m.find(); ) {
                add(days, m.group(3), MONTHS.indexOf(m.group(2)) + 1, m.group(1));
            }
        }
        return days;
    }

    private static void add(List<LocalDate> days, String year, int month, String day) {
        try {
            int fullYear = year.length() == 2 ? 2000 + number(year) : number(year);
            days.add(LocalDate.of(fullYear, month, number(day)));
        } catch (DateTimeException e) {
            // Not a date after all, for example 45/13/26.
        }
    }

    private static int number(String digits) {
        return Integer.parseInt(digits);
    }

    static Pattern words(String... phrases) {
        return Pattern.compile("(?<![a-z])(?:" + String.join("|", phrases) + ")(?![a-z])");
    }

    /** The spaces that keep "Rs 350" on one line look like others, but "\\s" does not find them. */
    static String usualSpaces(String text) {
        return text.replaceAll("[\\u00a0\\u2007\\u202f]", " ");
    }

    /** Small letters without accents, and one space between words. */
    static String plain(String row) {
        return Normalizer.normalize(usualSpaces(row), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .strip();
    }

    /** All amounts next to "Rs" or "MUR". */
    static Set<Money> withCurrency(String row) {
        Set<Money> found = new LinkedHashSet<>();
        for (Matcher m = WITH_CURRENCY.matcher(row); m.find(); ) {
            String text = m.group(1) != null ? m.group(1) : m.group(2);
            AmountText.read(text.replace(" ", "")).ifPresent(found::add);
        }
        return found;
    }

    /** Banks write "CORNER SHOP". */
    static String asNote(String name) {
        boolean shouted = !name.isEmpty() && name.equals(name.toUpperCase(Locale.ROOT));
        String tidy =
                shouted ? name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT) : name;
        return tidy.substring(0, Math.min(tidy.length(), Entry.LONGEST_NOTE)).strip();
    }

    static Optional<String> reference(List<String> rows) {
        for (String row : rows) {
            for (Matcher m = REFERENCE.matcher(row); m.find(); ) {
                String code = m.group(1);
                if (code.length() >= SHORTEST_REFERENCE && !DATE.matcher(code).matches()) {
                    return Optional.of(code);
                }
            }
        }
        return Optional.empty();
    }
}
