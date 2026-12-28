package io.github.geeree04.tokas.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The real requests, sent to a small server on this computer that answers like Google Drive. It
 * is strict: whatever Google's documentation does not allow is refused.
 */
class DriveCloudTest extends CloudContract implements DriveCloud.Access {

    private record Stored(String name, byte[] content) {}

    private final Map<String, Stored> files = new LinkedHashMap<>();
    private final List<String> endedTokens = new ArrayList<>();
    private HttpServer google;
    private DriveCloud cloud;
    private int signIns = 1;
    private int refusal;
    private String refusalText = "";

    @BeforeEach
    void start() throws IOException {
        google = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        google.createContext("/", this::answer);
        google.start();
        cloud = new DriveCloud(this, address());
    }

    @AfterEach
    void stop() {
        google.stop(0);
    }

    @Override
    Cloud cloud() {
        return cloud;
    }

    @Override
    public String token() {
        return "made-up-" + signIns;
    }

    @Override
    public void ended(String token) {
        endedTokens.add(token);
        signIns++;
    }

    @Test
    void manyFilesComeInPages() {
        for (int i = 0; i < 7; i++) {
            cloud.create("device-" + i, new byte[] {(byte) i});
        }
        assertEquals(7, cloud.list().size());
    }

    @Test
    void anEndedTokenIsRenewedOnce() {
        files.put("a", new Stored("device-a", new byte[0]));
        signIns = 0;
        assertEquals(1, cloud.list().size());
        assertEquals(List.of("made-up-0"), endedTokens);

        signIns = -5;
        assertReason(SyncException.Reason.SIGN_IN);
    }

    @Test
    void refusalsAreToldApart() {
        refuse(403, "{\"error\":{\"errors\":[{\"reason\":\"storageQuotaExceeded\"}]}}");
        assertReason(SyncException.Reason.FULL);
        refuse(403, "{\"error\":{\"errors\":[{\"reason\":\"userRateLimitExceeded\"}]}}");
        assertReason(SyncException.Reason.OFFLINE);
        refuse(429, "");
        assertReason(SyncException.Reason.OFFLINE);
        refuse(503, "");
        assertReason(SyncException.Reason.OFFLINE);
        refuse(403, "{\"error\":{\"errors\":[{\"reason\":\"insufficientPermissions\"}]}}");
        assertReason(SyncException.Reason.SIGN_IN);
        refuse(404, "");
        assertReason(SyncException.Reason.FAILED);
    }

    @Test
    void withoutInternetItSaysSo() {
        google.stop(0);
        assertReason(SyncException.Reason.OFFLINE);
    }

    @Test
    void theTokenIsNotSentAnywhereElse() throws IOException {
        List<String> seen = new ArrayList<>();
        HttpServer other =
                HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        other.createContext("/", exchange -> {
            seen.add(exchange.getRequestURI().toString());
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        other.start();
        try {
            google.removeContext("/");
            google.createContext("/", exchange -> {
                exchange.getResponseHeaders()
                        .set("Location", "http://localhost:" + other.getAddress().getPort() + "/");
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
            });
            assertReason(SyncException.Reason.FAILED);
            assertTrue(seen.isEmpty());
        } finally {
            other.stop(0);
        }
    }

    private void refuse(int status, String text) {
        refusal = status;
        refusalText = text;
    }

    private void assertReason(SyncException.Reason reason) {
        SyncException wrong = assertThrows(SyncException.class, cloud::list);
        assertEquals(reason, wrong.reason());
    }

    private URI address() {
        return URI.create(
                "http://" + google.getAddress().getAddress().getHostAddress() + ":"
                        + google.getAddress().getPort());
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            byte[] body = exchange.getRequestBody().readAllBytes();
            String method = exchange.getRequestMethod();
            String override = exchange.getRequestHeaders().getFirst("X-HTTP-Method-Override");
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getQuery();
            if (refusal != 0) {
                send(exchange, refusal, refusalText.getBytes(StandardCharsets.UTF_8));
            } else if (!("Bearer made-up-1")
                    .equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                send(exchange, 401, new byte[0]);
            } else if (method.equals("GET") && path.equals("/drive/v3/files")) {
                send(exchange, 200, list(query).getBytes(StandardCharsets.UTF_8));
            } else if (method.equals("GET") && query.equals("alt=media")) {
                send(exchange, 200, files.get(id(path)).content());
            } else if (path.equals("/upload/drive/v3/files") && override == null) {
                create(exchange.getRequestHeaders().getFirst("Content-Type"), body);
                send(exchange, 200, "{}".getBytes(StandardCharsets.UTF_8));
            } else if ("PATCH".equals(override) && query.equals("uploadType=media")) {
                files.computeIfPresent(id(path), (id, old) -> new Stored(old.name(), body));
                send(exchange, 200, "{}".getBytes(StandardCharsets.UTF_8));
            } else {
                send(exchange, 400, new byte[0]);
            }
        }
    }

    /** At most three at a time, and with line breaks like the real one. */
    private String list(String query) {
        assertTrue(query.contains("spaces=appDataFolder"));
        int from =
                query.contains("pageToken=")
                        ? Integer.parseInt(query.replaceAll(".*pageToken=", ""))
                        : 0;
        List<String> page = new ArrayList<>();
        List<String> ids = List.copyOf(files.keySet());
        for (int i = from; i < Math.min(ids.size(), from + 3); i++) {
            page.add(
                    "    {\n      \"id\": \"" + ids.get(i) + "\",\n      \"name\": \""
                            + files.get(ids.get(i)).name() + "\"\n    }");
        }
        String next =
                from + 3 < ids.size() ? "  \"nextPageToken\": \"" + (from + 3) + "\",\n" : "";
        return "{\n" + next + "  \"files\": [\n" + String.join(",\n", page) + "\n  ]\n}\n";
    }

    private void create(String type, byte[] body) {
        assertTrue(type.startsWith("multipart/related; boundary="));
        String line = "\r\n--" + type.substring(type.indexOf('=') + 1);
        // One character for each byte, so that nothing in the content is lost.
        String[] parts =
                ("\r\n" + new String(body, StandardCharsets.ISO_8859_1))
                        .split(Pattern.quote(line), -1);
        assertEquals(4, parts.length);
        assertEquals("--\r\n", parts[3]);
        String about = parts[1].substring(parts[1].indexOf("\r\n\r\n") + 4);
        assertTrue(about.contains("\"parents\":[\"appDataFolder\"]"));
        String name = about.replaceAll(".*\"name\":\"([^\"]*)\".*", "$1");
        String content = parts[2].substring(parts[2].indexOf("\r\n\r\n") + 4);
        files.put(
                "id_" + files.size() + "-x",
                new Stored(name, content.getBytes(StandardCharsets.ISO_8859_1)));
    }

    private static String id(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static void send(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        exchange.getResponseBody().write(body);
    }
}
