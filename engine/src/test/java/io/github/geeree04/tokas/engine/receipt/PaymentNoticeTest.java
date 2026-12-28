package io.github.geeree04.tokas.engine.receipt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.inbox.Draft;
import io.github.geeree04.tokas.engine.inbox.Source;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** All notifications, shops and names are made up. */
class PaymentNoticeTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 2, 10);
    private static final Instant SHOWN = Instant.parse("2027-02-10T05:00:00Z");

    /** An empty amount means that it has to be asked. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            You paid Rs 350.00 at Corner Taxi. Available balance: Rs 9,999.00            | Rs 350      | TRANSPORT | BANK | Corner Taxi
            Purchase of MUR 1,285.50 at CORNER SUPERMARKET on card ending 0000           | Rs 1,285.50 | FOOD      | CARD | Corner supermarket
            Rs 240 debited from your account, new balance Rs 1,000                       | Rs 240      |           | BANK | ''
            You have sent Rs 350 to Ana Example (5000 0000)                              | Rs 350      |           | BANK | ''
            Achat de 99,50 Rs chez Boulangerie du Coin le 10/02/2027. Solde : 900,00 Rs  | Rs 99.50    |           | BANK | Boulangerie du Coin
            Payment successful. Rs 60 with your card, total Rs 65                        |             |           | CARD | ''
            """)
    void paymentsAreRead(
            String text, String amount, Category category, PaidWith paidWith, String note) {
        Draft draft = read("My bank", text).orElseThrow();
        assertEquals(amount, Optional.ofNullable(draft.amount()).map(m -> m.format()).orElse(null));
        assertEquals(EntryKind.EXPENSE, draft.kind());
        assertEquals(category, draft.category());
        assertEquals(paidWith, draft.paidWith());
        assertEquals(note, draft.note());
        assertEquals(Source.NOTIFICATION, draft.source());
        assertEquals(TODAY, draft.day());
    }

    @Test
    void cashFromTheAtmOnlyChangesPlace() {
        Draft draft = read("My bank", "Withdrawal of Rs 1,000 at ATM Example Road").orElseThrow();
        assertEquals(EntryKind.TO_CASH, draft.kind());
        assertEquals("", draft.note());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "", "Happy birthday", "You have a new message",
                "Your payment of Rs 350 failed", "Payment of Rs 350 is pending",
                "You have received Rs 350 from Ana Example", "Your account was credited with Rs 350",
                "Your code is 123456 for the payment of Rs 350", "Never share your OTP. Paid Rs 350?",
                "Spend Rs 500 and get a discount of Rs 50 on your next purchase",
                "Reminder: payment of Rs 1,140 to be made", "Your bill of Rs 1,140 is ready",
                "Ana Example requests a payment of Rs 350", "Rs 350 refunded for your purchase",
                "Paiement de Rs 350 refusé", "Vous avez reçu un virement de Rs 350",
                "You paid 350 points", "Available balance: Rs 9,999"
            })
    void everythingElseIsLeftOut(String text) {
        assertEquals(Optional.empty(), read("My bank", text));
    }

    @Test
    void spacesThatDoNotBreakAreSpacesToo() {
        String text = "You paid Rs 1 285.50 at Corner Shop. Balance: Rs 9 999";
        Draft draft = read("My bank", text.replace(' ', '\u00a0')).orElseThrow();
        assertEquals("Rs 1,285.50", draft.amount().format());
        assertEquals("Corner Shop", draft.note());
    }

    @Test
    void theNameOfAPersonIsNotKept() {
        Draft draft = read("My bank", "You transferred Rs 350 to Ana Example").orElseThrow();
        assertFalse(draft.toString().contains("Ana"));
    }

    @Test
    void theNameOfTheAppCanSayHowItWasPaid() {
        assertEquals(PaidWith.JUICE, read("Juice", "You paid Rs 350").orElseThrow().paidWith());
    }

    @Test
    void aNotificationThatIsShownAgainIsTheSameDraft() {
        String text = "You paid Rs 40 at Corner Bus";
        assertEquals(id(text, SHOWN), id(text, SHOWN));
        // Two buses on one day are two payments.
        assertNotEquals(id(text, SHOWN), id(text, SHOWN.plusSeconds(3_600)));
        String withCode = text + ". Ref: AB12345678";
        assertEquals(id(withCode, SHOWN), id(withCode, SHOWN.plusSeconds(3_600)));
    }

    private static Object id(String text, Instant shownAt) {
        return PaymentNotice.read("My bank", "", text, shownAt, TODAY, SHOWN).orElseThrow().id();
    }

    private static Optional<Draft> read(String app, String text) {
        return PaymentNotice.read(app, "", text, SHOWN, TODAY, SHOWN);
    }
}
