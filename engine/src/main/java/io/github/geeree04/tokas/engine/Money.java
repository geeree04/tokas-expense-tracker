package io.github.geeree04.tokas.engine;

/**
 * An amount of money in whole cents.
 *
 * <p>Amounts are never kept as {@code double}: 0.1 + 0.2 is not exactly 0.3 there, and small
 * errors would add up over a month. Sums that do not fit throw instead of wrapping around.
 */
public record Money(long cents) implements Comparable<Money> {

    public static final Money ZERO = new Money(0);

    private static final int CENTS_PER_RUPEE = 100;

    public static Money rupees(long rupees) {
        return new Money(Math.multiplyExact(rupees, CENTS_PER_RUPEE));
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(cents, other.cents));
    }

    public Money minus(Money other) {
        return new Money(Math.subtractExact(cents, other.cents));
    }

    public boolean isNegative() {
        return cents < 0;
    }

    /** The amount without its cents. */
    public long wholeRupees() {
        return cents / CENTS_PER_RUPEE;
    }

    /** For example {@code Rs 1,285}, {@code Rs 60.50} or {@code -Rs 200}. */
    public String format() {
        // Dividing before Math.abs keeps this correct for Long.MIN_VALUE as well.
        long rupees = Math.abs(wholeRupees());
        long rest = Math.abs(cents % CENTS_PER_RUPEE);
        String text = (isNegative() ? "-" : "") + "Rs " + groupThousands(rupees);
        return rest == 0 ? text : text + "." + (rest < 10 ? "0" : "") + rest;
    }

    @Override
    public int compareTo(Money other) {
        return Long.compare(cents, other.cents);
    }

    private static String groupThousands(long number) {
        StringBuilder digits = new StringBuilder(Long.toString(number));
        for (int i = digits.length() - 3; i > 0; i -= 3) {
            digits.insert(i, ',');
        }
        return digits.toString();
    }
}
