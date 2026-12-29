package io.github.geeree04.tokas

import android.app.Application
import android.os.SystemClock
import io.github.geeree04.tokas.model.TrainedCategoryModel
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.backup.BackupParts
import io.github.geeree04.tokas.screens.lock.AppLock
import io.github.geeree04.tokas.store.DataKey
import io.github.geeree04.tokas.store.SqlStore
import io.github.geeree04.tokas.store.TokasStore
import io.github.geeree04.tokas.store.android.AndroidDatabase
import io.github.geeree04.tokas.store.android.AndroidVault
import io.github.geeree04.tokas.sync.SyncNotes

/** Lives as long as the app does, so the open data survives turning the phone. */
open class TokasApplication : Application() {

    val google by lazy { AndroidGoogle(this) }
    val model by lazy {
        TokasModel(
            pdfs = AndroidPdfReader(this), loadCategories = TrainedCategoryModel::load,
            // Not in a backup of Android either: a second phone needs a name of its own.
            backupParts = BackupParts(
                google, SyncNotes(noBackupFilesDir.toPath().resolve("sync.txt")),
            ),
        ) { openStore() }
    }
    val lock = AppLock(SystemClock::elapsedRealtime)

    protected open fun openStore(): TokasStore {
        // Android never copies this folder to a backup.
        val data = noBackupFilesDir.resolve("tokas.db")
        val key = DataKey.loadOrCreate(AndroidVault(noBackupFilesDir.resolve("tokas.key")), data.exists())
        return SqlStore(AndroidDatabase.open(data, key))
    }
}
