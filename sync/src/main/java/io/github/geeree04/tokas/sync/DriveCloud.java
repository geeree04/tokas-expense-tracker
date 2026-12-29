package io.github.geeree04.tokas.sync;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The hidden folder that Google Drive keeps for this app in the account of the person. Other apps
 * cannot open it, and this app sees nothing else of the Drive.
 */
public final class DriveCloud implements Cloud {

    /** Gives access to the hidden folder only. */
    public static final String SCOPE = "https://www.googleapis.com/auth/drive.appdata";

    private static final URI GOOGLE = URI.create("https://www.googleapis.com");
    private static final int PATIENCE = 30_000;
    private static final int FIRST_ERROR = 400;
    private static final int UNAUTHORIZED = 401;
    private static final int FORBIDDEN = 403;
    private static final int TOO_MANY = 429;
    private static final int SERVER_ERROR = 500;

    private static final Pattern FILE = Pattern.compile("\\{[^{}]*\"id\"[^{}]*\\}");
    private static final Pattern NEXT = field("nextPageToken");
    private static final Pattern ID = field("id");
    private static final Pattern NAME = field("name");

    /** The permission that Google gives after signing in. It ends after an hour. */
    public interface Access {

        /** @throws SyncException {@code SIGN_IN} when the person has to do something */
        String token();

        /** Google did not take this token any more. */
        void ended(String token);
    }

    private final Access access;
    private final URI google;

    public DriveCloud(Access access) {
        this(access, GOOGLE);
    }

    /** For tests, with a stand-in for Google. */
    DriveCloud(Access access, URI google) {
        this.access = access;
        this.google = google;
    }

    @Override
    public List<CloudFile> list() {
        List<CloudFile> files = new ArrayList<>();
        String page = "";
        do {
            String answer =
                    text(
                            ask(
                                    "GET",
                                    "/drive/v3/files?spaces=appDataFolder&pageSize=100"
                                            + "&fields=nextPageToken,files(id,name)" + page,
                                    null,
                                    null));
            Matcher file = FILE.matcher(answer);
            while (file.find()) {
                files.add(
                        new CloudFile(
                                first(ID, file.group()).orElseThrow(DriveCloud::notUnderstood),
                                first(NAME, file.group()).orElseThrow(DriveCloud::notUnderstood)));
            }
            page = first(NEXT, answer).map(next -> "&pageToken=" + next).orElse("");
        } while (!page.isEmpty());
        return files;
    }

    @Override
    public byte[] read(String id) {
        return ask("GET", "/drive/v3/files/" + id + "?alt=media", null, null);
    }

    @Override
    public void create(String name, byte[] content) {
        String line = "tokas-line-between-the-parts";
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        write(
                body,
                "--" + line + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
                        + "{\"name\":\"" + name + "\",\"parents\":[\"appDataFolder\"]}\r\n--" + line
                        + "\r\nContent-Type: application/octet-stream\r\n\r\n");
        body.write(content, 0, content.length);
        write(body, "\r\n--" + line + "--\r\n");
        ask(
                "POST",
                "/upload/drive/v3/files?uploadType=multipart",
                "multipart/related; boundary=" + line,
                body.toByteArray());
    }

    @Override
    public void replace(String id, byte[] content) {
        ask(
                "PATCH",
                "/upload/drive/v3/files/" + id + "?uploadType=media",
                "application/octet-stream",
                content);
    }

    /** With a new token when the first one has ended. */
    private byte[] ask(String method, String path, String type, byte[] body) {
        String token = access.token();
        try {
            return ask(token, method, path, type, body);
        } catch (SyncException e) {
            if (e.reason() != SyncException.Reason.SIGN_IN) {
                throw e;
            }
            access.ended(token);
            return ask(access.token(), method, path, type, body);
        }
    }

    private byte[] ask(String token, String method, String path, String type, byte[] body) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) google.resolve(path).toURL().openConnection();
            connection.setConnectTimeout(PATIENCE);
            connection.setReadTimeout(PATIENCE);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            // The token goes to Google and nowhere else.
            connection.setInstanceFollowRedirects(false);
            if (method.equals("PATCH")) {
                // Java itself cannot send PATCH here, and Google accepts it this way.
                connection.setRequestMethod("POST");
                connection.setRequestProperty("X-HTTP-Method-Override", method);
            } else {
                connection.setRequestMethod(method);
            }
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", type);
                connection.setFixedLengthStreamingMode(body.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(body);
                }
            }
            int status = connection.getResponseCode();
            if (status >= FIRST_ERROR) {
                throw refused(status, text(all(connection.getErrorStream())));
            }
            if (status / 100 != 2) {
                throw failed("Unexpected answer " + status);
            }
            return all(connection.getInputStream());
        } catch (IOException e) {
            throw new SyncException(SyncException.Reason.OFFLINE, "Google Drive not reached", e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static SyncException refused(int status, String answer) {
        if (status == UNAUTHORIZED) {
            return new SyncException(SyncException.Reason.SIGN_IN, "Not signed in", null);
        }
        if (status == FORBIDDEN && answer.contains("storageQuotaExceeded")) {
            return new SyncException(SyncException.Reason.FULL, "No space in the account", null);
        }
        boolean busy =
                status == TOO_MANY
                        || status >= SERVER_ERROR
                        || answer.contains("ateLimitExceeded");
        if (busy) {
            return new SyncException(SyncException.Reason.OFFLINE, "Google Drive is busy", null);
        }
        // The permission can be taken away in the Google account while the token still works.
        if (status == FORBIDDEN) {
            return new SyncException(SyncException.Reason.SIGN_IN, "Not allowed", null);
        }
        return failed("Google Drive answered " + status);
    }

    private static SyncException failed(String message) {
        return new SyncException(SyncException.Reason.FAILED, message, null);
    }

    private static SyncException notUnderstood() {
        return failed("The answer of Google Drive was not understood");
    }

    private static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (in != null) {
            byte[] part = new byte[8192];
            for (int length = in.read(part); length >= 0; length = in.read(part)) {
                bytes.write(part, 0, length);
            }
            in.close();
        }
        return bytes.toByteArray();
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void write(ByteArrayOutputStream body, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        body.write(bytes, 0, bytes.length);
    }

    /** The answers are so simple that they need no library. All names in them are our own. */
    private static Pattern field(String name) {
        return Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"\\\\]*)\"");
    }

    private static Optional<String> first(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }
}
