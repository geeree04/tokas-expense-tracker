package io.github.geeree04.tokas.screens.backup

import io.github.geeree04.tokas.store.Snapshot
import io.github.geeree04.tokas.store.StoreException
import io.github.geeree04.tokas.store.SyncedStore
import io.github.geeree04.tokas.sync.Cloud
import io.github.geeree04.tokas.sync.Sync
import io.github.geeree04.tokas.sync.SyncException
import io.github.geeree04.tokas.sync.SyncNotes
import java.time.Clock
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The Google account of the person. Signing in looks different on Android and on Windows. */
interface CloudAccount {

    /** Only used after signing in. */
    val cloud: Cloud

    /** Shows Google's own page. [done] gets null when it worked, and otherwise what went wrong. */
    fun signIn(done: (SyncException.Reason?) -> Unit)

    /** The person does not want to go on. */
    fun stopWaiting() {}

    /** On this device only. */
    fun signOut()
}

/**
 * Keeps this device and the hidden folder in Google Drive the same. It works in the background, one
 * sync at a time, and never makes anybody wait: everything is saved on the device first.
 *
 * @param onDisk does something with the storage, in turn with everything else that needs it
 * @param onNews other devices had something new, and it is in the storage now
 */
class Backup internal constructor(
    private val account: CloudAccount,
    private val notes: SyncNotes,
    private val clock: Clock,
    private val scope: CoroutineScope,
    /** Several changes in a row are sent together. */
    private val pause: Duration = 3.seconds,
    private val onDisk: OnDisk,
    private val onNews: () -> Unit,
) {
    interface OnDisk {
        /** @return null while the storage is not open */
        fun <T : Any> use(work: (SyncedStore) -> T): T?
    }

    /**
     * @param finished when this device and Google Drive were last the same
     * @param problem why the last try did not finish; it is tried again by itself
     */
    data class State(
        val on: Boolean,
        val signingIn: Boolean = false,
        val working: Boolean = false,
        val finished: Instant? = null,
        val problem: SyncException.Reason? = null,
    )

    private val mutableState =
        MutableStateFlow(State(notes.isOn, finished = notes.finished().orElse(null)))
    val state: StateFlow<State> = mutableState

    private val wanted = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch(Dispatchers.IO) {
            for (each in wanted) {
                delay(pause)
                // What was asked for during the pause is a part of this one.
                wanted.tryReceive()
                if (state.value.on) run()
            }
        }
    }

    /** Something may have changed, here or on another device. */
    fun soon() {
        if (state.value.on) wanted.trySend(Unit)
    }

    fun signIn() {
        mutableState.update { it.copy(signingIn = true, problem = null) }
        account.signIn { problem ->
            scope.launch(Dispatchers.IO) {
                // Stopped in the meantime.
                if (!state.value.signingIn) return@launch
                if (problem == null) notes.turn(true)
                mutableState.update {
                    it.copy(on = it.on || problem == null, signingIn = false, problem = problem)
                }
                if (problem == null) wanted.trySend(Unit)
            }
        }
    }

    fun stopWaiting() {
        mutableState.update { it.copy(signingIn = false) }
        account.stopWaiting()
    }

    /** What is in Google Drive stays there, and so does everything on this device. */
    fun signOut() {
        mutableState.update { State(on = false, finished = it.finished) }
        scope.launch(Dispatchers.IO) {
            notes.turn(false)
            account.signOut()
        }
    }

    private fun run() {
        mutableState.update { it.copy(working = true) }
        val problem = try {
            val news = Sync(Turns(), account.cloud, notes.device()).run()
            if (news) onNews()
            notes.finished(clock.instant())
            null
        } catch (e: SyncException) {
            e.reason()
        } catch (_: StoreException) {
            SyncException.Reason.FAILED
        }
        mutableState.update {
            when {
                !it.on -> it.copy(working = false)
                problem == null ->
                    it.copy(working = false, problem = null, finished = clock.instant())
                else -> it.copy(working = false, problem = problem)
            }
        }
    }

    /** The internet is slow, so the storage is only taken for the moments that need it. */
    private inner class Turns : SyncedStore {
        override fun snapshot(): Snapshot = onDisk.use { it.snapshot() } ?: notOpen()

        override fun takeIn(others: Snapshot): Snapshot =
            onDisk.use { it.takeIn(others) } ?: notOpen()

        private fun notOpen(): Nothing =
            throw SyncException(SyncException.Reason.FAILED, "The storage is not open", null)
    }
}

/** What an app gives to the model, so that it can make a [Backup]. */
class BackupParts(val account: CloudAccount, val notes: SyncNotes, val pause: Duration = 3.seconds)
