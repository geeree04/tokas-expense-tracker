package io.github.geeree04.tokas.sync;

import io.github.geeree04.tokas.store.DataKey;
import io.github.geeree04.tokas.store.StoreException;
import io.github.geeree04.tokas.sync.SyncException.Reason;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Signs in to Google with the browser of the person, so ToKas never sees the password.
 *
 * <p>Google sends the browser back to a small server on this computer, with a code. Another program
 * could see that code. It is useless there, because only this app knows the word that belongs to it
 * (PKCE). So the app needs no secret of its own, and none could be kept in a program that anybody
 * can open.
 */
public final class BrowserSignIn implements DriveCloud.Access {

    private static final URI PAGE = URI.create("https://accounts.google.com/o/oauth2/v2/auth");
    private static final URI TOKENS = URI.create("https://oauth2.googleapis.com/token");
    private static final Duration LONGEST_WAIT = Duration.ofMinutes(5);
    /** A token that is about to end is not used any more. */
    private static final Duration SPARE = Duration.ofMinutes(1);
    private static final int PATIENCE = 30_000;
    private static final int READING_PATIENCE = 3_000;
    private static final int LONGEST_LINE = 8_192;
    private static final byte[] NOBODY = {0};

    private final String clientId;
    private final DataKey.Vault vault;
    private final Consumer<URI> browser;
    private final Clock clock;
    private final URI tokens;
    private final SecureRandom random = new SecureRandom();

    private volatile ServerSocket waiting;
    private String token;
    private Instant tokenEnds;

    /**
     * @param clientId names the app to Google; it is public
     * @param vault where the lasting permission is kept, encrypted
     * @param browser opens a page in the browser of the person
     */
    public BrowserSignIn(String clientId, DataKey.Vault vault, Consumer<URI> browser) {
        this(clientId, vault, browser, Clock.systemUTC(), TOKENS);
    }

    /** For tests, with a stand-in for Google. */
    BrowserSignIn(
            String clientId,
            DataKey.Vault vault,
            Consumer<URI> browser,
            Clock clock,
            URI tokens) {
        this.clientId = clientId;
        this.vault = vault;
        this.browser = browser;
        this.clock = clock;
        this.tokens = tokens;
    }

