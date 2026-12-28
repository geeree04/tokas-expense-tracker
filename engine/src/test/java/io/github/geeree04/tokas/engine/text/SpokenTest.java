package io.github.geeree04.tokas.engine.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.geeree04.tokas.engine.Category;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Lines the way they are said. */
class SpokenTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            fifty rupees bus                          | Rs 50        | TRANSPORT | bus
            Cinquante roupies bus                     | Rs 50        | TRANSPORT | bus
            taxi three hundred and fifty rupees       | Rs 350       | TRANSPORT | taxi
            trois cent cinquante roupies de taxi      | Rs 350       | TRANSPORT | de taxi
            five rupees bread                         | Rs 5         | FOOD      | bread
            un café soixante-quinze roupies           | Rs 75        | FOOD      | un café
            lunch one hundred twenty five             | Rs 125       | FOOD      | lunch
            essence mille deux cents roupies          | Rs 1,200     | TRANSPORT | essence
            two thousand three hundred and five rent  | Rs 2,305     | BILLS     | rent
            quatre-vingt-dix-neuf roupies pain        | Rs 99        | FOOD      | pain
            vingt et un roupies pain                  | Rs 21        | FOOD      | pain
            bus twelve rupees fifty                   | Rs 12.50     | TRANSPORT | bus
            douze roupies cinquante pain              |              | FOOD      | 12 roupies 50 pain
            12 rupees 50 cents bus                    | Rs 12.50     | TRANSPORT | bus
            ₹50 bus                                   | Rs 50        | TRANSPORT | bus
            un pneu neuf                              |              |           | un pneu neuf
            one coffee                                |              | FOOD      | one coffee
            fifty sixty bus                           |              | TRANSPORT | 50 60 bus
            """)
    void linesAreUnderstood(String said, String amount, Category category, String note) {
        QuickText read = QuickText.read(said, TODAY);
        assertEquals(amount, read.amount().map(money -> money.format()).orElse(null));
        assertEquals(Optional.ofNullable(category), read.category());
        assertEquals(note, read.note());
    }

    /** Written out by a rule of its own, and then read back. */
    @Test
    void everyNumberIsReadInBothLanguages() {
        for (int i = 1; i < 100_000; i += i < 2_000 ? 1 : 37) {
            assertEquals(i + " rupees", NumberWords.toDigits(english(i) + " rupees"));
            assertEquals(i + " roupies", NumberWords.toDigits(french(i) + " roupies"));
        }
    }

    @Test
    void theGuessThatMakesSenseIsTaken() {
        assertEquals(
                "50 rupees bus",
                QuickText.best(List.of("50 rupees boss", "50 rupees bus", "15 rupees bus"), TODAY));
        assertEquals("fifty", QuickText.best(List.of("fifthly", "fifty"), TODAY));
        assertEquals("hello", QuickText.best(List.of("hello", "yellow"), TODAY));
        assertEquals("", QuickText.best(List.of(), TODAY));
    }

    private static final String[] ENGLISH = {
        "", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen",
        "nineteen"
    };
    private static final String[] ENGLISH_TENS = {
        "", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"
    };
    private static final String[] FRENCH = {
        "", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix", "onze",
        "douze", "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf"
    };
    private static final String[] FRENCH_TENS = {
        "", "", "vingt", "trente", "quarante", "cinquante", "soixante", "soixante",
        "quatre-vingt", "quatre-vingt"
    };

    private static String english(int n) {
        if (n >= 1000) {
            return (english(n / 1000) + " thousand " + english(n % 1000)).strip();
        }
        if (n >= 100) {
            String rest = n % 100 == 0 ? "" : " and " + english(n % 100);
            return ENGLISH[n / 100] + " hundred" + rest;
        }
        return n < 20 ? ENGLISH[n] : (ENGLISH_TENS[n / 10] + " " + ENGLISH[n % 10]).strip();
    }

    private static String french(int n) {
        if (n >= 1000) {
            String thousands = n / 1000 == 1 ? "" : french(n / 1000) + " ";
            return (thousands + "mille " + french(n % 1000)).strip();
        }
        if (n >= 100) {
            String hundreds = n / 100 == 1 ? "cent" : FRENCH[n / 100] + " cent";
            return n % 100 == 0 && n > 100 ? hundreds + "s" : (hundreds + " " + french(n % 100)).strip();
        }
        if (n < 20) {
            return FRENCH[n];
        }
        int tens = n / 10;
        int ones = tens == 7 || tens == 9 ? n % 10 + 10 : n % 10;
        if (ones == 0) {
            return FRENCH_TENS[tens];
        }
        boolean et = (ones == 1 || ones == 11) && tens < 8;
        return FRENCH_TENS[tens] + (et ? " et " : "-") + FRENCH[ones];
    }
}
