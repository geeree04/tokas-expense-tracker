package io.github.geeree04.tokas.engine.text;

import io.github.geeree04.tokas.engine.Money;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads an amount the way people write it: {@code 40}, {@code 1,285}, {@code 60.5}, {@code 60,50}. */
public final class AmountText {

    /** Nothing anyone pays in a day, and far from what the sums can hold. */
    public static final Money LARGEST = Money.rupees(99_999_999);

    /**
     * Thousands in groups of three, or plain digits; then at most two decimals. A comma before
     * three digits separates thousands; before one or two digits it is a decimal comma.
     */
    static final String SHAPE = "(?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:[.,]\\d{1,2})?";

    private static final Pattern AMOUNT = Pattern.compile("(.+?)(?:[.,](\\d{1,2}))?");

    private AmountText() {}

    /** Empty when the text is not one amount above zero, or is larger than {@link #LARGEST}. */
    public static Optional<Money> read(String text) {
        String tidy = text.strip();
        if (!tidy.matches(SHAPE)) {
            return Optional.empty();
        }
        Matcher parts = AMOUNT.matcher(tidy);
        if (!parts.matches()) {
            return Optional.empty();
        }
        String rupees = parts.group(1).replace(",", "");
        String cents = parts.group(2) == null ? "" : parts.group(2);
        if (rupees.length() > 12) {
            return Optional.empty();
        }
        long total = Long.parseLong(rupees) * 100 + Long.parseLong((cents + "00").substring(0, 2));
        return Optional.of(new Money(total))
                .filter(money -> money.cents() > 0 && money.compareTo(LARGEST) <= 0);
    }
}
