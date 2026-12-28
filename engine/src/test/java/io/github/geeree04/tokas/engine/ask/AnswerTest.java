package io.github.geeree04.tokas.engine.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.EntryKind;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnswerTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 3, 20);

    private final List<Entry> entries =
            List.of(
                    income("2027-01-31", 30_000, "Salary"),
                    income("2027-02-28", 30_000, "Salary"),
                    saving(EntryKind.TO_SAVINGS, "2027-02-28", 5_000),
                    saving(EntryKind.FROM_SAVINGS, "2027-03-02", 1_500),
                    expense("2027-01-10", 60, Category.TRANSPORT, PaidWith.CASH, "Taxis to town"),
                    expense("2027-01-12", 400, Category.FOOD, PaidWith.JUICE, "Groceries"),
                    expense("2027-02-03", 40, Category.TRANSPORT, PaidWith.CASH, "Bus"),
                    expense("2027-02-05", 900, Category.SHOPPING, PaidWith.CARD, "Shoes"),
                    expense("2027-03-04", 300, Category.TRANSPORT, PaidWith.JUICE, "Taxi"),
                    expense("2027-03-05", 100, Category.FOOD, PaidWith.CASH, "Lunch"));

    @Test
    void theSumIsExact() {
        assertEquals(Money.rupees(400), ask("How much did I spend this month?").amount());
        assertEquals(Money.rupees(300), ask("Spent on transport this month").amount());
        assertEquals(Money.rupees(360), ask("How much have I spent on taxis ever?").amount());
        assertEquals(Money.rupees(200), ask("How much did I pay in cash this year?").amount());
        assertEquals(Money.rupees(60_000), ask("How much did I earn this year?").amount());
    }

    @Test
    void savingsCountBothWays() {
        assertEquals(Money.rupees(3_500), ask("How much did I save this year?").amount());
        assertEquals(Money.rupees(-1_500), ask("How much did I save this month?").amount());
    }

    @Test
    void whatIsKeptIsWhatWasNotSpent() {
        assertEquals(Money.rupees(29_060), ask("How much did I keep in February?").amount());
    }

    /** 30,000 - 940 - 5,000 in February, and 1,500 from savings less 400 in March. */
    @Test
    void whatIsLeftIsTheSameAsOnTheHomeScreen() {
        assertEquals(Money.rupees(24_060), ask("What was left in February?").amount());
        assertEquals(Money.rupees(1_100), ask("How much have I got left?").amount());
    }

    @Test
    void theAnswerShowsWhatItWasMadeFrom() {
        Answer taxis = ask("How often did I take a taxi this year?");
        assertEquals(2, taxis.entries().size());
        assertEquals("Taxi", taxis.entries().get(0).note());
    }

    @Test
    void theLargestAndTheLatest() {
        assertEquals("Shoes", only(ask("What was my biggest expense this year?")).note());
        assertEquals(LocalDate.of(2027, 2, 3), only(ask("When did I last take the bus?")).day());
    }

    /** 460 + 940 + 400 in three months. */
    @Test
    void aMonthOnAverageCountsFromTheFirstEntry() {
        assertEquals(Money.rupees(600), ask("How much do I spend on average per month?").amount());
        assertEquals(new Money(13_333), ask("Average on transport per month?").amount());
    }

    @Test
    void nothingWrittenDownIsNotTheSameAsNothingSpent() {
        assertFalse(ask("How much did I spend in March 2026?").isKnown(), "before the first entry");
        assertFalse(ask("How much did I spend on the gym?").isKnown(), "never written down");
        assertFalse(ask("When did I last pay for the gym?").isKnown());

        Answer noBus = ask("How much did I spend on the bus this month?");
        assertTrue(noBus.isKnown(), "buses are written down, but none this month");
        assertEquals(Money.ZERO, noBus.amount());
    }

    @Test
    void aQuestionThatMakesNoSenseCannotBeBuilt() {
        assertThrows(
                IllegalArgumentException.class,
                () -> question(Question.Measure.MONEY_IN, Category.FOOD, TODAY));
        assertThrows(
                IllegalArgumentException.class,
                () -> question(Question.Measure.SPENT, Category.FOOD, TODAY.plusDays(1)));
    }

    private static Question question(Question.Measure measure, Category category, LocalDate from) {
        return new Question(measure, category, null, List.of(), from, TODAY);
    }

    private Answer ask(String text) {
        return Answer.to(new PlainQuestions(entries).read(text, TODAY).orElseThrow(), entries);
    }

    private static Entry only(Answer answer) {
        assertEquals(1, answer.entries().size());
        return answer.entries().get(0);
    }

    private static Entry income(String day, long rupees, String note) {
        return Entry.income(Money.rupees(rupees), LocalDate.parse(day), note, Instant.EPOCH);
    }

    private static Entry saving(EntryKind kind, String day, long rupees) {
        return kind == EntryKind.TO_SAVINGS
                ? Entry.toSavings(Money.rupees(rupees), LocalDate.parse(day), "", Instant.EPOCH)
                : Entry.fromSavings(Money.rupees(rupees), LocalDate.parse(day), "", Instant.EPOCH);
    }

    private static Entry expense(
            String day, long rupees, Category category, PaidWith paidWith, String note) {
        return Entry.expense(
                Money.rupees(rupees), LocalDate.parse(day), category, paidWith, note,
                Instant.EPOCH);
    }
}
