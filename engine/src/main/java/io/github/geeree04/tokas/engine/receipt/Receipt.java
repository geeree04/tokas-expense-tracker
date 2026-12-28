package io.github.geeree04.tokas.engine.receipt;

import static io.github.geeree04.tokas.engine.receipt.RowText.amountIn;
import static io.github.geeree04.tokas.engine.receipt.RowText.onlyAmount;
import static io.github.geeree04.tokas.engine.receipt.RowText.words;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import io.github.geeree04.tokas.engine.text.QuickText;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What a photo of a receipt says. It reports only what it is sure of: when the total is faded, or
 * two totals disagree, the amount stays empty and the person is asked.
 *
 * @param day empty when no believable date is on it
 * @param shop may be empty
 * @param reference the same for two photos of the same receipt
 */
public record Receipt(
        Optional<Money> total,
        Optional<LocalDate> day,
        String shop,
        PaidWith paidWith,
        String reference) {

    /** The words before the amount to pay, the surest first. */
    private static final List<Pattern> TOTALS =
            List.of(
                    words(
                            "grand total", "total due", "amount due", "balance due", "net total",
                            "total to pay", "amount payable", "total payable", "net to pay",
                            "net payable", "total a payer", "net a payer", "montant a payer",
                            "total ttc"),
                    words("total", "montant total", "total amount"));

    /** Rows with "total" that are not the amount to pay. */
    private static final Pattern NOT_THE_TOTAL =
            words(
                    "sub ?-?total", "sous ?-?total", "total items?", "total qty", "total quantity",
                    "total articles?", "items? total", "no of items", "total vat", "total tva",
                    "vat total", "total tax", "total ht", "total excl", "total discount",
                    "total remise", "total savings?", "total saved", "total points?");

    private static final Pattern CASH_GIVEN = words("cash", "tendered", "especes", "recu", "paid");
    private static final Pattern CHANGE = words("change", "change due", "monnaie", "rendu");
    private static final Pattern CARD = words("card", "visa", "mastercard", "debit", "carte");
    private static final Pattern JUICE = words("juice");
    private static final Pattern NOT_A_SHOP =
            words(
                    "tel", "phone", "fax", "vat", "tva", "brn", "receipt", "invoice", "facture",
                    "welcome", "bienvenue", "date", "time", "cashier", "caissier", "till", "table",
                    "www", "email", "street", "road", "rue", "copy", "duplicate", "thank you");

    private static final int ROWS_FOR_SHOP = 5;
    private static final int LONGEST_SHOP = 40;

    /** Empty when it does not look like a receipt at all. */
    public static Optional<Receipt> read(Collection<TextLine> lines, LocalDate today) {
        List<String> original = Rows.of(lines);
        List<String> rows = original.stream().map(RowText::plain).collect(Collectors.toList());
        boolean hasTotal =
                TOTALS.stream().anyMatch(has -> rows.stream().anyMatch(has.asPredicate()));
        long withAmounts = rows.stream().filter(row -> amountIn(row).isPresent()).count();
        if (!hasTotal && withAmounts < 2) {
            return Optional.empty();
        }
        Optional<Money> total = total(rows);
        Optional<LocalDate> day = RowText.day(rows, today);
        String shop = shop(original, rows);
        return Optional.of(
                new Receipt(total, day, shop, paidWith(rows), reference(rows, total, day, shop)));
    }

    public Draft toDraft(LocalDate today, Instant now) {
        Optional<Category> category = QuickText.read(shop, today).category();
        return new Draft(
                Draft.idFor(Source.RECEIPT, reference),
                Source.RECEIPT,
                EntryKind.EXPENSE,
                total.orElse(null),
                day.orElse(today),
                category.orElse(null),
                paidWith,
                shop,
                now);
    }

    private static Optional<Money> total(List<String> rows) {
        for (Pattern label : TOTALS) {
            Set<Optional<Money>> found = new LinkedHashSet<>();
            for (int i = 0; i < rows.size(); i++) {
                String row = rows.get(i);
                if (label.matcher(row).find() && !NOT_THE_TOTAL.matcher(row).find()) {
                    Optional<Money> amount = amountIn(row);
                    boolean labelOnly = !row.matches(".*\\d.*");
                    if (amount.isEmpty() && labelOnly && i + 1 < rows.size()) {
                        // Large totals are often printed on a row of their own.
                        amount = onlyAmount(rows.get(i + 1));
                    }
                    found.add(amount);
                }
            }
            if (!found.isEmpty()) {
                // One that is not readable counts too: the others may be about something else.
                Optional<Money> only =
                        found.size() == 1 ? found.iterator().next() : Optional.empty();
                return only.filter(total -> agreesWithTheChange(total, rows));
            }
        }
        return Optional.empty();
    }

    /** Cash minus change is the total. When both can be read, this finds a digit read wrong. */
    private static boolean agreesWithTheChange(Money total, List<String> rows) {
        Optional<Money> given = labelled(CASH_GIVEN, rows);
        Optional<Money> change = labelled(CHANGE, rows);
        if (given.isEmpty() || change.isEmpty()) {
            return true;
        }
        // Shops round cash to a whole rupee.
        long difference = given.get().cents() - change.get().cents() - total.cents();
        return Math.abs(difference) < 100;
    }

    private static Optional<Money> labelled(Pattern label, List<String> rows) {
        return rows.stream()
                .filter(row -> label.matcher(row).find())
                .filter(row -> label == CHANGE || !CHANGE.matcher(row).find())
                .filter(row -> TOTALS.stream().noneMatch(total -> total.matcher(row).find()))
                .flatMap(row -> amountIn(row).stream())
                .findFirst();
    }

    /** The name is on top, before the address and the numbers. */
    private static String shop(List<String> original, List<String> rows) {
        for (int i = 0; i < Math.min(ROWS_FOR_SHOP, rows.size()); i++) {
            String row = rows.get(i);
            long letters = row.chars().filter(Character::isLetter).count();
            if (letters >= 3 && letters * 2 > row.length() && !NOT_A_SHOP.matcher(row).find()) {
                String name = original.get(i).replaceAll("\\s+", " ").strip();
                String tidy = name.equals(name.toUpperCase(Locale.ROOT)) ? softer(name) : name;
                return tidy.substring(0, Math.min(LONGEST_SHOP, tidy.length())).strip();
            }
        }
        return "";
    }

    /** "CORNER SHOP" becomes "Corner shop". */
    private static String softer(String name) {
        return name.substring(0, 1) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    private static PaidWith paidWith(List<String> rows) {
        if (rows.stream().anyMatch(row -> JUICE.matcher(row).find() && row.contains("mcb"))) {
            return PaidWith.JUICE;
        }
        return rows.stream().anyMatch(row -> CARD.matcher(row).find())
                ? PaidWith.CARD
                : PaidWith.CASH;
    }

    private static String reference(
            List<String> rows, Optional<Money> total, Optional<LocalDate> day, String shop) {
        Optional<String> time =
                rows.stream()
                        .map(RowText.TIME::matcher)
                        .filter(Matcher::find)
                        .map(Matcher::group)
                        .findFirst();
        if (total.isPresent() && day.isPresent() && time.isPresent()) {
            return total.get().cents() + " " + day.get() + " " + time.get();
        }
        return shop + "\n" + String.join("\n", rows);
    }
}
