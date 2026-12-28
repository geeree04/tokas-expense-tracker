package io.github.geeree04.tokas.engine.receipt;

import static io.github.geeree04.tokas.engine.receipt.RowText.onlyAmount;
import static io.github.geeree04.tokas.engine.receipt.RowText.words;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import io.github.geeree04.tokas.engine.text.AmountText;
import io.github.geeree04.tokas.engine.text.QuickText;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What a confirmation of the payment app Juice says, as a PDF, a screenshot or text. It looks for
 * words and not for places, because the app may change its layout.
 *
 * <p>Who was paid can be a person. So only the name of a shop and the words that the payer wrote
 * are kept, never the name, phone or account number of someone else.
 *
 * @param amount empty when it is not clear; the app asks then
 * @param day empty when no believable date is on it
 * @param note may be empty
 * @param reference the same for a PDF and a screenshot of the same payment
 */
public record JuicePayment(
        Optional<Money> amount, Optional<LocalDate> day, String note, String reference) {

    private static final Pattern JUICE = words("juice", "mcb");
    private static final Pattern PAID =
            words(
                    "successful", "successfully", "confirmation", "confirmed", "completed",
                    "you paid", "you have paid", "you sent", "you have sent", "you transferred",
                    "you have transferred", "payment done", "transfer done", "reussi", "reussie",
                    "effectue", "effectuee");

    /** Not paid, not yet paid, or money that came in. */
    private static final Pattern NOT_PAID =
            words(
                    "failed", "unsuccessful", "not successful", "not completed", "declined",
                    "rejected", "pending", "cancelled", "canceled", "expired", "insufficient",
                    "scheduled", "request sent", "payment request", "money request",
                    "you received", "you have received", "received from", "echoue", "echouee",
                    "refuse", "refusee", "annule", "annulee", "en attente", "vous avez recu");

    private static final Pattern AMOUNT =
            words(
                    "amount", "amount paid", "you paid", "you have paid", "you sent",
                    "you have sent", "you transferred", "you have transferred", "total", "montant",
                    "vous avez paye");
    private static final Pattern PAYING =
            words(
                    "paid", "payment", "sent", "transfer", "transferred", "paye", "paiement",
                    "envoye");
    private static final Pattern NOT_THE_AMOUNT =
            words("balance", "solde", "fees?", "charges?", "frais", "limit", "cashback", "points?");

    private static final String LABEL_END =
            "(?:\\s*(?:name|nom))?\\s*:?\\s+(?!(?:id|code|no|number)\\b)";
    private static final String SHOP_WORDS = "merchant|shop|store|biller|commercant|magasin";
    private static final String OWN_WORDS =
            "description|remarks?|note|message|reason|purpose|motif|libelle";
    private static final Pattern SHOP = Pattern.compile("^(?:" + SHOP_WORDS + ")" + LABEL_END);
    private static final Pattern OWN = Pattern.compile("^(?:" + OWN_WORDS + ")" + LABEL_END);

    private static final Pattern ANOTHER_LABEL =
            Pattern.compile(
                    ":|\\b(?:amount|montant|date|time|reference|ref|to|from|beneficiary|recipient"
                            + "|account|mobile|fees?|balance|juice|" + SHOP_WORDS + "|" + OWN_WORDS
                            + ")\\b");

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
                    "(?<![a-z])(?:rs\\.?|mur)\\s*(" + RowText.MONEY + ")" + NUMBER_ENDS
                            + "|(?<![^\\s:(])(?<![^a-z:.]\\s)(" + RowText.MONEY
                            + ")\\s*(?:rs|mur)(?![a-z])");

    private static final Pattern LONG_NUMBER = Pattern.compile("\\+?\\d(?:[ -]?\\d){4,}");
    private static final int LONGEST_NOTE = 40;

    /** Empty when this is not the confirmation of a Juice payment that went through. */
    public static Optional<JuicePayment> read(Collection<TextLine> lines, LocalDate today) {
        List<String> original =
                Rows.of(lines).stream()
                        .map(row -> row.replaceAll("\\s+", " ").strip())
                        .filter(row -> !row.isEmpty())
                        .collect(Collectors.toList());
        List<String> rows = original.stream().map(RowText::plain).collect(Collectors.toList());
        if (!isIn(JUICE, rows) || !isIn(PAID, rows) || isIn(NOT_PAID, rows)) {
            return Optional.empty();
        }
        Set<Money> amounts = amounts(rows);
        Optional<String> code = reference(rows);
        if (amounts.isEmpty() && code.isEmpty()) {
            // Such as an advertisement for paying with Juice.
            return Optional.empty();
        }
        Optional<Money> amount =
                amounts.size() == 1 ? amounts.stream().findFirst() : Optional.empty();
        String note = after(SHOP, original, rows).or(() -> after(OWN, original, rows)).orElse("");
        return Optional.of(
                new JuicePayment(
                        amount,
                        RowText.day(rows, today),
                        note,
                        code.orElse(String.join("\n", rows))));
    }

    public Draft toDraft(LocalDate today, Instant now) {
        Optional<Category> category = QuickText.read(note, today).category();
        return new Draft(
                Draft.idFor(Source.JUICE, reference),
                Source.JUICE,
                EntryKind.EXPENSE,
                amount.orElse(null),
                day.orElse(today),
                category.orElse(null),
                PaidWith.JUICE,
                note,
                now);
    }

    /**
     * The ones after a label such as "Amount". Only without such a label, an amount that stands
     * alone or in a sentence about paying. So a balance never takes the place of a faded amount.
     */
    private static Set<Money> amounts(List<String> rows) {
        Set<Money> labelled = new LinkedHashSet<>();
        Set<Money> others = new LinkedHashSet<>();
        boolean hasLabel = false;
        for (int i = 0; i < rows.size(); i++) {
            String row = rows.get(i);
            if (NOT_THE_AMOUNT.matcher(row).find()) {
                continue;
            }
            Set<Money> inRow = withCurrency(row);
            if (PAYING.matcher(row).find()) {
                others.addAll(inRow);
            } else {
                onlyAmount(row).ifPresent(others::add);
            }
            if (AMOUNT.matcher(row).find()) {
                hasLabel = true;
                labelled.addAll(inRow);
                if (inRow.isEmpty()) {
                    onlyAmount(row.replaceFirst("^[a-z :]+", "")).ifPresent(labelled::add);
                }
                if (!row.matches(".*\\d.*") && i + 1 < rows.size()) {
                    onlyAmount(rows.get(i + 1)).ifPresent(labelled::add);
                }
            }
        }
        return hasLabel ? labelled : others;
    }

    private static Set<Money> withCurrency(String row) {
        Set<Money> found = new LinkedHashSet<>();
        for (Matcher m = WITH_CURRENCY.matcher(row); m.find(); ) {
            String text = m.group(1) != null ? m.group(1) : m.group(2);
            AmountText.read(text.replace(" ", "")).ifPresent(found::add);
        }
        return found;
    }

    private static Optional<String> reference(List<String> rows) {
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

    /** What stands after a label, or on the row below it. */
    private static Optional<String> after(Pattern label, List<String> original, List<String> rows) {
        for (int i = 0; i < rows.size(); i++) {
            Matcher matcher = label.matcher(rows.get(i) + " ");
            if (!matcher.find()) {
                continue;
            }
            // Taking accents off can change the length; then the plain words are good enough.
            boolean sameLength = original.get(i).length() == rows.get(i).length();
            String row = sameLength ? original.get(i) : rows.get(i);
            if (matcher.end() < row.length()) {
                return tidy(row.substring(matcher.end()));
            }
            if (i + 1 < rows.size() && !ANOTHER_LABEL.matcher(rows.get(i + 1)).find()) {
                return tidy(original.get(i + 1));
            }
        }
        return Optional.empty();
    }

    /** Without phone and account numbers. */
    private static Optional<String> tidy(String text) {
        String tidy = LONG_NUMBER.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").strip();
        return tidy.chars().anyMatch(Character::isLetter)
                ? Optional.of(tidy.substring(0, Math.min(LONGEST_NOTE, tidy.length())).strip())
                : Optional.empty();
    }

    private static boolean isIn(Pattern words, List<String> rows) {
        return rows.stream().anyMatch(row -> words.matcher(row).find());
    }
}
