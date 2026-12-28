package io.github.geeree04.tokas.sync;

import io.github.geeree04.tokas.store.Snapshot;
import io.github.geeree04.tokas.store.SnapshotFile;
import io.github.geeree04.tokas.store.StoreException;
import io.github.geeree04.tokas.store.SyncedStore;
import java.util.UUID;

/**
 * Keeps the devices of one person the same.
 *
 * <p>Each device writes only its own file and reads those of all others. So two devices that sync
 * at the same moment cannot overwrite each other, and no lock is needed.
 */
public final class Sync {

    private static final String START = "device-";

    private final SyncedStore store;
    private final Cloud cloud;
    private final String ownName;

    /** @param device made once for this installation of the app, and kept */
    public Sync(SyncedStore store, Cloud cloud, UUID device) {
        this.store = store;
        this.cloud = cloud;
        this.ownName = START + device;
    }

    /**
     * Brings in what the others have, then writes down what this device has. It can be stopped
     * anywhere: the next time does what is missing.
     *
     * @return whether something new came in
     * @throws SyncException when it did not finish
     * @throws StoreException when this device cannot save
     */
    public boolean run() {
        Snapshot others = Snapshot.EMPTY;
        String ownId = null;
        Snapshot written = null;
        for (Cloud.CloudFile file : cloud.list()) {
            boolean own = file.name().equals(ownName);
            if (!file.name().startsWith(START)) {
                continue;
            }
            Snapshot read = read(file.id());
            if (own) {
                ownId = file.id();
                written = read;
            }
            others = others.mergedWith(read == null ? Snapshot.EMPTY : read);
        }
        Snapshot before = store.snapshot();
        Snapshot now = store.takeIn(others);
        if (ownId == null) {
            cloud.create(ownName, SnapshotFile.write(now));
        } else if (!now.equals(written)) {
            cloud.replace(ownId, SnapshotFile.write(now));
        }
        return !now.equals(before);
    }

    /**
     * {@code null} for a damaged file. Its device writes it again the next time, and until then the
     * others should still be able to sync.
     */
    private Snapshot read(String id) {
        byte[] content = cloud.read(id);
        try {
            return SnapshotFile.read(content);
        } catch (StoreException e) {
            if (e.reason() == StoreException.Reason.TOO_NEW) {
                throw new SyncException(SyncException.Reason.UPDATE_NEEDED, e.getMessage(), e);
            }
            return null;
        }
    }
}
