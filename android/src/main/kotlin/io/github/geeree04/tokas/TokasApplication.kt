package io.github.geeree04.tokas

import android.app.Application
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.store.DataKey
import io.github.geeree04.tokas.store.SqlEntryStore
import io.github.geeree04.tokas.store.android.AndroidDatabase
import io.github.geeree04.tokas.store.android.AndroidVault

/** Lives as long as the app does, so the open data survives turning the phone. */
class TokasApplication : Application() {

    val model by lazy { TokasModel { openStore() } }

    private fun openStore(): SqlEntryStore {
        // Android never copies this folder to a backup.
        val data = noBackupFilesDir.resolve("tokas.db")
        val key = DataKey.loadOrCreate(AndroidVault(noBackupFilesDir.resolve("tokas.key")), data.exists())
        return SqlEntryStore(AndroidDatabase.open(data, key))
    }
}
