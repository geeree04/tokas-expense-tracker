package io.github.geeree04.tokas.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.geeree04.tokas.store.DataKey;
import io.github.geeree04.tokas.sync.SyncException.Reason;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The whole sign-in, with a made-up person in the browser and a stand-in for Google. */
class BrowserSignInTest implements DataKey.Vault {

    private final TestClock clock = new TestClock();
    private HttpServer google;
    private byte[] kept;
    /** What the made-up person does on Google's page. */
    private Consumer<Map<String, String>> person = page -> comeBack(page, "code=made-up-code");
    private Map<String, String> page;
    private String scope = DriveCloud.SCOPE;
    private String challenge;
    private int status = 200;
    private String error = "";
    private int given;
    private int lastStatus;

    private BrowserSignIn signIn;

    @BeforeEach
    void start() throws IOException {
        google = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        google.createContext("/token", this::answer);
        google.start();
        signIn = again();
    }

    @AfterEach
    void stop() {
        google.stop(0);
    }

    private BrowserSignIn again() {
        return new BrowserSignIn(
                "made-up-client",
                this,
                uri -> {
                    page = fields(uri.getRawQuery());
                    challenge = page.get("code_challenge");
                    new Thread(() -> person.accept(page)).start();
                },
                clock,
                URI.create("http://127.0.0.1:" + google.getAddress().getPort() + "/token"));
    }

    @Test
    void signsInAndStaysSignedIn() {
        signIn.signIn();

        assertEquals(DriveCloud.SCOPE, page.get("scope"));
        assertEquals("S256", page.get("code_challenge_method"));
        assertEquals("token-1", signIn.token());
        assertEquals("token-1", signIn.token());
        assertEquals("token-2", again().token(), "after starting the app again");
    }

    @Test
    void aTokenIsRenewedBeforeItEnds() {
        signIn.signIn();
        clock.now = clock.now.plus(Duration.ofMinutes(58));
        assertEquals("token-1", signIn.token());
        clock.now = clock.now.plus(Duration.ofMinutes(2));
        assertEquals("token-2", signIn.token());
        signIn.ended("token-1");
        assertEquals("token-2", signIn.token(), "an old one ended, not this one");
        signIn.ended("token-2");
        assertEquals("token-3", signIn.token());
    }

    @Test
    void sayingNoIsNoSignIn() {
        person = asked -> comeBack(asked, "error=access_denied");
        assertReason(Reason.SIGN_IN, signIn::signIn);
        assertReason(Reason.SIGN_IN, signIn::token);
    }

    @Test
    void leavingOutThePermissionIsNoSignIn() {
        scope = "openid";
        assertReason(Reason.SIGN_IN, signIn::signIn);
        assertReason(Reason.SIGN_IN, signIn::token);
    }

    /** Another page in the browser could try to connect ToKas to the account of someone else. */
    @Test
    void anAnswerNobodyAskedForIsIgnored() {
        person =
                asked -> {
                    knock(asked, "/?state=guessed&code=someone-else");
                    assertEquals(404, lastStatus);
                    knock(asked, "/favicon.ico");
                    assertEquals(404, lastStatus);
                    knock(asked, "/?state=%zz");
                    comeBack(asked, "code=made-up-code");
                };
        signIn.signIn();
        assertEquals("token-1", signIn.token());
    }

    @Test
    void everySignInHasNewSecretWords() {
        signIn.signIn();
        Map<String, String> first = page;
        signIn.signIn();
        assertNotEquals(first.get("state"), page.get("state"));
        assertNotEquals(first.get("code_challenge"), page.get("code_challenge"));
    }

    @Test
    void waitingCanBeStopped() {
        person = asked -> signIn.cancel();
        assertReason(Reason.SIGN_IN, signIn::signIn);
    }

    @Test
    void aPermissionThatWasTakenBackNeedsANewSignIn() {
        signIn.signIn();
        status = 400;
        error = "invalid_grant";
        assertReason(Reason.SIGN_IN, again()::token);
    }

    @Test
    void aBusyOrMissingGoogleIsTriedAgainLater() {
        signIn.signIn();
        status = 503;
        assertReason(Reason.OFFLINE, again()::token);
        google.stop(0);
        assertReason(Reason.OFFLINE, again()::token);
    }

    @Test
    void anotherRefusalIsSaidWithoutTheAnswer() {
        signIn.signIn();
        status = 401;
        error = "deleted_client";
        SyncException e = assertThrows(SyncException.class, again()::token);
        assertEquals(Reason.FAILED, e.reason());
        assertTrue(e.getMessage().contains("deleted_client"));
        assertFalse(e.getMessage().contains("lasting"));
    }

    @Test
    void signingOutForgetsEverything() {
        signIn.signIn();
        signIn.signOut();
        assertReason(Reason.SIGN_IN, signIn::token);
        assertReason(Reason.SIGN_IN, again()::token);
    }

    private static void assertReason(Reason reason, Runnable work) {
        assertEquals(reason, assertThrows(SyncException.class, work::run).reason());
    }

    private void comeBack(Map<String, String> asked, String answer) {
        knock(asked, "/?state=" + asked.get("state") + "&" + answer);
        assertEquals(200, lastStatus);
    }

    private void knock(Map<String, String> asked, String path) {
        try {
            HttpURLConnection visit =
                    (HttpURLConnection)
                            new URL(asked.get("redirect_uri") + path).openConnection();
            lastStatus = visit.getResponseCode();
        } catch (IOException e) {
            lastStatus = 0;
        }
    }

    private void answer(HttpExchange exchange) throws IOException {
        Map<String, String> asked =
                fields(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        String answer;
        int code = status;
        if (status != 200) {
            answer = "{\n  \"error\": \"" + error + "\",\n  \"error_description\": \"lasting\"\n}";
        } else if (allowed(asked)) {
            given++;
            answer =
                    "{\n  \"access_token\": \"token-" + given + "\",\n  \"expires_in\": 3599,\n"
                            + (asked.containsKey("code")
                                    ? "  \"refresh_token\": \"1\\/\\/lasting\",\n" : "")
                            + "  \"scope\": \"" + scope + "\",\n  \"token_type\": \"Bearer\"\n}";
        } else {
            code = 400;
            answer = "{\"error\": \"invalid_request\"}";
        }
        byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(code, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private boolean allowed(Map<String, String> asked) {
        if (!"made-up-client".equals(asked.get("client_id"))) {
            return false;
        }
        if ("refresh_token".equals(asked.get("grant_type"))) {
            return "1//lasting".equals(asked.get("refresh_token"));
        }
        return "authorization_code".equals(asked.get("grant_type"))
                && "made-up-code".equals(asked.get("code"))
                && page.get("redirect_uri").equals(asked.get("redirect_uri"))
                && challenge.equals(hash(asked.get("code_verifier")));
    }

    private static String hash(String word) {
        try {
            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(word.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, String> fields(String form) {
        Map<String, String> fields = new HashMap<>();
        for (String part : form.split("&")) {
            String[] both = part.split("=", 2);
            fields.put(both[0], URLDecoder.decode(both[1], StandardCharsets.UTF_8));
        }
        return fields;
    }

    @Override
    public byte[] load() {
        return kept;
    }

    @Override
    public void store(byte[] key) {
        kept = key.clone();
    }

    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-28T10:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
