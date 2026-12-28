package io.github.geeree04.tokas.store.desktop;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.sun.jna.Platform;
import io.github.geeree04.tokas.store.DataKey;
import io.github.geeree04.tokas.store.StoreException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Uses the real Windows encryption, so it is skipped on other systems. */
public class WindowsVaultTest {

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private Path file;
    private WindowsVault vault;

    @Before
    public void windowsOnly() {
        Assume.assumeTrue(Platform.isWindows());
        file = folder.getRoot().toPath().resolve("key");
        vault = new WindowsVault(file);
    }

    @Test
    public void theKeyComesBackAndIsNotInTheFile() throws Exception {
        assertNull(vault.load());
        byte[] key = DataKey.loadOrCreate(vault, false);

        assertArrayEquals(key, new WindowsVault(file).load());
        String hex = HexFormat.of().formatHex(Files.readAllBytes(file));
        assertFalse(hex.contains(HexFormat.of().formatHex(key)));
    }

    @Test
    public void aDamagedKeyFileIsRefusedAndKept() throws Exception {
        byte[] damaged = {1, 2, 3};
        Files.write(file, damaged);

        StoreException refused = assertThrows(StoreException.class, () -> vault.load());

        assertEquals(StoreException.Reason.CANNOT_UNLOCK, refused.reason());
        assertArrayEquals(damaged, Files.readAllBytes(file));
    }
}
