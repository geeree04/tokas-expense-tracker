package io.github.geeree04.tokas.engine.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.geeree04.tokas.engine.Money;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AmountTextTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            40            | 4000
            0.05          | 5
            60.5          | 6050
            60,50         | 6050
            1,285         | 128500
            1,285.75      | 128575
            1,234,567     | 123456700
            007           | 700
            99999999      | 9999999900
            """)
    void amountsAsPeopleWriteThem(String text, long cents) {
        assertEquals(Optional.of(new Money(cents)), AmountText.read(text));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "", " ", "0", "0.00", "-40", "abc", "12.345", "1,2,3", "12,34,567", "1.2.3", ".",
                "100000000", "99999999999999999999999999", "٤٠"
            })
    void anythingElseIsNotAnAmount(String text) {
        assertEquals(Optional.empty(), AmountText.read(text));
    }
}
