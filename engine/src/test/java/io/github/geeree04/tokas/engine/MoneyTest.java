package io.github.geeree04.tokas.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MoneyTest {

    @Test
    void smallAmountsAddUpExactly() {
        Money total = Money.ZERO;
        for (int i = 0; i < 1_000; i++) {
            total = total.plus(new Money(10));
        }
        assertEquals(Money.rupees(100), total);
    }

    @Test
    void spendingMoreThanThereIsGoesBelowZero() {
        Money left = Money.rupees(100).minus(Money.rupees(300));
        assertTrue(left.isNegative());
        assertEquals("-Rs 200", left.format());
    }

    @Test
    void aSumThatDoesNotFitIsRefused() {
        Money most = new Money(Long.MAX_VALUE);
        Money cent = new Money(1);
        assertThrows(ArithmeticException.class, () -> most.plus(cent));
        assertThrows(ArithmeticException.class, () -> Money.rupees(Long.MAX_VALUE));
    }

    @Test
    void amountsAreOrdered() {
        assertTrue(Money.rupees(5).compareTo(Money.rupees(40)) < 0);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            0                    | Rs 0
            5                    | Rs 0.05
            -5                   | -Rs 0.05
            6050                 | Rs 60.50
            99900                | Rs 999
            128500               | Rs 1,285
            4000000              | Rs 40,000
            123456789            | Rs 1,234,567.89
            -9223372036854775808 | -Rs 92,233,720,368,547,758.08
            """)
    void amountsReadLikeOnAReceipt(long cents, String expected) {
        assertEquals(expected, new Money(cents).format());
    }
}
