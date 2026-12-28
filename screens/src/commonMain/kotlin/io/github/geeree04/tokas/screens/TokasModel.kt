package io.github.geeree04.tokas.screens

import io.github.geeree04.tokas.engine.CashCount
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.RegularBill
import io.github.geeree04.tokas.engine.RegularBills
import io.github.geeree04.tokas.screens.parts.title
import io.github.geeree04.tokas.store.StoreException
import io.github.geeree04.tokas.store.TokasStore
import java.time.Clock
import java.time.LocalDate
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
    private val openStore: () -> TokasStore,
) {
    sealed interface State {
        data object Opening : State

        /** The data is still there, but cannot be opened. */
        data class Closed(val reason: StoreException.Reason) : State

        data class Open(
            val entries: List<Entry>,
            val bills: List<RegularBill> = emptyList(),
            val goal: Money? = null,
            val cashCount: CashCount? = null,
            val lockWanted: Boolean = true,
            /** Ids of all entries, and of the deleted ones. */
            val knownIds: Set<UUID> = emptySet(),
            /** What was just deleted and can still be brought back. */
            val removed: Removed? = null,
            /** The last change was not saved, for example because the disk is full. */
            val saveFailed: Boolean = false,
        ) : State
    }

    class Removed internal constructor(
        val title: String,
        internal val bringBack: (TokasStore) -> Unit,
    )

    private val disk = Executors
        .newSingleThreadExecutor { Thread(it, "tokas-disk").apply { isDaemon = true } }
        .asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + disk)
    private val mutableState = MutableStateFlow<State>(State.Opening)

    // These two are used on the disk thread only.
    private var store: TokasStore? = null
    private var today: LocalDate? = null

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
                opened.addDueBills()
                opened.read()
            } catch (e: StoreException) {
                State.Closed(e.reason())
            }
        }
    }

    /** Adds the regular bills that are due. Called when the app opens and when a new day begins. */
    fun startDay(day: LocalDate) {
        scope.launch {
            if (today == day) return@launch
            today = day
            val store = store ?: return@launch
            try {
                if (store.addDueBills()) mutableState.value = store.read()
            } catch (_: StoreException) {
                // Nothing was asked for, so there is nothing to report. It is tried again tomorrow
                // and with the next change.
            }
        }
    }

    fun save(entry: Entry) = change { it.save(entry) }

    fun delete(entry: Entry) = change(
        // With a new time, so that bringing it back counts as later than deleting it.
        Removed(entry.title) { it.save(entry.changedNow()) },
    ) { it.delete(entry.id, clock.instant()) }

    fun saveBill(bill: RegularBill) = change { it.saveBill(bill) }

    fun deleteBill(bill: RegularBill) = change(
        Removed(bill.name) { it.saveBill(bill.changedNow()) },
    ) { it.deleteBill(bill.id, clock.instant()) }

    /** No goal when [goal] is null. */
    fun saveGoal(goal: Money?) = change { it.saveGoal(goal, clock.instant()) }

    fun saveLockWanted(wanted: Boolean) = change { it.saveLockWanted(wanted, clock.instant()) }

    /**
     * Keeps what is in the wallet. With [explain], the difference is written down: missing cash as
     * spent, and extra cash as taken from the ATM.
     */
    fun countCash(counted: Money, explain: Boolean, today: LocalDate) = change { store ->
        val expected = store.cashCount().orElse(null)?.expected(store.all(), today)
        if (explain && expected != null && counted != expected) {
            store.save(explanation(counted.minus(expected), today))
        }
        store.saveCashCount(CashCount.of(counted, today, store.all()), clock.instant())
    }

    fun undoDelete() {
        val removed = (state.value as? State.Open)?.removed ?: return
        change { removed.bringBack(it) }
    }

    /** The message about what was deleted, or about the failed save, has been read. */
    fun dismissMessage() = mutableState.update {
        if (it is State.Open) it.copy(removed = null, saveFailed = false) else it
    }

    private fun change(removed: Removed? = null, work: (TokasStore) -> Unit) {
        scope.launch {
            val store = store ?: return@launch
            mutableState.value = try {
                work(store)
                store.addDueBills()
                store.read(removed)
            } catch (_: StoreException) {
                val before = mutableState.value as? State.Open ?: return@launch
                before.copy(removed = null, saveFailed = true)
            }
        }
    }

    private fun explanation(difference: Money, today: LocalDate): Entry {
        val now = clock.instant()
        return if (difference.isNegative) {
            Entry.expense(
                Money.ZERO.minus(difference), today, Category.OTHER, PaidWith.CASH,
                "Not written down", now,
            )
        } else {
            Entry.toCash(difference, today, "", now)
        }
    }

    private fun TokasStore.addDueBills(): Boolean {
        val day = today ?: return false
        val due = RegularBills.due(bills(), knownIds(), day, clock.instant())
        if (due.isNotEmpty()) saveAll(due)
        return due.isNotEmpty()
    }

    private fun TokasStore.knownIds(): Set<UUID> =
        all().mapTo(mutableSetOf()) { it.id } + deleted().map { it.id }

    private fun TokasStore.read(removed: Removed? = null) = State.Open(
        entries = all(),
        bills = bills(),
        goal = goal().orElse(null),
        cashCount = cashCount().orElse(null),
        lockWanted = lockWanted(),
        knownIds = knownIds(),
        removed = removed,
    )

    private fun Entry.changedNow() =
        Entry(id, kind, amount, day, category, paidWith, note, clock.instant())

    private fun RegularBill.changedNow() =
        RegularBill(id, name, amount, category, paidWith, dayOfMonth, first, clock.instant())
}
