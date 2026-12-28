package io.github.geeree04.tokas.store;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import java.util.Arrays;
import org.junit.Test;

public class DataKeyTest {

    private static class FakeVault implements DataKey.Vault {
        byte[] stored;

        @Override
        public byte[] load() {
            return stored;
        }

        @Override
        public void store(byte[] key) {
            stored = key.clone();
        }
    }

    @Test
    public void theFirstKeyIsRandomAndThenStaysTheSame() {
        FakeVault vault = new FakeVault();
        byte[] first = DataKey.loadOrCreate(vault, false);

        assertEquals(32, first.length);
        assertArrayEquals(first, DataKey.loadOrCreate(vault, true));
        assertFalse(Arrays.equals(first, DataKey.loadOrCreate(new FakeVault(), false)));
    }

    @Test
    public void aLostKeyIsNeverReplacedWhileThereIsData() {
        FakeVault vault = new FakeVault();

        assertCannotUnlock(vault, true);
        assertNull(vault.stored);
    }

    @Test
    public void aDamagedKeyIsRefused() {
        FakeVault vault = new FakeVault();
        vault.stored = new byte[5];

        assertCannotUnlock(vault, false);
        assertEquals(5, vault.stored.length);
    }

    @Test
    public void aVaultThatForgetsIsNoticedAtOnce() {
        FakeVault forgetful =
                new FakeVault() {
                    @Override
                    public void store(byte[] key) {}
                };

        assertCannotUnlock(forgetful, false);
    }

    private static void assertCannotUnlock(DataKey.Vault vault, boolean dataExists) {
        StoreException refused =
                assertThrows(
                        StoreException.class, () -> DataKey.loadOrCreate(vault, dataExists));
        assertEquals(StoreException.Reason.CANNOT_UNLOCK, refused.reason());
    }
}
