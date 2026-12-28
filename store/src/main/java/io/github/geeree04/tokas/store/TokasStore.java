package io.github.geeree04.tokas.store;

/** Everything the app keeps. It is one file, so it is also opened and closed as one. */
public interface TokasStore extends EntryStore, PlanStore, InboxStore, SyncedStore {}
