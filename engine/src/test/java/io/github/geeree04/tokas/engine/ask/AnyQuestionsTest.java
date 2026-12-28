package io.github.geeree04.tokas.engine.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AnyQuestionsTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 2, 17);

    private final PlainQuestions plain =
            new PlainQuestions(
                    List.of(
                            Entry.expense(
                                    Money.rupees(300), TODAY, Category.TRANSPORT, PaidWith.CASH,
                                    "Taxi", Instant.EPOCH)));
    private final List<String> askedModel = new ArrayList<>();

    @Test
    void theModelIsOnlyAskedWhenTheRulesAreNotEnough() {
        assertTrue(read("How much did I spend on taxis?", "nonsense").isPresent());
        assertEquals(List.of(), askedModel);
    }

    @Test
    void simplerWordsAreReadByTheSameRules() {
        Question question =
                read("Cabs again, how bad was it last month?", "How much did I spend on taxi last month?")
                        .orElseThrow();
        assertEquals(List.of("taxi"), question.words());
        assertEquals(LocalDate.of(2027, 1, 1), question.from());
        assertEquals(List.of("Cabs again, how bad was it last month?"), askedModel);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "You spent Rs 300 on taxis.",
                "I don't know",
                "How much did I spend on boats this month?",
                "How much did I spend in the last 6 months?",
            })
    void whatTheModelMakesUpIsNotUsed(String simple) {
        assertEquals(Optional.empty(), read("Cabs again, how bad was it?", simple));
    }

    /** All of these came from a real model. */
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Taxis again, how bad was it last month?|How much did I spend on transport last month?",
                "Give me my taxi total for this year|How much did I spend on taxi in total?",
                "Taxi to the airport, how much?|How much did I spend on taxi today?",
                "Is my spending normal?|How much did I spend on food this month?",
                "My usual payments, please|How much did I spend by card this month?",
            })
    void aModelMayNotChangeWhatIsAsked(String text, String simple) {
        assertEquals(Optional.empty(), read(text, simple));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Damage at the shops in January?|How much did I spend on shopping in January?",
                "Juice payments, how bad last month?|How much did I spend with juice last month?",
                "Lunch, how bad this month?|How much did I spend on food this month?",
                "The last days, how bad?|How much did I spend this week?",
            })
    void otherwiseItMayHelp(String text, String simple) {
        assertTrue(read(text, simple).isPresent());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Everything except taxis, how bad was it?",
                "Which day costs me most?",
                "Where will my money go next month?",
                "Taxis or food, what took most?",
                "",
            })
    void aModelIsNotAskedWhatItWouldGetWrong(String text) {
        assertEquals(Optional.empty(), read(text, "How much did I spend this month?"));
        assertEquals(List.of(), askedModel);
    }

    @Test
    void withoutAModelOnlyTheRulesCount() {
        AnyQuestions questions = new AnyQuestions(plain, Rephraser.NONE);
        assertEquals(Optional.empty(), questions.read("Cabs again, how bad was it?", TODAY));
    }

    private Optional<Question> read(String text, String simple) {
        Rephraser model =
                question -> {
                    askedModel.add(question);
                    return Optional.of(simple);
                };
        return new AnyQuestions(plain, model).read(text, TODAY);
    }
}
