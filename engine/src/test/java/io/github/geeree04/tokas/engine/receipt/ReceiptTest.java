package io.github.geeree04.tokas.engine.receipt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.inbox.Draft;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** All shops and amounts are made up. "|" stands for the wide gap between two pieces. */
class ReceiptTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 2, 10);
    private static final String[] GROCERIES = {
        "CORNER SUPERMARKET", "12 Example Road", "Tel: 000 0000", "09/02/2027 17:42",
        "Bread|25.00", "Milk 1L|62.50", "Rice 5kg|310.00", "Subtotal|397.50", "VAT 15%|51.85",
        "TOTAL|Rs 397.50", "Cash|500.00", "Change|102.50", "Thank you"
    };

    @Test
    void anOrdinaryReceiptIsRead() {
        Receipt receipt = read(GROCERIES);
        assertEquals(Optional.of(new Money(39_750)), receipt.total());
        assertEquals(Optional.of(LocalDate.of(2027, 2, 9)), receipt.day());
        assertEquals("Corner supermarket", receipt.shop());
        assertEquals(PaidWith.CASH, receipt.paidWith());

        Draft draft = receipt.toDraft(TODAY, Instant.EPOCH);
        assertEquals(Category.FOOD, draft.category());
        assertTrue(draft.isComplete());
    }

    @ParameterizedTest
    @ValueSource(ints = {-35, -12, -3, 4, 15, 40, 90, 180})
    void aTiltedPhotoGivesTheSame(int degrees) {
        assertEquals(read(GROCERIES), Receipt.read(photo(degrees, GROCERIES), TODAY).get());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = ';',
            value = {
                "TOTAL|1,285.00;128500", "Total Rs 60;6000", "TOTAL:|Rs. 1 285.00;128500",
                "Grand Total|350.00;35000", "TOTAL À PAYER|99,50;9950", "TOTAL|1 285,50;128550",
                "TOTAL MUR|45.00;4500",
                "Amount due|1285;128500", "Net to pay|75.25 Rs;7525"
            })
    void totalsAreWrittenInManyWays(String row, long cents) {
        assertEquals(Optional.of(new Money(cents)), read("Shop", "Tea|20.00", row).total());
    }

    @Test
    void theTotalCanStandOnTheNextRow() {
        assertEquals(
                Optional.of(Money.rupees(350)), read("Shop", "Tea|20.00", "TOTAL", "Rs 350.00").total());
        assertTrue(read("Shop", "Tea|20.00", "TOTAL", "Bread 2 x 25.00").total().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "TOTAL|3?7.50", "TOTAL|39l.50", "TOTAL", "TOTAL|", "T0TAL|397.50", "TOTAL|397.5O"
            })
    void aFadedTotalIsAskedAndNeverGuessed(String row) {
        assertTrue(read("Shop", "Bread|25.00", "Rice|372.50", row, "Thank you").total().isEmpty());
    }

    @Test
    void totalsThatDisagreeAreAsked() {
        assertTrue(read("Shop", "Total|350.00", "Total|530.00").total().isEmpty());
        // The surer words decide.
        assertEquals(
                Optional.of(Money.rupees(330)),
                read("Shop", "Total|350.00", "Discount|20.00", "Total due|330.00").total());
    }

    @Test
    void theChangeShowsThatADigitWasReadWrong() {
        assertTrue(read("Shop", "TOTAL|897.50", "Cash|500.00", "Change|102.50").total().isEmpty());
        assertEquals(
                Optional.of(new Money(39_760)),
                read("Shop", "TOTAL|397.60", "Cash|500.00", "Change|102.00").total());
    }

    @Test
    void otherRowsWithTotalAreNotTheAmount() {
        Receipt receipt =
                read(
                        "Shop", "Sub-total|300.00", "Total items|7", "Total VAT|45.00",
                        "TOTAL|345.00");
        assertEquals(Optional.of(Money.rupees(345)), receipt.total());
    }

    @ParameterizedTest
    @CsvSource({
        "09/02/2027, 2027-02-09", "9-2-27, 2027-02-09", "2027-02-09, 2027-02-09",
        "09.02.2027, 2027-02-09", "9 Feb 2027, 2027-02-09", "09-FEB-27, 2027-02-09",
        "31/12/2026, 2026-12-31", "11/02/2027, ", "09/02/2019, ", "45/13/27, ", "30/02/2027, "
    })
    void daysAreReadWhenTheyArePossible(String text, LocalDate expected) {
        assertEquals(
                Optional.ofNullable(expected), read("Shop", text, "Tea|20.00", "Total|20.00").day());
    }

    @Test
    void theWayOfPayingIsRead() {
        assertEquals(PaidWith.CARD, read("Shop", "Total|20.00", "VISA **** 0000").paidWith());
        assertEquals(PaidWith.JUICE, read("Shop", "Total|20.00", "MCB Juice").paidWith());
        // A drink.
        assertEquals(PaidWith.CASH, read("Shop", "Orange juice|20.00", "Total|20.00").paidWith());
    }

    @Test
    void twoPhotosOfOneReceiptAreTheSameDraft() {
        String[] again = GROCERIES.clone();
        again[4] = "Bre4d|25.00";
        assertEquals(
                read(GROCERIES).toDraft(TODAY, Instant.EPOCH).id(),
                read(again).toDraft(TODAY, Instant.EPOCH).id());
        again[3] = "09/02/2027 18:10";
        assertNotEquals(
                read(GROCERIES).toDraft(TODAY, Instant.EPOCH).id(),
                read(again).toDraft(TODAY, Instant.EPOCH).id());
    }

    @Test
    void anythingElseIsNoReceipt() {
        assertTrue(Receipt.read(List.of(), TODAY).isEmpty());
        assertTrue(Receipt.read(photo(0, "Happy birthday", "See you at 5"), TODAY).isEmpty());
    }

    @Test
    void anyRowsAreReadWithoutAnError() {
        Random random = new Random(7);
        List<String> pieces =
                List.of(
                        "TOTAL", "|", "Rs", "1,285.00", "99999999999999999999", "31/31/31", "é",
                        " ", "", "Change", "Cash", "0", "0.00", "-5", "\u0130", "12:61", "9 Feb 27");
        for (int i = 0; i < 20_000; i++) {
            String[] rows = new String[random.nextInt(6)];
            Arrays.setAll(
                    rows,
                    r ->
                            pieces.get(random.nextInt(pieces.size()))
                                    + " " + pieces.get(random.nextInt(pieces.size())));
            Receipt.read(photo(random.nextInt(360), rows), TODAY)
                    .ifPresent(receipt -> receipt.toDraft(TODAY, Instant.EPOCH));
        }
    }

    private static Receipt read(String... rows) {
        return Receipt.read(photo(0, rows), TODAY).orElseThrow();
    }

    /** The pieces of a receipt, turned and in any order, as the phone gives them. */
    private static List<TextLine> photo(int degrees, String... rows) {
        List<TextLine> lines = new ArrayList<>();
        double angle = Math.toRadians(degrees);
        for (int i = 0; i < rows.length; i++) {
            String[] pieces = rows[i].split("\\|");
            for (int p = 0; p < pieces.length; p++) {
                double x = 100 + p * 400;
                double y = 50 + i * 40 + p * 4;
                lines.add(
                        new TextLine(
                                pieces[p],
                                x * Math.cos(angle) - y * Math.sin(angle),
                                x * Math.sin(angle) + y * Math.cos(angle),
                                24, degrees));
            }
        }
        Collections.shuffle(lines, new Random(1));
        return lines;
    }
}
