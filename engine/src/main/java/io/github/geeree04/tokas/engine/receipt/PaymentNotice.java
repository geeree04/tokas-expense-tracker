package io.github.geeree04.tokas.engine.receipt;

import static io.github.geeree04.tokas.engine.receipt.RowText.words;

import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import io.github.geeree04.tokas.engine.text.QuickText;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reads the notification of a bank or a payment app. Most notifications are something else, so it
 * needs a word that says money went out, an amount in rupees, and no word that says otherwise.
 */
public final class PaymentNotice {

    private static final Pattern PAID =
            words(
                    "paid", "payment of", "payment to", "payment successful", "debited",
                    "purchase", "purchased", "spent", "you sent", "you have sent", "transferred",
                    "transfer of", "transfer to", "transaction of", "withdrawal", "withdrawn",
                    "withdrew", "paye", "paiement de", "paiement effectue", "achat", "debite",
                    "retrait", "virement de");

    /** Not paid, not yet paid, money that came in, a secret code, or an advertisement. */
    private static final Pattern SOMETHING_ELSE =
            words(
                    "failed", "unsuccessful", "not successful", "declined", "rejected", "pending",
                    "cancelled", "canceled", "insufficient", "scheduled", "will be", "is due",
                    "due on", "reminder", "request", "requested", "requests", "received",
                    "credited", "refund", "refunded", "reversed", "cashback", "win", "won",
                    "offer", "offers", "discount", "promo", "promotion", "up to", "otp",
                    "one[- ]time", "password", "pin", "verification", "code is", "login",
                    "log in", "echoue", "refuse", "annule", "en attente", "recu", "credite",
                    "rembourse", "offre", "remise", "mot de passe", "sera");

    private static final Pattern FROM_ATM =
            words("atm", "withdrawal", "withdrawn", "withdrew", "retrait");
    private static final Pattern JUICE = words("juice");
    private static final Pattern CARD = words("card", "visa", "mastercard", "carte");

    /** "at" is followed by a shop. "To" can be followed by a person, who is left out. */
    private static final Pattern SHOP =
            Pattern.compile(
                    "\\s(?:at|chez)\\s+(\\p{L}[\\p{L}\\p{N} &'-]{1,40}?)"
                            + "(?=\\s+(?:on|with|using|via|for|from|ref|le|avec|par|has|was)\\b"
                            + "|\\s*(?:[.,;:(\\n]|$))",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** "Paid Rs 50. Balance: Rs 900" says two things, and "Rs 50.00" says one. */
    private static final Pattern NEXT_THING =
            Pattern.compile("[.;](?=\\s|$)|\\n|,\\s|\\s-\\s|(?=\\b(?:available|new) balance)");

    private PaymentNotice() {}

    /**
     * Empty when it is not about a payment that was made.
     *
     * @param app the name of the app that shows it
     * @param shownAt the time that the notification gives itself; it stays when it is shown again
     */
    public static Optional<Draft> read(
            String app, String title, String text, Instant shownAt, LocalDate today, Instant now) {
        String whole = RowText.usualSpaces(title + "\n" + text);
        List<String> parts =
                NEXT_THING.splitAsStream(whole)
                        .map(RowText::plain)
                        .filter(part -> !part.isEmpty())
                        .collect(Collectors.toList());
        String plain = String.join("\n", parts);
        if (!PAID.matcher(plain).find() || SOMETHING_ELSE.matcher(plain).find()) {
            return Optional.empty();
        }
        Set<Money> amounts = new LinkedHashSet<>();
        parts.stream()
                .filter(part -> !RowText.NOT_THE_AMOUNT.matcher(part).find())
                .forEach(part -> amounts.addAll(RowText.withCurrency(part)));
        if (amounts.isEmpty()) {
            return Optional.empty();
        }
        boolean fromAtm = FROM_ATM.matcher(plain).find();
        String shop = fromAtm ? "" : shop(whole);
        String reference =
                RowText.reference(parts).orElse(app + " " + shownAt.toEpochMilli() + " " + plain);
        return Optional.of(
                new Draft(
                        Draft.idFor(Source.NOTIFICATION, reference),
                        Source.NOTIFICATION,
                        fromAtm ? EntryKind.TO_CASH : EntryKind.EXPENSE,
                        amounts.size() == 1 ? amounts.iterator().next() : null,
                        RowText.day(parts, today).orElse(today),
                        fromAtm ? null : QuickText.read(shop, today).category().orElse(null),
                        paidWith(app.toLowerCase(Locale.ROOT) + "\n" + plain, fromAtm),
                        shop,
                        now));
    }

    private static PaidWith paidWith(String text, boolean fromAtm) {
        if (fromAtm) {
            return PaidWith.BANK;
        }
        if (JUICE.matcher(text).find()) {
            return PaidWith.JUICE;
        }
        return CARD.matcher(text).find() ? PaidWith.CARD : PaidWith.BANK;
    }

    private static String shop(String text) {
        Matcher matcher = SHOP.matcher(text);
        if (!matcher.find()) {
            return "";
        }
        String name = matcher.group(1).strip();
        boolean shouted = name.equals(name.toUpperCase(Locale.ROOT));
        String tidy =
                shouted ? name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT) : name;
        return tidy.substring(0, Math.min(tidy.length(), Entry.LONGEST_NOTE));
    }
}
