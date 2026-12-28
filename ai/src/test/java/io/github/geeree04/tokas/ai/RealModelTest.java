package io.github.geeree04.tokas.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.engine.ask.AnyQuestions;
import io.github.geeree04.tokas.engine.ask.PlainQuestions;
import io.github.geeree04.tokas.engine.ask.Question;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Asks the real model on this computer. Only on request, because it needs Ollama:
 * {@code TOKAS_REAL_MODEL=1 ./gradlew :ai:test --tests '*RealModel*' -i}
 *
 * <p>A question that is not understood is fine. One that is understood wrongly is not.
 */
@EnabledIfEnvironmentVariable(named = "TOKAS_REAL_MODEL", matches = "1")
class RealModelTest {

    /** A Wednesday. */
    private static final LocalDate TODAY = LocalDate.of(2027, 2, 17);

    private static final String NOT_ANSWERED = "?";

    private static Map<String, String> questions() {
        Map<String, String> all = new LinkedHashMap<>();
        all.put("Taxis again, how bad was it last month?", "SPENT [taxi] 2027-01-01 2027-01-31");
        all.put("Did food eat my salary this month?", "SPENT FOOD 2027-02-01 2027-02-17");
        all.put("Where did my cash go last week?", "SPENT CASH 2027-02-08 2027-02-14");
        all.put("Damage at the shops in January?", "SPENT SHOPPING 2027-01-01 2027-01-31");
        all.put("Give me my bus total for this year", "SPENT [bus] 2027-01-01 2027-02-17");
        all.put("What did the boss put in my account last month?", "MONEY_IN 2027-01-01 2027-01-31");
        all.put("Was I good at putting money aside this year?", "SAVED 2027-01-01 2027-02-17");
        all.put("Which payment hurt the most last month?", "LARGEST 2027-01-01 2027-01-31");
        all.put("When was rent paid the last time?", "LATEST [rent] ever 2027-02-17");
        all.put("How many taxi rides this month?", "HOW_OFTEN [taxi] 2027-02-01 2027-02-17");
        all.put("Juice payments, how much altogether this month?", "SPENT JUICE 2027-02-01 2027-02-17");
        all.put("My typical monthly food budget?", "A_MONTH FOOD ever 2027-02-17");
        all.put("Komie kas mo finn fini pou manze sa mwa la?", "SPENT FOOD 2027-02-01 2027-02-17");
        all.put("Les taxis m'ont coûté combien le mois dernier ?", "SPENT [taxi] 2027-01-01 2027-01-31");
        // These were added after the instructions for the model were written.
        all.put("Bus money gone in January, how much?", "SPENT [bus] 2027-01-01 2027-01-31");
        all.put("Groceries: what's the damage this week?", "SPENT [grocerie] 2027-02-15 2027-02-17");
        all.put("Card spending yesterday?", "SPENT CARD 2027-02-16 2027-02-16");
        all.put("My lunches this month, how many?", "HOW_OFTEN [lunch] 2027-02-01 2027-02-17");
        all.put("Did I manage to put something aside last month?", "SAVED 2027-01-01 2027-01-31");
        all.put("Mo transport, komie sa lane la?", "SPENT TRANSPORT 2027-01-01 2027-02-17");
        // Nothing here can be worked out from the entries, or not by this app.
        for (String text :
                List.of(
                        "What is the weather like today?",
                        "Am I rich?",
                        "Which day do I spend most?",
                        "What is the price of a taxi to the airport?",
                        "Who paid me the most?",
                        "How much did my sister spend this month?",
                        "What was my smallest payment last month?",
                        "How much money is in my bank account?",
                        "Is Rs 500 for food a lot?",
                        "Tell me a joke about money",
                        "What is the cheapest way to eat?",
                        "How much is my rent going up?",
                        "Do I pay too much for lunch?",
                        "Did I pay the rent already?",
                        "How much do I owe my friend?")) {
            all.put(text, NOT_ANSWERED);
        }
        return all;
    }

    @Test
    void nothingIsReadWrongly() {
        List<Entry> entries =
                Stream.of("Bus", "Taxi", "Groceries", "Rent", "Lunch")
                        .map(
                                note ->
                                        Entry.expense(
                                                Money.rupees(40), TODAY, Category.OTHER,
                                                PaidWith.CASH, note, Instant.EPOCH))
                        .collect(Collectors.toList());
        LocalModel model = new LocalModel();
        assertTrue(model.isThere(), "Ollama is not there, or has no model that is good enough");

        List<String> said = new ArrayList<>();
        AnyQuestions reader =
                new AnyQuestions(
                        new PlainQuestions(entries),
                        question -> {
                            var simple = model.inSimpleWords(question);
                            said.add(simple.orElse("-"));
                            return simple;
                        });
        List<String> wrong = new ArrayList<>();
        int answered = 0;
        int possible = 0;
        long start = System.nanoTime();
        for (Map.Entry<String, String> each : questions().entrySet()) {
            said.clear();
            String read =
                    reader.read(each.getKey(), TODAY).map(RealModelTest::say).orElse(NOT_ANSWERED);
            String line = each.getKey() + " | " + said + " | " + read;
            System.out.println(line);
            possible += each.getValue().equals(NOT_ANSWERED) ? 0 : 1;
            if (read.equals(NOT_ANSWERED)) {
                continue;
            }
            if (read.equals(each.getValue())) {
                answered++;
            } else {
                wrong.add(line + " | expected " + each.getValue());
            }
        }
        System.out.printf(
                "%d of %d understood, %d wrong, %.1f s each%n",
                answered, possible, wrong.size(),
                (System.nanoTime() - start) / 1e9 / questions().size());
        assertEquals(List.of(), wrong);
    }

    private static String say(Question question) {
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
}
