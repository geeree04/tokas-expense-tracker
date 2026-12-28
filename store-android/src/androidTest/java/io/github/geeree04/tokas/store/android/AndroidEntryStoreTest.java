package io.github.geeree04.tokas.store.android;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.geeree04.tokas.store.EncryptedStoreContract;
import io.github.geeree04.tokas.store.SqlDatabase;
import java.io.File;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

/** Runs on a phone or a simulated one, with the real SQLCipher library. */
@RunWith(AndroidJUnit4.class)
public class AndroidEntryStoreTest extends EncryptedStoreContract {

    @Rule
    public final TemporaryFolder folder =
            new TemporaryFolder(
                    InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());

    @Override
    protected File file() {
        return new File(folder.getRoot(), "tokas.db");
    }

    @Override
    protected SqlDatabase openDatabase(File file, byte[] key) {
        return AndroidDatabase.open(file, key);
    }
}
