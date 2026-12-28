package io.github.geeree04.tokas.store.desktop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import io.github.geeree04.tokas.engine.Category;
import io.github.geeree04.tokas.engine.Entry;
import io.github.geeree04.tokas.engine.Money;
import io.github.geeree04.tokas.engine.PaidWith;
import io.github.geeree04.tokas.store.EncryptedStoreContract;
import io.github.geeree04.tokas.store.EntryStore;
import io.github.geeree04.tokas.store.SqlDatabase;
import io.github.geeree04.tokas.store.SqlEntryStore;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class JdbcEntryStoreTest extends EncryptedStoreContract {

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    @Override
    protected File file() {
        return new File(folder.getRoot(), "tokas.db");
    }

    @Override
    protected SqlDatabase openDatabase(File file, byte[] key) {
        return JdbcDatabase.open(file, key);
    }

    /** Runs {@link SaveUntilStopped} as its own program and kills it while it is saving. */
    @Test
    public void nothingSavedIsLostWhenTheAppIsKilled() throws Exception {
        for (int round = 1; round <= 3; round++) {
            store.close();
            List<UUID> reportedAsSaved = new ArrayList<>();
            Process app =
                    new ProcessBuilder(
                                    Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                                    "-cp",
                                    System.getProperty("java.class.path"),
                                    SaveUntilStopped.class.getName(),
                                    file().getPath())
                            .redirectError(ProcessBuilder.Redirect.DISCARD)
                            .start();
            try (BufferedReader output =
                    new BufferedReader(
                            new InputStreamReader(app.getInputStream(), StandardCharsets.UTF_8))) {
                for (int i = 0; i < 10 * round; i++) {
                    reportedAsSaved.add(UUID.fromString(output.readLine()));
                }
                app.destroyForcibly().waitFor();
            }

            store = open();
            for (UUID id : reportedAsSaved) {
                assertTrue("round " + round, store.find(id).isPresent());
            }
            // Entries are saved in pairs, so half a pair would mean a half-finished save.
            assertEquals(0, store.all().size() % 2);
        }
    }

    static final class SaveUntilStopped {
        public static void main(String[] args) {
            try (EntryStore store =
                    new SqlEntryStore(JdbcDatabase.open(new File(args[0]), KEY))) {
                while (true) {
                    Entry one = entry();
                    store.saveAll(List.of(one, entry()));
                    System.out.println(one.id());
                }
            }
        }

        private static Entry entry() {
            return Entry.expense(
                    Money.rupees(10), LocalDate.of(2026, 12, 28), Category.TRANSPORT,
                    PaidWith.CASH, "Bus", Instant.EPOCH);
        }
    }
}
