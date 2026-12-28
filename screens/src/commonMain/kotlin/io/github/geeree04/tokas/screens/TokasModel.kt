package io.github.geeree04.tokas.screens

import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.store.EntryStore
import io.github.geeree04.tokas.store.StoreException
import java.time.Clock
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stands between the screens and the storage. There is one for the whole app, and it outlives the
 * screens: turning the phone does not stop a save.
 *
 * The disk is slow, so all work happens in order on one background thread. The screens watch
 * [state]. It changes only after the disk has the change, so what is shown is also saved.
 */
class TokasModel(
    private val clock: Clock = Clock.systemUTC(),
    private val openStore: () -> EntryStore,
) {
    sealed interface State {
        data object Opening : State

        /** The data is still there, but cannot be opened. */
        data class Closed(val reason: StoreException.Reason) : State

        data class Open(
            val entries: List<Entry>,
            /** The entry that was just deleted and can still be brought back. */
            val justDeleted: Entry? = null,
            /** The last change was not saved, for example because the disk is full. */
            val saveFailed: Boolean = false,
        ) : State
    }

    private val disk = Executors
        .newSingleThreadExecutor { Thread(it, "tokas-disk").apply { isDaemon = true } }
        .asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + disk)
    private val mutableState = MutableStateFlow<State>(State.Opening)

    /** Used on the disk thread only. */
    private var store: EntryStore? = null

    val state: StateFlow<State> = mutableState

    init {
        open()
    }

    /** Also used to try again after [State.Closed]. */
    fun open() {
        scope.launch {
            if (store != null) return@launch
            mutableState.value = State.Opening
            mutableState.value = try {
                val opened = openStore()
                store = opened
                State.Open(opened.all())
            } catch (e: StoreException) {
                State.Closed(e.reason())
            }
        }
    }

    fun save(entry: Entry) = change { it.save(entry) }

    fun delete(id: UUID) {
        var deleted: Entry? = null
        change(justDeleted = { deleted }) {
            deleted = it.find(id).orElse(null)
            it.delete(id, clock.instant())
        }
    }

    fun undoDelete() {
        val deleted = (state.value as? State.Open)?.justDeleted ?: return
        // With a new time, so that bringing it back counts as later than deleting it.
        save(
            Entry(
                deleted.id, deleted.kind, deleted.amount, deleted.day,
                deleted.category, deleted.paidWith, deleted.note, clock.instant(),
            ),
        )
    }

    /** The message about the deleted entry, or about the failed save, has been read. */
    fun dismissMessage() = mutableState.update {
        if (it is State.Open) it.copy(justDeleted = null, saveFailed = false) else it
    }

    private fun change(justDeleted: () -> Entry? = { null }, work: (EntryStore) -> Unit) {
        scope.launch {
            val store = store ?: return@launch
            mutableState.value = try {
                work(store)
                State.Open(store.all(), justDeleted())
            } catch (_: StoreException) {
                val before = mutableState.value as? State.Open ?: return@launch
                before.copy(justDeleted = null, saveFailed = true)
            }
        }
    }
}
