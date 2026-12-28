package io.github.geeree04.tokas.store.desktop;

import com.sun.jna.platform.win32.Crypt32Util;
import com.sun.jna.platform.win32.Win32Exception;
import io.github.geeree04.tokas.store.DataKey;
import io.github.geeree04.tokas.store.StoreException;
import io.github.geeree04.tokas.store.StoreException.Reason;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Keeps the key in a file that Windows encrypts for the signed-in account (DPAPI). Another
 * account, or the same file on another computer, cannot unwrap it.
 */
public final class WindowsVault implements DataKey.Vault {

    private final Path file;

    public WindowsVault(Path file) {
        this.file = file;
    }

    @Override
    public byte[] load() {
        try {
            return Files.exists(file)
                    ? Crypt32Util.cryptUnprotectData(Files.readAllBytes(file))
                    : null;
        } catch (IOException | Win32Exception e) {
            throw new StoreException(Reason.CANNOT_UNLOCK, "Windows could not unlock the key", e);
        }
    }

    @Override
    public void store(byte[] key) {
        Path unfinished = file.resolveSibling(file.getFileName() + ".new");
        try {
            Files.write(unfinished, Crypt32Util.cryptProtectData(key));
            Files.move(unfinished, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | Win32Exception e) {
            throw new StoreException(Reason.FAILED, "The key could not be saved", e);
        }
    }
}
