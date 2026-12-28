package io.github.geeree04.tokas.store.android;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import io.github.geeree04.tokas.store.DataKey;
import io.github.geeree04.tokas.store.StoreException;
import io.github.geeree04.tokas.store.StoreException.Reason;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Keeps the key in a file, encrypted with a second key that lives in Android's key store. That
 * second key never leaves the key store, so a copy of the file is useless on another phone.
 */
public final class AndroidVault implements DataKey.Vault {

    private static final String KEY_STORE = "AndroidKeyStore";
    private static final String ALIAS = "tokas-data-key";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final Path file;

    /** The file belongs in {@code Context.getNoBackupFilesDir()}. */
    public AndroidVault(File file) {
        this.file = file.toPath();
    }

    @Override
    public byte[] load() {
        if (!Files.exists(file)) {
            return null;
        }
        try {
            byte[] wrapped = Files.readAllBytes(file);
            Key wrappingKey = keyStore().getKey(ALIAS, null);
            if (wrappingKey == null || wrapped.length <= IV_BYTES) {
                throw new GeneralSecurityException("The wrapped key cannot be used");
            }
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    wrappingKey,
                    new GCMParameterSpec(TAG_BITS, wrapped, 0, IV_BYTES));
            return cipher.doFinal(wrapped, IV_BYTES, wrapped.length - IV_BYTES);
        } catch (GeneralSecurityException | IOException e) {
            throw new StoreException(Reason.CANNOT_UNLOCK, "Android could not unlock the key", e);
        }
    }

    @Override
    public void store(byte[] key) {
        Path unfinished = file.resolveSibling(file.getFileName() + ".new");
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, newWrappingKey());
            byte[] iv = cipher.getIV();
            byte[] encrypted = cipher.doFinal(key);
            byte[] wrapped =
                    ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            Files.write(unfinished, wrapped);
            Files.move(unfinished, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (GeneralSecurityException | IOException e) {
            throw new StoreException(Reason.FAILED, "The key could not be saved", e);
        }
    }

    private static Key newWrappingKey() throws GeneralSecurityException {
        KeyGenerator generator =
                KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEY_STORE);
        generator.init(
                new KeyGenParameterSpec.Builder(
                                ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build());
        return generator.generateKey();
    }

    private static KeyStore keyStore() throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance(KEY_STORE);
        keyStore.load(null);
        return keyStore;
    }
}
