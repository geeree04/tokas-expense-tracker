package io.github.geeree04.tokas.engine.receipt;

import static io.github.geeree04.tokas.engine.receipt.RowText.words;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.guess.Categories;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A bank statement. A statement shows the balance after each payment, so it proves itself: when
 * one row is misread or missing, the sums no longer lead from one balance to the next.
 *
 * @param movements oldest first; empty when the sums do not add up, because then no row is certain
 */
public record Statement(List<Movement> movements) {

    /**
     * @param change below zero when money left the account
     * @param balance what was on the account afterwards
     * @param text what the bank wrote; it can name a person, so it is never saved
     */
    public record Movement(LocalDate day, Money change, Money balance, String text) {}

    private static final Pattern FROM_ATM =
            words("atm", "cash withdrawal", "withdrawal", "cash advance", "retrait");
    private static final Pattern CASH_PUT_IN =
            words("cash deposit", "cash dep", "deposit of cash", "depot especes", "versement especes");
    private static final Pattern TRANSFER = words("transfer", "trf", "tfr", "virement", "to", "from");
    private static final Pattern SAVINGS = words("savings?", "epargne");
    private static final Pattern SALARY = words("salary", "salaire", "payroll", "wages");
    private static final Pattern FEES =
            words("fees?", "charges?", "commission", "frais", "service charge");
    private static final Pattern JUICE = words("juice");
    private static final Pattern CARD =
            words("pos", "visa", "mastercard", "card", "carte", "purchase", "achat");

    /** What a card payment says beside the shop: words of the bank, and anything with a digit. */
    private static final Pattern NOT_THE_SHOP =
            Pattern.compile(
                    "(?i)(?<!\\p{L})(?:pos|visa|mastercard|debit|credit|card|carte|purchase|achat"
                            + "|payment|paiement|at|no|ref|txn|mur|rs)(?!\\p{L})"
                            + "|\\S*\\d\\S*|[^\\p{L}\\s&']");

    public Statement {
        movements = List.copyOf(movements);
    }

    /**
     * Empty when this is not a statement at all.
     *
     * @param pages the words of each page, with their places
     */
    public static Optional<Statement> read(List<List<TextLine>> pages, LocalDate today) {
        return StatementTable.read(pages, today).map(table -> new Statement(table.movements()));
    }

    public boolean addsUp() {
        return !movements.isEmpty();
    }

    /**
     * What has to be looked at. Cash that was put into the account is left out: it only changed
     * place and is not new money.
     *
     * @param categories sees all that the bank wrote, also what is not kept
     */
    public List<Draft> toDrafts(Categories categories, Instant now) {
        List<Draft> drafts = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        for (Movement movement : movements) {
            // The balance tells two equal payments of one day apart, also in another statement
            // that shows the same days.
            String reference =
                    movement.day() + " " + movement.change().cents() + " "
                            + movement.balance().cents();
            int same = seen.merge(reference, 1, Integer::sum);
            String plain = RowText.plain(movement.text());
            if (!CASH_PUT_IN.matcher(plain).find()) {
                drafts.add(toDraft(movement, plain, reference + " " + same, categories, now));
            }
        }
        return drafts;
    }

    private static Draft toDraft(
            Movement movement, String plain, String reference, Categories categories, Instant now) {
        boolean out = movement.change().isNegative();
        EntryKind kind = kind(plain, out);
        boolean fee = FEES.matcher(plain).find();
        String note = note(movement.text(), plain, kind, fee);
        Category category = null;
        if (kind == EntryKind.EXPENSE) {
            // The name of a shop alone says it best.
            Optional<Category> found =
                    fee
                            ? Optional.of(Category.BILLS)
                            : categories
                                    .of(note, movement.day())
                                    .or(() -> categories.of(movement.text(), movement.day()));
            category = found.orElse(null);
        }
        return new Draft(
                Draft.idFor(Source.STATEMENT, reference),
                Source.STATEMENT,
                kind,
                out ? Money.ZERO.minus(movement.change()) : movement.change(),
                movement.day(),
                category,
                kind == EntryKind.EXPENSE ? paidWith(plain) : PaidWith.BANK,
                note,
                now);
    }

    private static EntryKind kind(String plain, boolean out) {
        if (out && FROM_ATM.matcher(plain).find()) {
            return EntryKind.TO_CASH;
        }
        if (SAVINGS.matcher(plain).find() && TRANSFER.matcher(plain).find()) {
            return out ? EntryKind.TO_SAVINGS : EntryKind.FROM_SAVINGS;
        }
        return out ? EntryKind.EXPENSE : EntryKind.INCOME;
    }

    private static PaidWith paidWith(String plain) {
        if (JUICE.matcher(plain).find()) {
            return PaidWith.JUICE;
        }
        return CARD.matcher(plain).find() ? PaidWith.CARD : PaidWith.BANK;
    }

    /** Only shops that took a card are named. Any other name may be a person. */
    private static String note(String text, String plain, EntryKind kind, boolean fee) {
        if (kind == EntryKind.INCOME) {
            return SALARY.matcher(plain).find() ? "Salary" : "";
        }
        if (kind != EntryKind.EXPENSE) {
            return "";
        }
        if (fee) {
            return "Bank fees";
        }
        if (JUICE.matcher(plain).find() || !CARD.matcher(plain).find()) {
            return "";
        }
        String shop = NOT_THE_SHOP.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").strip();
        return RowText.asNote(shop);
    }
}
