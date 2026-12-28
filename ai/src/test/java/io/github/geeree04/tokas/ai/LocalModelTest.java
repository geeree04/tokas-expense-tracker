package io.github.geeree04.tokas.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The real requests, sent to a small server on this computer that answers like Ollama. */
class LocalModelTest {

    private final List<String> asked = new ArrayList<>();
    private HttpServer ollama;
    private String installed = "{\"name\":\"tiny:1b\"},{\"name\":\"qwen3.5:4b\"}";
    private String answer = "How much did I spend on taxi last month?";
    private int status = 200;

    @BeforeEach
    void start() throws IOException {
        ollama = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        ollama.createContext("/api/tags", line -> send(line, "{\"models\":[" + installed + "]}"));
        ollama.createContext(
                "/api/chat",
                line -> {
                    asked.add(new String(line.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    send(
                            line,
                            "{\"message\":{\"role\":\"assistant\",\"content\":"
                                    + LocalModel.quoted(answer) + "},\"done\":true}");
                });
        ollama.start();
    }

    @AfterEach
    void stop() {
        ollama.stop(0);
    }

    @Test
    void theQuestionComesBackInSimpleWords() {
        assertEquals(
                Optional.of("How much did I spend on taxi last month?"), ask("Cabs, \"how\" bad?"));
        assertEquals(1, asked.size());
        assertTrue(asked.get(0).contains("\"model\":\"qwen3.5:4b\""), asked.get(0));
        assertTrue(asked.get(0).contains("Cabs, \\\"how\\\" bad?"), asked.get(0));
    }

    @Test
    void noneMeansNoIdea() {
        answer = "NONE";
        assertEquals(Optional.empty(), ask("What is the weather?"));
    }

    @Test
    void aModelThatIsTooSmallIsNotAsked() {
        installed = "{\"name\":\"tiny:1b\"}";
        assertEquals(Optional.empty(), ask("Cabs?"));
        assertEquals(List.of(), asked);
    }

    @Test
    void troubleIsTheSameAsNoModel() {
        status = 500;
        assertEquals(Optional.empty(), ask("Cabs?"));
        ollama.stop(0);
        assertEquals(Optional.empty(), ask("Cabs?"));
    }

    @Test
    void lettersSurviveTheTrip() {
        String text = "J'ai dépensé \"combien\" \\ hier ?";
        String quoted = LocalModel.quoted(text);
        assertEquals(text, LocalModel.plain(quoted.substring(1, quoted.length() - 1)));
        assertEquals("é a", LocalModel.plain("\\u00e9\\na"));
        assertFalse(LocalModel.quoted("a\nb").contains("\n"));
    }

    private Optional<String> ask(String question) {
        URI address = URI.create("http://127.0.0.1:" + ollama.getAddress().getPort());
        return new LocalModel(address).inSimpleWords(question);
    }

    private void send(HttpExchange line, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        line.sendResponseHeaders(status, body.length);
        line.getResponseBody().write(body);
        line.close();
    }
}
