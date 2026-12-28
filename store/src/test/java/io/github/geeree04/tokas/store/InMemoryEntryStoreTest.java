package io.github.geeree04.tokas.store;

public class InMemoryEntryStoreTest extends EntryStoreContract {
    @Override
    protected EntryStore open() {
        return new InMemoryEntryStore();
    }
}