    /**
     * Opens the browser and waits until the person has answered there.
     *
     * @throws SyncException {@code SIGN_IN} when they did not allow it, or did not answer
     */
    public void signIn() {
        cancel();
        String state = word();
        String verifier = word();
        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            waiting = server;
            String back = "http://127.0.0.1:" + server.getLocalPort();
            Map<String, String> question = new LinkedHashMap<>();
            question.put("client_id", clientId);
            question.put("redirect_uri", back);
            question.put("response_type", "code");
            question.put("scope", DriveCloud.SCOPE);
            question.put("code_challenge", challenge(verifier));
            question.put("code_challenge_method", "S256");
            question.put("state", state);
            question.put("prompt", "select_account consent");
            browser.accept(URI.create(PAGE + "?" + form(question)));

            Map<String, String> exchange = new LinkedHashMap<>();
            exchange.put("client_id", clientId);
            exchange.put("code", answer(server, state));
            exchange.put("code_verifier", verifier);
            exchange.put("grant_type", "authorization_code");
            exchange.put("redirect_uri", back);
            String answer = ask(exchange);
            // On Google's page the permission can be left out.
            if (!field("scope", answer).orElse("").contains(DriveCloud.SCOPE)) {
                throw notSignedIn("The permission for the folder was not given");
            }
            String lasting =
                    field("refresh_token", answer)
                            .orElseThrow(() -> failed("Google gave no lasting permission", null));
            vault.store(lasting.getBytes(StandardCharsets.UTF_8));
            keep(answer);
        } catch (IOException e) {
            throw notSignedIn("Nobody answered in the browser");
        } finally {
            waiting = null;
        }
    }

    /** Stops waiting for the browser. */
    public void cancel() {
        ServerSocket server = waiting;
        if (server != null) {
            try {
                server.close();
            } catch (IOException e) {
                // Then it ends by itself after a while.
            }
        }
    }

    /**
     * Forgets the permission on this computer. It is not taken back at Google, because that would
     * sign out the other devices too.
     */
    public synchronized void signOut() {
        token = null;
        vault.store(NOBODY);
    }

    @Override
    public synchronized String token() {
        if (token != null && clock.instant().isBefore(tokenEnds)) {
            return token;
        }
        Map<String, String> question = new LinkedHashMap<>();
        question.put("client_id", clientId);
        question.put("grant_type", "refresh_token");
        question.put("refresh_token", lasting().orElseThrow(() -> notSignedIn("Not signed in")));
        keep(ask(question));
        return token;
    }

    @Override
    public synchronized void ended(String ended) {
        if (ended.equals(token)) {
            token = null;
        }
    }

    private Optional<String> lasting() {
        try {
            byte[] kept = vault.load();
            return kept == null || Arrays.equals(kept, NOBODY)
                    ? Optional.empty()
                    : Optional.of(new String(kept, StandardCharsets.UTF_8));
        } catch (StoreException e) {
            // Another account of this computer, or a damaged file. Signing in again helps.
            return Optional.empty();
        }
    }

    private synchronized void keep(String answer) {
        token = field("access_token", answer).orElseThrow(() -> failed("Google gave no token", null));
        Matcher seconds = Pattern.compile("\"expires_in\"\\s*:\\s*(\\d{1,9})").matcher(answer);
        long lasts = seconds.find() ? Long.parseLong(seconds.group(1)) : 0;
        tokenEnds = clock.instant().plusSeconds(lasts).minus(SPARE);
    }

    /** Waits for the browser to come back. Whatever else knocks here is sent away. */
    private String answer(ServerSocket server, String state) throws IOException {
        long end = System.nanoTime() + LONGEST_WAIT.toNanos();
        while (true) {
            long left = Duration.ofNanos(end - System.nanoTime()).toMillis();
            if (left <= 0) {
                throw notSignedIn("Nobody answered in the browser");
            }
            server.setSoTimeout((int) left);
            try (Socket visitor = server.accept()) {
                Map<String, String> said = said(visitor);
                if (!state.equals(said.get("state"))) {
                    show(visitor, "404 Not Found", "This page belongs to ToKas.");
                    continue;
                }
                String code = said.get("code");
                if (code == null) {
                    show(visitor, "200 OK", "ToKas was not connected. You can close this page.");
                    throw notSignedIn("The person said no");
                }
                show(visitor, "200 OK", "You can close this page and go back to ToKas.");
                return code;
            }
        }
    }

    /** The parameters of the request; empty when it is none, or a slow one. */
    private static Map<String, String> said(Socket visitor) {
        Map<String, String> said = new LinkedHashMap<>();
        try {
            visitor.setSoTimeout(READING_PATIENCE);
            BufferedReader in =
                    new BufferedReader(
                            new InputStreamReader(
                                    visitor.getInputStream(), StandardCharsets.US_ASCII));
            StringBuilder line = new StringBuilder();
            for (int c = in.read();
                    c >= 0 && c != '\n' && line.length() < LONGEST_LINE;
                    c = in.read()) {
                line.append((char) c);
            }
            // The rest is read too. Otherwise the browser can say that the connection broke.
            for (String rest = in.readLine(); rest != null && !rest.isEmpty(); ) {
                rest = in.readLine();
            }
            Matcher asked = Pattern.compile("^GET /\\?(\\S+) HTTP").matcher(line);
            if (asked.find()) {
                for (String part : asked.group(1).split("&")) {
                    int equals = part.indexOf('=');
                    if (equals > 0) {
                        said.put(
                                part.substring(0, equals),
                                URLDecoder.decode(part.substring(equals + 1), "UTF-8"));
                    }
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            said.clear();
        }
        return said;
    }

    private static void show(Socket visitor, String status, String words) {
        byte[] page =
                ("<!doctype html><meta charset=utf-8><title>ToKas</title>"
                                + "<body style='font:20px sans-serif;margin:15vh auto;"
                                + "max-width:26em;padding:0 1em;text-align:center'><p>" + words)
                        .getBytes(StandardCharsets.UTF_8);
        String head =
                "HTTP/1.1 " + status + "\r\nContent-Type: text/html; charset=utf-8\r\n"
                        + "Content-Length: " + page.length + "\r\nCache-Control: no-store\r\n"
                        + "Referrer-Policy: no-referrer\r\nConnection: close\r\n\r\n";
        try {
            OutputStream out = visitor.getOutputStream();
            out.write(head.getBytes(StandardCharsets.US_ASCII));
            out.write(page);
            out.flush();
        } catch (IOException e) {
            // The browser is gone. Its answer is here, and that is what counts.
        }
    }

    private String ask(Map<String, String> question) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) tokens.toURL().openConnection();
            connection.setConnectTimeout(PATIENCE);
            connection.setReadTimeout(PATIENCE);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            connection.setDoOutput(true);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(form(question).getBytes(StandardCharsets.US_ASCII));
            }
            int status = connection.getResponseCode();
            if (status == 200) {
                return text(connection.getInputStream());
            }
            String answer = text(connection.getErrorStream());
            if (field("error", answer).orElse("").equals("invalid_grant")) {
                // It was taken back, or has ended.
                throw notSignedIn("Google wants a new sign-in");
            }
            if (status == 429 || status >= 500) {
                throw new SyncException(Reason.OFFLINE, "Google is busy", null);
            }
            // The answer itself could hold something private, so it is not repeated here.
            throw failed(
                    "Google answered " + status + " " + field("error", answer).orElse(""), null);
        } catch (IOException e) {
            throw new SyncException(Reason.OFFLINE, "Google was not reached", e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String text(InputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (in != null) {
            byte[] part = new byte[4096];
            for (int length = in.read(part); length >= 0; length = in.read(part)) {
                bytes.write(part, 0, length);
            }
            in.close();
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }

    private static Optional<String> field(String name, String json) {
        Matcher found =
                Pattern.compile("\"" + name + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\/)*)\"").matcher(json);
        return found.find() ? Optional.of(found.group(1).replace("\\/", "/")) : Optional.empty();
    }

    private static String form(Map<String, String> fields) {
        StringBuilder form = new StringBuilder();
        fields.forEach(
                (name, value) -> {
                    try {
                        // With %20 and not +, because this is also a part of an address.
                        form.append(form.length() == 0 ? "" : "&")
                                .append(name)
                                .append('=')
                                .append(URLEncoder.encode(value, "UTF-8").replace("+", "%20"));
                    } catch (UnsupportedEncodingException e) {
                        throw new IllegalStateException(e);
                    }
                });
        return form.toString();
    }

    /** 32 random bytes, so nobody can guess it. */
    private String word() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String challenge(String verifier) {
        try {
            byte[] hash =
                    MessageDigest.getInstance("SHA-256")
                            .digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static SyncException notSignedIn(String message) {
        return new SyncException(Reason.SIGN_IN, message, null);
    }

    private static SyncException failed(String message, Throwable cause) {
        return new SyncException(Reason.FAILED, message, cause);
    }
}
