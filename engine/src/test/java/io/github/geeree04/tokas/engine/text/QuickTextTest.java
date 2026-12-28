package io.github.geeree04.tokas.engine.text;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class QuickTextTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    /** An empty column means that it must be left to the person. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            # text                        | amount   | kind         | category  | paid with | day        | note
            bus 40                        | Rs 40    | EXPENSE      | TRANSPORT |           |            | bus
            40 bus                        | Rs 40    | EXPENSE      | TRANSPORT |           |            | bus
            Rs 60 dholl puri              | Rs 60    | EXPENSE      | FOOD      |           |            | dholl puri
            dholl puri rs60               | Rs 60    | EXPENSE      | FOOD      |           |            | dholl puri
            taxi 350 juice yesterday      | Rs 350   | EXPENSE      | TRANSPORT | JUICE     | 2026-12-27 | taxi
            groceries 1,285.75 by card    | Rs 1,285.75 | EXPENSE   | FOOD      | CARD      |            | groceries
            salary 40,000                 | Rs 40,000 | INCOME      |           |           |            | salary
            savings 500                   | Rs 500   | TO_SAVINGS   |           |           |            | savings
            500 from savings              | Rs 500   | FROM_SAVINGS |           |           |            | from savings
            Électricité 1140 virement     | Rs 1,140 | EXPENSE      | BILLS     | BANK      |            | Électricité
            Rs 1 500 loyer                | Rs 1,500 | EXPENSE      | BILLS     |           |            | loyer
            loyer 12 500 roupies          | Rs 12,500 | EXPENSE     | BILLS     |           |            | loyer
            1 500 loyer                   |          | EXPENSE      | BILLS     |           |            | 1 500 loyer
            salary 40k                    | Rs 40,000 | INCOME      |           |           |            | salary
            rent 12.5k                    | Rs 12,500 | EXPENSE     | BILLS     |           |            | rent
            50/- taxi                     | Rs 50    | EXPENSE      | TRANSPORT |           |            | taxi
            bus: 40.                      | Rs 40    | EXPENSE      | TRANSPORT |           |            | bus
            manze 125 roupi zordi         | Rs 125   | EXPENSE      | FOOD      |           | 2026-12-28 | manze
            bis 40 kass yer               | Rs 40    | EXPENSE      | TRANSPORT | CASH      | 2026-12-27 | bis
            shoes for school 900          | Rs 900   | EXPENSE      | SHOPPING  |           |            | shoes for school
            40                            | Rs 40    |              |           |           |            | ''
            present for a friend 300      | Rs 300   |              |           |           |            | present for a friend
            bus                           |          | EXPENSE      | TRANSPORT |           |            | bus
            """)
    void commonLines(
            String text, String amount, String kind, String category, String paidWith,
            String day, String note) {
        QuickText read = QuickText.read(text, TODAY);

        assertEquals(amount, read.amount().map(money -> money.format()).orElse(null));
        assertEquals(kind, read.kind().map(Enum::name).orElse(null));
        assertEquals(category, read.category().map(Enum::name).orElse(null));
        assertEquals(paidWith, read.paidWith().map(Enum::name).orElse(null));
        assertEquals(day, read.day().map(LocalDate::toString).orElse(null));
        assertEquals(note, read.note());
    }

    @Test
    void anAmountIsNeverGuessedFromTwoNumbers() {
        QuickText read = QuickText.read("2 coffees 120", TODAY);
        assertEquals(Optional.empty(), read.amount());
        assertEquals("2 coffees 120", read.note());
    }

    @Test
    void rupeesDecideBetweenTwoNumbers() {
        QuickText read = QuickText.read("2 roti Rs 50", TODAY);
        assertEquals("Rs 50", read.amount().orElseThrow().format());
        assertEquals("2 roti", read.note());
    }

    @Test
    void numbersInsideOtherThingsAreNotAmounts() {
        assertEquals(Optional.empty(), QuickText.read("route B28", TODAY).amount());
        assertEquals(Optional.empty(), QuickText.read("28/12/2026", TODAY).amount());
        assertEquals(Optional.empty(), QuickText.read("12.345", TODAY).amount());
    }

    @Test
    void juiceTheDrinkIsNotJuiceTheApp() {
        QuickText drink = QuickText.read("juice 40", TODAY);
        assertEquals(Optional.empty(), drink.paidWith());
        assertEquals("juice", drink.note());
    }

    @Test
    void wordsInsideOtherWordsDoNotCount() {
        assertEquals(Optional.empty(), QuickText.read("business cards 200", TODAY).category());
        assertEquals(Optional.empty(), QuickText.read("steak knives 200", TODAY).category());
    }

    @Test
    void strangeTextNeverBreaksIt() {
        Random random = new Random(3);
        String letters = "0123456789.,- rsRİıß🍜é'\n\tbusjuice";
        for (int i = 0; i < 20_000; i++) {
            StringBuilder text = new StringBuilder();
            for (int j = random.nextInt(24); j > 0; j--) {
                text.append(letters.charAt(random.nextInt(letters.length())));
            }
            assertDoesNotThrow(() -> QuickText.read(text.toString(), TODAY), text.toString());
        }
    }
}
