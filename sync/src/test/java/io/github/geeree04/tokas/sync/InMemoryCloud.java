package io.github.geeree04.tokas.sync;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** A stand-in for Google Drive. The connection can break after a number of requests. */
final class InMemoryCloud implements Cloud {

    private record Content(String name, byte[] bytes) {}

    private final Map<String, Content> files = new LinkedHashMap<>();
    private int requestsLeft = Integer.MAX_VALUE;
    private int made;
    int writes;

    void breakAfter(int requests) {
        requestsLeft = requests;
    }

    @Override
    public List<CloudFile> list() {
        connect();
        return files.entrySet().stream()
                .map(file -> new CloudFile(file.getKey(), file.getValue().name()))
                .collect(Collectors.toList());
    }

    @Override
    public byte[] read(String id) {
        connect();
        return files.get(id).bytes().clone();
    }

    @Override
    public void create(String name, byte[] content) {
        connect();
        writes++;
        files.put("file-" + made++, new Content(name, content.clone()));
    }

    @Override
    public void replace(String id, byte[] content) {
        connect();
        writes++;
        files.computeIfPresent(id, (key, old) -> new Content(old.name(), content.clone()));
    }

    private void connect() {
        if (requestsLeft-- <= 0) {
            throw new SyncException(SyncException.Reason.OFFLINE, "No connection", null);
        }
    }
}
