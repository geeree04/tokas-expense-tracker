package io.github.geeree04.tokas.sync;

import java.util.List;

/**
 * A folder that all devices of one person can reach. The rest of the app does not know whether it
 * is Google Drive or a stand-in. All methods throw {@link SyncException}.
 */
public interface Cloud {

    /** @param id where the file is; the name is what the app calls it */
    record CloudFile(String id, String name) {}

    List<CloudFile> list();

    byte[] read(String id);

    void create(String name, byte[] content);

    void replace(String id, byte[] content);
}
