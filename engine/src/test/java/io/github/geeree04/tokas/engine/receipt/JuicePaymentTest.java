package io.github.geeree04.tokas.engine.receipt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** All confirmations, shops, names and numbers are made up. The real layout may be different. */
class JuicePaymentTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 2, 10);
    private static final String SHOP =
            """
            MCB Juice
            Payment successful
            Amount: Rs 1,285.50
            Merchant: Corner Supermarket
            Date: 09/02/2027 17:42
            Reference: AB12345678
            Available balance: Rs 9,999.00
            """;
    private static final String FRIEND =
            """
            Juice
            Your transfer is confirmed
            You have sent Rs 350.00 to Ana Example (5000 0000)
            Remarks: taxi 5000 0000
            Transaction ID CD-87654321
            09 Feb 2027, 08:15
            """;

    @Test
    void aPaymentToAShopIsRead() {
        JuicePayment payment = read(SHOP).orElseThrow();
        assertEquals(Optional.of(new Money(128_550)), payment.amount());
        assertEquals(Optional.of(TODAY.minusDays(1)), payment.day());
        assertEquals("Corner Supermarket", payment.note());
        assertEquals("ab12345678", payment.reference());

        Draft draft = payment.toDraft(TODAY, Instant.EPOCH);
        assertEquals(Source.JUICE, draft.source());
        assertEquals(PaidWith.JUICE, draft.paidWith());
        assertEquals(Category.FOOD, draft.category());
        assertTrue(draft.isComplete());
    }

    @Test
    void nothingAboutAnotherPersonIsKept() {
        JuicePayment payment = read(FRIEND).orElseThrow();
        assertEquals(Optional.of(Money.rupees(350)), payment.amount());
        assertEquals("taxi", payment.note());
        Draft draft = payment.toDraft(TODAY, Instant.EPOCH);
        assertEquals(Category.TRANSPORT, draft.category());
        assertFalse(draft.toString().contains("Ana"));
    }

    @Test
    void labelsCanStandAboveTheirValues() {
        String text =
                """
                Transaction successful
                Merchant name
                Corner Café
                Amount
                MUR 240
                Ref No.
                EF55555555
                Powered by MCB Juice""";
        JuicePayment payment = read(text).orElseThrow();
        assertEquals(Optional.of(Money.rupees(240)), payment.amount());
        assertEquals("Corner Café", payment.note());
        // An empty label is not followed by a name.
        assertEquals("", read(text.replace("Corner Café\n", "")).orElseThrow().note());
    }

    @Test
    void frenchIsRead() {
        String text =
                """
                MCB Juice
                Paiement effectué
                Montant : 1 285,50 Rs
                Commerçant : Boutique du Coin
                Le 9/2/2027 à 17:42
                Solde : 9 999,00 Rs""";
        JuicePayment payment = read(text).orElseThrow();
        assertEquals(Optional.of(new Money(128_550)), payment.amount());
        assertEquals("Boutique du Coin", payment.note());
    }

    @Test
    void thePdfAndAScreenshotAreTheSameDraft() {
        String screenshot = "Juice\nCompleted\nRs 1,285.50\nRef: ab12345678";
        assertEquals(id(SHOP), id(screenshot));
        assertNotEquals(id(SHOP), id(SHOP.replace("AB12345678", "AB12345679")));
        // A date is no reference: two payments on one day are two.
        String first = "Juice\nRs 50\nConfirmation 09-02-2027 08:15";
        assertNotEquals(id(first), id(first.replace("08:15", "17:40")));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Amount: Rs 1,2?5.50", "Amount: Rs 1 2?5.50", "Amount: 1? 285.50",
                "Amount: 1? 285.50 Rs", "Amount: Rs 1,285.50\nTotal: Rs 1,825.50",
                "Amount:", "Fee: Rs 5.00", "Amount: Rs 0.00"
            })
    void anUnclearAmountIsAsked(String rows) {
        Optional<JuicePayment> read =
                read("MCB Juice\nPayment successful\n" + rows + "\nReference: AB12345678");
        assertEquals(Optional.empty(), read.orElseThrow().amount());
        assertFalse(read.get().toDraft(TODAY, Instant.EPOCH).isComplete());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "", "Juice", "Happy birthday", "Rs 350",
                "MCB Juice\nPayment failed\nAmount: Rs 350.00\nReference: AB12345678",
                "MCB Juice\nPayment unsuccessful\nAmount: Rs 350.00",
                "MCB Juice\nTransaction pending confirmation\nAmount: Rs 350.00",
                "Juice\nTransfer successful\nYou have received Rs 350.00 from Ana Example",
                "Juice\nPaiement refusé\nMontant : Rs 350,00",
                "Another app\nPayment successful\nAmount: Rs 350.00\nReference: AB12345678",
                "Pay with MCB Juice today.\nInstant confirmation, no cash needed!",
                "Orange juice 2 for Rs 60"
            })
    void anythingElseIsRefused(String text) {
        List<TextLine> lines = PaymentText.lines(text);
        assertEquals(Optional.empty(), PaymentText.read(lines, TODAY, Instant.EPOCH));
    }

    @Test
    void aReceiptThatWasPaidWithJuiceStaysAReceipt() {
        String text = "Corner shop\nTea  20.00\nTOTAL  20.00\nMCB Juice  20.00";
        Draft draft = PaymentText.read(PaymentText.lines(text), TODAY, Instant.EPOCH).orElseThrow();
        assertEquals(Source.RECEIPT, draft.source());
        assertEquals(PaidWith.JUICE, draft.paidWith());
    }

    /** Whatever the letters are, it is refused, asked, or right. */
    @Test
    void damagedTextIsNeverReadAsAnotherAmount() {
        Random random = new Random(12);
        for (int i = 0; i < 50_000; i++) {
            StringBuilder text = new StringBuilder(SHOP);
            for (int hit = random.nextInt(6); hit >= 0; hit--) {
                int place = random.nextInt(text.length());
                if (text.charAt(place) != '\n') {
                    text.setCharAt(place, '?');
                }
            }
            Optional<Money> amount = read(text.toString()).flatMap(JuicePayment::amount);
            assertTrue(amount.isEmpty() || amount.get().cents() == 128_550, text.toString());
        }
    }

    private static Optional<JuicePayment> read(String text) {
        List<TextLine> lines = PaymentText.lines(text);
        return JuicePayment.read(lines, TODAY);
    }

    private static Object id(String text) {
        return read(text).orElseThrow().toDraft(TODAY, Instant.EPOCH).id();
    }
}
