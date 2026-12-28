package io.github.geeree04.tokas.store;

import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Finds the key of the database, or makes one the first time.
 *
 * <p>The key itself is random and is never written down as it is: each platform wraps it with a
 * secret that only this device (Android) or this Windows account can use.
 */
public final class DataKey {

    public static final int BYTES = 32;

    /** Where the wrapped key is kept. */
    public interface Vault {
        /** The key, or {@code null} when none was ever stored. */
        byte[] load();

        void store(byte[] key);
    }

    private DataKey() {}

    /**
     * @param dataExists whether there already is a database. If so, a missing key is an error: a
     *     new key could not open it, and must not quietly replace the old one.
     */
    public static byte[] loadOrCreate(Vault vault, boolean dataExists) {
        byte[] key = vault.load();
        if (key != null) {
            if (key.length != BYTES) {
                throw cannotUnlock("The stored key is damaged");
            }
            return key;
        }
        if (dataExists) {
            throw cannotUnlock("There is data, but its key is missing");
        }
        key = new byte[BYTES];
        new SecureRandom().nextBytes(key);
        vault.store(key);
        // Read back before anything is locked with it.
        if (!Arrays.equals(key, vault.load())) {
            throw cannotUnlock("The new key could not be read back");
        }
        return key;
    }

    private static StoreException cannotUnlock(String message) {
        return new StoreException(StoreException.Reason.CANNOT_UNLOCK, message, null);
    }
}
