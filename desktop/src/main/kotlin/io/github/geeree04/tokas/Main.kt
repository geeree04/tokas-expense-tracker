package io.github.geeree04.tokas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.geeree04.tokas.ai.LocalModel
import io.github.geeree04.tokas.engine.sky.SunTimes
import io.github.geeree04.tokas.model.TrainedCategoryModel
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.LocalBackHandler
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.backup.BackupParts
import io.github.geeree04.tokas.store.DataKey
import io.github.geeree04.tokas.store.SqlStore
import io.github.geeree04.tokas.store.desktop.JdbcDatabase
import io.github.geeree04.tokas.store.desktop.WindowsVault
import io.github.geeree04.tokas.sync.BrowserSignIn
import io.github.geeree04.tokas.sync.SyncNotes
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.time.LocalDate

private const val LARGEST_PDF = 30_000_000L

/** Shows made-up figures instead of the real ones. */
internal const val MADE_UP_YEAR = "--made-up-year"

private val localModel = LocalModel()

fun main(arguments: Array<String>) {
    val folder = dataFolder().apply { mkdirs() }
    // Otherwise these libraries put files in the folder of the person and in the one for all
    // temporary files.
    System.setProperty("pdfbox.fontcache", folder.path)
    System.setProperty("org.sqlite.tmpdir", folder.path)
    val madeUp = MADE_UP_YEAR in arguments
    val model = TokasModel(
        pdfs = DesktopPdfReader(), loadCategories = TrainedCategoryModel::load,
        // Made-up figures must never get into the copy of the real ones.
        backupParts = if (madeUp || googleClientId.isEmpty()) null else backupIn(folder),
    ) {
        if (madeUp) madeUpYear(LocalDate.now(SunTimes.MAURITIUS)) else openStore(folder)
    }
    val title = if (madeUp) "ToKas, a made-up year" else "ToKas"
    application { TokasWindow(model, onClose = ::exitApplication, title) }
}

@Composable
internal fun TokasWindow(model: TokasModel, onClose: () -> Unit, title: String = "ToKas") {
    // What Escape does, the newest last.
    val backActions = remember { ArrayDeque<() -> Unit>() }

    Window(
        onCloseRequest = onClose,
        title = title,
        // Not earlier: pictures can be read only after Compose has started.
        icon = remember { appIcon() },
        state = rememberWindowState(size = DpSize(1100.dp, 720.dp)),
        onKeyEvent = { event ->
            val back = backActions.lastOrNull()
            if (event.key == Key.Escape && event.type == KeyEventType.KeyDown && back != null) {
                back()
                true
            } else {
                false
            }
        },
    ) {
        CompositionLocalProvider(
            LocalBackHandler provides { onBack ->
                val newest by rememberUpdatedState(onBack)
                DisposableEffect(Unit) {
                    val action = { newest() }
                    backActions.addLast(action)
                    onDispose { backActions.remove(action) }
                }
            },
        ) {
            App(
                model,
                onStatement = { chooseStatement(window)?.let { read(it, model) } },
                rephraser = localModel,
            )
        }
    }
}

/** Null when nothing was chosen. */
private fun chooseStatement(window: Frame): File? {
    val dialog = FileDialog(window, "Choose a statement", FileDialog.LOAD)
    // Windows looks at the first, other systems at the second.
    dialog.file = "*.pdf"
    dialog.setFilenameFilter { _, name -> name.endsWith(".pdf", ignoreCase = true) }
    dialog.isVisible = true
    return dialog.files.firstOrNull()
}

private fun read(chosen: File, model: TokasModel) {
    try {
        if (chosen.length() <= LARGEST_PDF) return model.readPdf(chosen.readBytes())
    } catch (_: IOException) {
        // It was moved, or nobody may read it.
    }
    model.readPayment(null)
}

private fun appIcon(): Painter =
    object {}.javaClass.getResourceAsStream("/tokas.png")!!.use {
        BitmapPainter(it.readAllBytes().decodeToImageBitmap())
    }

/** Stays on this computer: Windows copies "Roaming" to other computers, but not "Local". */
private fun dataFolder(): File =
    File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "ToKas")

private fun backupIn(folder: File): BackupParts {
    val permission = WindowsVault(folder.resolve("google.key").toPath())
    return BackupParts(
        DesktopGoogle(BrowserSignIn(googleClientId, permission, ::openBrowser)),
        SyncNotes(folder.resolve("sync.txt").toPath()),
    )
}

private fun openStore(folder: File): SqlStore {
    val data = folder.resolve("tokas.db")
    val key = DataKey.loadOrCreate(WindowsVault(folder.resolve("tokas.key").toPath()), data.exists())
    return SqlStore(JdbcDatabase.open(data, key))
}
