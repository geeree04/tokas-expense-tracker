package io.github.geeree04.tokas.sync;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;

/**
 * What one device remembers about the sync: its own name, whether it takes part, and when it last
 * finished. It is not in the database, because it is only about this device. Nothing in it is
 * secret.
 */
public final class SyncNotes {

    private static final String DEVICE = "device";
    private static final String ON = "on";
    private static final String FINISHED = "finished";

    private final Path file;
    private final Properties notes = new Properties();

    /** @param file must never be copied to another device, or both would write the same file */
    public SyncNotes(Path file) {
        this.file = file;
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                notes.load(in);
            } catch (IOException | IllegalArgumentException e) {
                // As on a new device: the person signs in again, and nothing else is lost.
                notes.clear();
            }
        }
    }

    /** Made the first time. */
    public synchronized UUID device() {
        try {
            return UUID.fromString(notes.getProperty(DEVICE, ""));
        } catch (IllegalArgumentException e) {
            UUID made = UUID.randomUUID();
            write(DEVICE, made.toString());
            return made;
        }
    }

    public synchronized boolean isOn() {
        return Boolean.parseBoolean(notes.getProperty(ON));
    }

    public synchronized void turn(boolean on) {
        write(ON, Boolean.toString(on));
    }

    public synchronized Optional<Instant> finished() {
        try {
            return Optional.ofNullable(notes.getProperty(FINISHED)).map(Instant::parse);
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    public synchronized void finished(Instant at) {
        write(FINISHED, at.toString());
    }

    private void write(String name, String value) {
        notes.setProperty(name, value);
        Path unfinished = file.resolveSibling(file.getFileName() + ".new");
        try {
            try (OutputStream out = Files.newOutputStream(unfinished)) {
                notes.store(out, null);
            }
            Files.move(unfinished, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new SyncException(SyncException.Reason.FAILED, "The notes were not saved", e);
        }
    }
}
