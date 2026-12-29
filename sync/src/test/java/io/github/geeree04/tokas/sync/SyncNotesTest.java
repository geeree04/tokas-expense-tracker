package io.github.geeree04.tokas.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SyncNotesTest {

    @TempDir Path folder;

    private SyncNotes notes() {
        return new SyncNotes(folder.resolve("sync.txt"));
    }

    @Test
    void startsSwitchedOffAndRemembers() {
        SyncNotes first = notes();
        assertFalse(first.isOn());
        assertEquals(Optional.empty(), first.finished());

        Instant at = Instant.parse("2026-12-28T10:00:00Z");
        first.turn(true);
        first.finished(at);

        assertTrue(notes().isOn());
        assertEquals(Optional.of(at), notes().finished());
        assertEquals(first.device(), notes().device());
    }

    @Test
    void twoDevicesHaveDifferentNames() {
        assertNotEquals(notes().device(), new SyncNotes(folder.resolve("other.txt")).device());
    }

    @Test
    void aDamagedFileIsLikeANewDevice() throws IOException {
        Files.write(folder.resolve("sync.txt"), "on=true\ndevice=\\u00zz".getBytes());
        assertFalse(notes().isOn());
        assertEquals(notes().device(), notes().device());
    }
}
