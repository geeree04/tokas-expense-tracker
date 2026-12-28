package io.github.geeree04.tokas.store.android;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.geeree04.tokas.store.DataKey;
import io.github.geeree04.tokas.store.StoreException;
import java.io.File;
import java.nio.file.Files;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AndroidVaultTest {

    @Rule
    public final TemporaryFolder folder =
            new TemporaryFolder(
                    InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());

    private File file;

    @Before
    public void chooseFile() {
        file = new File(folder.getRoot(), "key");
    }

    @Test
    public void theKeyComesBackAfterARestart() {
        assertNull(new AndroidVault(file).load());
        byte[] key = DataKey.loadOrCreate(new AndroidVault(file), false);

        assertArrayEquals(key, new AndroidVault(file).load());
    }

    @Test
    public void aChangedKeyFileIsRefusedAndKept() throws Exception {
        DataKey.loadOrCreate(new AndroidVault(file), false);
        byte[] changed = Files.readAllBytes(file.toPath());
        changed[changed.length - 1] ^= 1;
        Files.write(file.toPath(), changed);

        StoreException refused =
                assertThrows(StoreException.class, () -> new AndroidVault(file).load());

        assertEquals(StoreException.Reason.CANNOT_UNLOCK, refused.reason());
        assertArrayEquals(changed, Files.readAllBytes(file.toPath()));
    }
}
