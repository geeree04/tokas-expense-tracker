package io.github.geeree04.tokas.store;

public class InMemoryStoreTest extends StoreContract {
    @Override
    protected TokasStore open() {
        return new InMemoryStore();
    }
}
