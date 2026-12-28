package io.github.geeree04.tokas.ai;

import io.github.geeree04.tokas.engine.ask.Rephraser;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An AI model that runs on this computer, in the free program Ollama. The question never leaves the
 * computer. Without Ollama, or without a model that is good enough, nothing happens.
 */
public final class LocalModel implements Rephraser {

    private static final URI OLLAMA = URI.create("http://127.0.0.1:11434");
    private static final int PATIENCE_TO_FIND = 1_000;
    private static final int PATIENCE_TO_ANSWER = 60_000;
    private static final int LARGEST_ANSWER = 1_000_000;
    private static final int OK = 200;

    /** The best first. Smaller models got too many questions wrong. */
    private static final List<String> GOOD_ENOUGH =
            List.of("qwen3.5:4b", "qwen3.5:9b", "qwen3.5:latest", "qwen3:4b", "qwen3:8b", "qwen3:latest");

    private static final String TASK =
            """
            You rewrite a question about a person's own money into one simple English question. \
            You never answer it.
            Keep the exact thing that is asked about. Taxi stays taxi, never transport. Rent stays \
            rent, never bills.
            Keep the exact time. If no time is given, add none.
            The simple question starts with one of these:
            How much did I spend
            How much did I earn
            How much did I save
            How much did I keep
            How many times did I pay
            What was my biggest expense
            When did I last pay
            How much do I spend on average per month
            After that it may have: on a thing, in cash, with juice, by card, a time.
            Juice is an app for paying, not a drink. "Keep" is money that was not spent.
            If the question is not about the person's own past payments, or if it asks for something \
            that these beginnings cannot ask, write only: NONE
            """;

    /** Shows the model what is meant. None of these are in the tests with the real model. */
    private static final List<String> EXAMPLES =
            List.of(
                    "Petrol, was it a lot last week?", "How much did I spend on petrol last week?",
                    "Cinema visits this year?", "How many times did I pay for cinema this year?",
                    "What went out by card yesterday?", "How much did I spend by card yesterday?",
                    "Juice total for March?", "How much did I spend with juice in March?",
                    "Clothes, what did they cost me?", "How much did I spend on clothes?",
                    "Combien de pain en avril ?", "How much did I spend on bread in April?",
                    "Is a bus ticket expensive?", "NONE",
                    "Which shop is the best?", "NONE",
                    "Internet bill, when was that?", "When did I last pay for internet?");

    private static final Pattern NAME = field("name");
    private static final Pattern CONTENT = field("content");

    private final URI ollama;

    public LocalModel() {
        this(OLLAMA);
    }

    /** For tests, with a stand-in for Ollama. */
    LocalModel(URI ollama) {
        this.ollama = ollama;
    }

    @Override
    public Optional<String> inSimpleWords(String question) {
        try {
            Optional<String> model = model();
            if (model.isEmpty()) {
                return Optional.empty();
            }
            String asked =
                    "{\"model\":" + quoted(model.get())
                            + ",\"stream\":false,\"think\":false,\"keep_alive\":\"2m\""
                            + ",\"options\":{\"temperature\":0,\"num_predict\":60,\"num_ctx\":2048}"
                            + ",\"messages\":[" + messages(question) + "]}";
            return first(CONTENT, ask("/api/chat", asked, PATIENCE_TO_ANSWER))
                    .map(String::strip)
                    .filter(simple -> !simple.isEmpty() && !simple.startsWith("NONE"));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Whether there is a model to ask. */
    boolean isThere() {
        try {
            return model().isPresent();
        } catch (IOException e) {
            return false;
        }
    }

    private static String messages(String question) {
        StringBuilder all = new StringBuilder(message("system", TASK));
        for (int i = 0; i < EXAMPLES.size(); i += 2) {
            all.append(',').append(message("user", EXAMPLES.get(i)));
            all.append(',').append(message("assistant", EXAMPLES.get(i + 1)));
        }
        return all.append(',').append(message("user", question)).toString();
    }

    private static String message(String role, String text) {
        return "{\"role\":\"" + role + "\",\"content\":" + quoted(text) + "}";
    }

    /** The best model that is on this computer already. Nothing is ever downloaded. */
    private Optional<String> model() throws IOException {
        List<String> installed = new ArrayList<>();
        Matcher names = NAME.matcher(ask("/api/tags", null, PATIENCE_TO_FIND));
        while (names.find()) {
            installed.add(plain(names.group(1)));
        }
        return GOOD_ENOUGH.stream().filter(installed::contains).findFirst();
    }

    private String ask(String path, String body, int patience) throws IOException {
        HttpURLConnection line =
                (HttpURLConnection) ollama.resolve(path).toURL().openConnection(Proxy.NO_PROXY);
        try {
            line.setConnectTimeout(PATIENCE_TO_FIND);
            line.setReadTimeout(patience);
            line.setInstanceFollowRedirects(false);
            if (body != null) {
                line.setDoOutput(true);
                line.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = line.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            if (line.getResponseCode() != OK) {
                throw new IOException("Ollama said " + line.getResponseCode());
            }
            try (InputStream in = line.getInputStream()) {
                return new String(in.readNBytes(LARGEST_ANSWER), StandardCharsets.UTF_8);
            }
        } finally {
            line.disconnect();
        }
    }

    private static Pattern field(String name) {
        return Pattern.compile("\"" + name + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*+)\"");
    }

    private static Optional<String> first(Pattern field, String json) {
        Matcher found = field.matcher(json);
        return found.find() ? Optional.of(plain(found.group(1))) : Optional.empty();
    }

    static String quoted(String text) {
        StringBuilder json = new StringBuilder("\"");
        for (char letter : text.toCharArray()) {
            if (letter == '"' || letter == '\\') {
                json.append('\\').append(letter);
            } else if (letter < ' ') {
                json.append(String.format("\\u%04x", (int) letter));
            } else {
                json.append(letter);
            }
        }
        return json.append('"').toString();
    }

    /** The other way round, for the text between the quotes. */
    static String plain(String json) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < json.length(); i++) {
            char letter = json.charAt(i);
            if (letter != '\\' || i + 1 == json.length()) {
                text.append(letter);
                continue;
            }
            i++;
            char next = json.charAt(i);
            if (next == 'u' && json.substring(i + 1).matches("(?s)[0-9a-fA-F]{4}.*")) {
                text.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                i += 4;
            } else {
                text.append(next == 'n' || next == 't' || next == 'r' ? ' ' : next);
            }
        }
        return text.toString();
    }
}
