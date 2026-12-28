package io.github.geeree04.tokas

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import io.github.geeree04.tokas.store.InMemoryStore
import io.github.geeree04.tokas.store.TokasStore

/** Starts the app with an empty stand-in, so that no test touches the entries on a real phone. */
class TestRunner : AndroidJUnitRunner() {
    override fun newApplication(loader: ClassLoader, name: String, context: Context): Application =
        super.newApplication(loader, TestApplication::class.java.name, context)
}

class TestApplication : TokasApplication() {
    val store = InMemoryStore()

    override fun openStore(): TokasStore = store
}
