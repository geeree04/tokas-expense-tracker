package io.github.geeree04.tokas.engine.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PlainQuestionsTest {

    /** A Wednesday. */
    private static final LocalDate TODAY = LocalDate.of(2027, 2, 17);

    private final PlainQuestions reader =
            new PlainQuestions(
                    Stream.of("Bus", "Taxi", "Dholl puri", "Groceries", "Rent", "Corner Shop")
                            .map(PlainQuestionsTest::entry)
                            .collect(Collectors.toList()));

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "How much did I spend this month?|SPENT 2027-02-01 2027-02-17",
                "how much did i spend|SPENT 2027-02-01 2027-02-17",
                "How much did I spend on food last month?|SPENT FOOD 2027-01-01 2027-01-31",
                "What did I spend on bus this year?|SPENT [bus] 2027-01-01 2027-02-17",
                "How much have I paid for taxis in January?|SPENT [taxi] 2027-01-01 2027-01-31",
                "Money spent on groceries in December|SPENT [grocerie] 2026-12-01 2026-12-31",
                "spent yesterday|SPENT 2027-02-16 2027-02-16",
                "What did I spend today?|SPENT 2027-02-17 2027-02-17",
                "How much did I spend last week?|SPENT 2027-02-08 2027-02-14",
                "spending this week|SPENT 2027-02-15 2027-02-17",
                "How much did I spend in the last 7 days?|SPENT 2027-02-11 2027-02-17",
                "How much did I spend in the last three months?|SPENT 2026-12-01 2027-02-17",
                "How much did I spend since November?|SPENT 2026-11-01 2027-02-17",
                "How much did I spend in March 2026?|SPENT 2026-03-01 2026-03-31",
                "How much did I spend in 2026?|SPENT 2026-01-01 2026-12-31",
                "How much did I pay in cash this month?|SPENT CASH 2027-02-01 2027-02-17",
                "How much did I pay with Juice last month?|SPENT JUICE 2027-01-01 2027-01-31",
                "How much did I spend on shopping by card?|SPENT SHOPPING CARD 2027-02-01 2027-02-17",
                "How much did I spend on the gym?|SPENT [gym] 2027-02-01 2027-02-17",
                "How much did I earn last year?|MONEY_IN 2026-01-01 2026-12-31",
                "How much money came in this month?|MONEY_IN 2027-02-01 2027-02-17",
                "How much did I save this year?|SAVED 2027-01-01 2027-02-17",
                "How much did I keep in January?|KEPT 2027-01-01 2027-01-31",
                "What is left this month?|LEFT 2027-02-01 2027-02-17",
                "How often did I take the bus last month?|HOW_OFTEN [bus] 2027-01-01 2027-01-31",
                "How many times did I buy dholl puri?|HOW_OFTEN [dholl, puri] 2027-02-01 2027-02-17",
                "What was my biggest expense last month?|LARGEST 2027-01-01 2027-01-31",
                "What was the most expensive thing this year?|LARGEST 2027-01-01 2027-02-17",
                "When did I last pay rent?|LATEST [rent] ever 2027-02-17",
                "When was my last taxi?|LATEST [taxi] ever 2027-02-17",
                "How much do I spend on average per month?|A_MONTH ever 2027-02-17",
                "What do I usually spend on food?|A_MONTH FOOD ever 2027-02-17",
                "How much have I spent on taxis in total?|SPENT [taxi] ever 2027-02-17",
                "Tell me how much I spent on going out in August|SPENT GOING_OUT 2026-08-01 2026-08-31",
                "How much did I spend on going out?|SPENT GOING_OUT 2027-02-01 2027-02-17",
                "How much have I got left?|LEFT 2027-02-01 2027-02-17",
                "How much do I have left to spend?|LEFT 2027-02-01 2027-02-17",
                "Food last month|SPENT FOOD 2027-01-01 2027-01-31",
                "How much on taxis?|SPENT [taxi] 2027-02-01 2027-02-17",
                "How much did I spend in May?|SPENT 2026-05-01 2026-05-31",
                "Combien j'ai dépensé ce mois ?|SPENT 2027-02-01 2027-02-17",
                "Combien j'ai dépensé pour la nourriture en janvier ?|SPENT FOOD 2027-01-01 2027-01-31",
                "Komye mo finn depanse pou bis sa mwa la?|SPENT [bis] 2027-02-01 2027-02-17",
            })
    void theUsualQuestionsAreUnderstood(String text, String expected) {
        assertEquals(expected, reader.read(text, TODAY).map(this::say).orElse("?"));
    }

    /** A wrong answer is worse than none. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "hello",
                "What is the weather?",
                "How much did I not spend on food?",
                "How much did I spend on everything except food?",
                "Did I spend more than last month?",
                "How much will I spend next month?",
                "How much should I spend on food?",
                "Why did I spend so much?",
                "How much did my brother spend?",
                "How much food did I save?",
                "Can I afford a new phone?",
                "How much did I spend on food and transport?",
                "How much did I spend on Mondays?",
                "How much did I spend before March?",
                "How much did I spend between January and March?",
                "What was my smallest expense?",
                "How much did I spend in March 2030?",
                "How much may I spend?",
                "How much did I spend on the 25th?",
                "How much did I spend in the last 0 days?",
                "total",
            })
    void whatIsNotFullyUnderstoodIsLeft(String text) {
        assertEquals("?", reader.read(text, TODAY).map(this::say).orElse("?"));
    }

    private String say(Question question) {
        List<String> parts = new ArrayList<>(List.of(question.measure().name()));
        if (question.category() != null) {
            parts.add(question.category().name());
        }
        if (question.paidWith() != null) {
            parts.add(question.paidWith().name());
        }
        if (!question.words().isEmpty()) {
            parts.add(question.words().toString());
        }
        parts.add(question.from() == null ? "ever" : question.from().toString());
        parts.add(question.to().toString());
        return String.join(" ", parts);
    }

    private static Entry entry(String note) {
        return Entry.expense(
                Money.rupees(40), TODAY, Category.OTHER, PaidWith.CASH, note, Instant.EPOCH);
    }
}
