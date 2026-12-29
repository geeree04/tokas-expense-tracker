package io.github.geeree04.tokas.screens

import io.github.geeree04.tokas.engine.CashCount
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.MonthEnd
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.RegularBill
import io.github.geeree04.tokas.engine.RegularBills
import io.github.geeree04.tokas.engine.guess.Categories
import io.github.geeree04.tokas.engine.guess.CategoryModel
import io.github.geeree04.tokas.engine.inbox.Draft
import io.github.geeree04.tokas.engine.inbox.Match
import io.github.geeree04.tokas.engine.inbox.Matcher
import io.github.geeree04.tokas.engine.receipt.PaymentNotice
import io.github.geeree04.tokas.engine.receipt.PaymentText
import io.github.geeree04.tokas.engine.receipt.Statement
import io.github.geeree04.tokas.engine.receipt.TextLine
import io.github.geeree04.tokas.engine.sky.SunTimes
import io.github.geeree04.tokas.screens.backup.Backup
import io.github.geeree04.tokas.screens.backup.BackupParts
import io.github.geeree04.tokas.screens.parts.title
import io.github.geeree04.tokas.screens.statement.PdfReader
import io.github.geeree04.tokas.screens.statement.PdfText
import io.github.geeree04.tokas.store.StoreException
import io.github.geeree04.tokas.store.SyncedStore
import io.github.geeree04.tokas.store.TokasStore
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.Optional
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Stands between the screens and the storage. There is one for the whole app, and it outlives the
 * screens: turning the phone does not stop a save.
 *
 * The disk is slow, so all work happens in order on one background thread. The screens watch
 * [state]. It changes only after the disk has the change, so what is shown is also saved.
 */
class TokasModel(
    private val clock: Clock = Clock.systemUTC(),
    private val pdfs: PdfReader = PdfReader { _, _ -> PdfText.Unreadable },
    loadCategories: () -> CategoryModel = { CategoryModel.NONE },
    backupParts: BackupParts? = null,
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
            /** Only the notifications of these apps are read. */
            val watchedApps: Set<String> = emptySet(),
            /** Ids of all entries, and of the deleted ones. */
            val knownIds: Set<UUID> = emptySet(),
            /** Ids of the entries that the app has read somewhere, such as on a receipt. */
            val readIds: Set<UUID> = emptySet(),
            /** What the app read by itself, newest payment first. It counts nowhere yet. */
            val waiting: List<Waiting> = emptyList(),
            /** A PDF that waits for its password. */
            val locked: LockedPdf? = null,
            /** What was just deleted and can still be brought back. */
            val removed: Removed? = null,
            /** What came out of reading something in; null once it has been shown. */
            val found: Found? = null,
            /** The last change was not saved, for example because the disk is full. */
            val saveFailed: Boolean = false,
        ) : State
    }

    /** @param match the entry that may be the same payment */
    data class Waiting(val draft: Draft, val match: Match?)

    /**
     * @param app the name that people know
     * @param at when it was first shown
     */
    class Notice(val app: String, val title: String, val text: String, val at: Instant)

    /** @param wasWrong a password was tried and did not fit */
    class LockedPdf internal constructor(
        val wasWrong: Boolean,
        internal val file: ByteArray,
        internal val otherwise: () -> Unit,
    )

    enum class Found { READING, NEW, KNOWN, NOTHING, NOT_ADDING_UP }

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

    private val learned = lazy(loadCategories)

    /** Null when there is nothing to copy to. */
    val backup: Backup? = backupParts?.let {
        Backup(
            it.account, it.notes, clock, scope, it.pause,
            onDisk = object : Backup.OnDisk {
                override fun <T : Any> use(work: (SyncedStore) -> T): T? =
                    runBlocking(disk) { store?.let(work) }
            },
            onNews = ::showNews,
        )
    }

    init {
        open()
        scope.launch(Dispatchers.IO) { learned.value.guess("") }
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
                backup?.soon()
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
                backup?.soon()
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

    fun saveMonthEnd(end: MonthEnd) = change { it.save(end.toSavings(clock.instant())) }

    /** Saved and deleted at once, so that it is known, and not asked again. */
    fun leaveMonthEnd(end: MonthEnd) = change {
        val entry = end.toSavings(clock.instant())
        it.save(entry)
        it.delete(entry.id, clock.instant())
    }

    /** Something is being read, which can take a moment. */
    fun startReading() = found(Found.READING)

    /** The text of a photo or of something shared; null when it could not be read. */
    fun readPayment(lines: List<TextLine>?) {
        val now = clock.instant()
        val today = now.atZone(SunTimes.MAURITIUS).toLocalDate()
        val draft = lines?.let { PaymentText.read(it, today, now).orElse(null) }
        if (draft == null) found(Found.NOTHING) else add(draft)
    }

    /** @param app its id, such as a package name */
    fun watch(app: String, wanted: Boolean) = change {
        val apps = it.watchedApps()
        it.saveWatchedApps(if (wanted) apps + app else apps - app, clock.instant())
    }

    /**
     * A notification of any app. Its text is only looked at when the app has been picked; [notice]
     * is not even asked for it otherwise. Whatever is on the screen stays there.
     */
    fun readNotice(app: String, notice: () -> Notice) {
        scope.launch {
            val store = store ?: return@launch
            try {
                if (app !in store.watchedApps()) return@launch
                val shown = notice()
                val now = clock.instant()
                val today = shown.at.atZone(SunTimes.MAURITIUS).toLocalDate()
                val draft = PaymentNotice.read(shown.app, shown.title, shown.text, shown.at, today, now)
                if (draft.isEmpty) return@launch
                store.addDrafts(listOf(store.categories().fill(draft.get())))
                val waiting = store.waiting()
                mutableState.update { if (it is State.Open) it.copy(waiting = waiting) else it }
            } catch (_: StoreException) {
                // Nobody asked for this, so there is nobody to tell. The bank statement has it too.
            }
        }
    }

    /**
     * A bank statement, or another PDF with a payment.
     *
     * @param otherwise when it holds no text about a payment. It may be a picture.
     */
    fun readPdf(
        file: ByteArray,
        password: String = "",
        otherwise: () -> Unit = { readPayment(null) },
    ) {
        startReading()
        // Not on the disk thread: a long statement takes a while, and saving should not wait.
        scope.launch(Dispatchers.IO) {
            when (val text = pdfs.read(file, password)) {
                PdfText.Locked -> ask(LockedPdf(password.isNotEmpty(), file, otherwise))
                PdfText.Unreadable -> otherwise()
                is PdfText.Pages -> readPages(text.pages, otherwise)
            }
        }
    }

    fun unlock(pdf: LockedPdf, password: String) {
        ask(null)
        readPdf(pdf.file, password, pdf.otherwise)
    }

    fun leaveLocked() = ask(null)

    private fun ask(pdf: LockedPdf?) {
        scope.launch {
            mutableState.update {
                if (it is State.Open) it.copy(locked = pdf, found = null) else it
            }
        }
    }

    private fun readPages(pages: List<List<TextLine>>, otherwise: () -> Unit) {
        val now = clock.instant()
        val today = now.atZone(SunTimes.MAURITIUS).toLocalDate()
        val statement = Statement.read(pages, today).orElse(null)
        if (statement != null) {
            // With one wrong row no other row is certain, so it is all or nothing.
            if (statement.addsUp()) add { statement.toDrafts(it, now) } else found(Found.NOT_ADDING_UP)
            return
        }
        val draft = pages.firstOrNull()?.let { PaymentText.read(it, today, now).orElse(null) }
        if (draft == null) otherwise() else add(draft)
    }

    /** For the screens, which never wait: the model helps as soon as it is loaded. */
    fun categories(entries: List<Entry>) = Categories(entries) { text ->
        if (learned.isInitialized()) learned.value.guess(text) else Optional.empty()
    }

    private fun TokasStore.categories() = Categories(all(), learned.value)

    fun forgetFound() = found(null)

    private fun add(draft: Draft) = add { listOf(it.fill(draft)) }

    /** They wait in the inbox. What was read before is left out. */
    private fun add(drafts: (Categories) -> List<Draft>) = change { store ->
        val before = store.drafts().size
        store.addDrafts(drafts(store.categories()))
        if (store.drafts().size > before) Found.NEW else Found.KNOWN
    }

    /** On the disk thread, so that it comes after the app has opened its data. */
    private fun found(found: Found?) {
        scope.launch {
            mutableState.update { if (it is State.Open) it.copy(found = found) else it }
        }
    }

    /** Keeps a complete draft as a payment of its own. */
    fun keep(draft: Draft) = change {
        val now = clock.instant()
        it.keepDraft(draft.id, draft.toEntry(now), now)
    }

    /** Keeps one entry for both, because they are the same payment. */
    fun join(draft: Draft, match: Match) = change {
        val now = clock.instant()
        it.keepDraft(draft.id, match.joinedWith(draft, now), now)
    }

    /**
     * Keeps everything that is complete and looks like nothing that is there already. Each one is
     * compared again, because one that was just kept can be the same payment as the next.
     */
    fun keepAll() = change { store ->
        for (draft in store.drafts().filter { it.isComplete }) {
            if (store.matcher().find(draft).isEmpty) {
                val now = clock.instant()
                store.keepDraft(draft.id, draft.toEntry(now), now)
            }
        }
    }

    /** Joins all that look like an entry. Two drafts never share one. */
    fun joinAll() = change { store ->
        for (draft in store.drafts()) {
            val match = store.matcher().find(draft).orElse(null)
            if (match != null && !match.expected) {
                val now = clock.instant()
                store.keepDraft(draft.id, match.joinedWith(draft, now), now)
            }
        }
    }

    fun throwAway(draft: Draft) = change(Removed(draft.title) { it.putBack(draft, clock.instant()) }) {
        it.throwAway(draft.id, clock.instant())
    }

    /**
     * Keeps a draft that was filled in by hand. When it now looks like a payment that is there
     * already, it goes on waiting, and the inbox asks.
     */
    fun fillIn(draft: Draft) = change { store ->
        store.changeDraft(draft)
        if (store.matcher().find(draft).isEmpty) {
            val now = clock.instant()
            store.keepDraft(draft.id, draft.toEntry(now), now)
        }
    }

    fun undoDelete() {
        val removed = (state.value as? State.Open)?.removed ?: return
        change { removed.bringBack(it) }
    }

    /** The message about what was deleted, or about the failed save, has been read. */
    fun dismissMessage() = mutableState.update {
        if (it is State.Open) it.copy(removed = null, saveFailed = false, found = null) else it
    }

    private fun change(removed: Removed? = null, work: (TokasStore) -> Any?) {
        scope.launch {
            val store = store ?: return@launch
            mutableState.value = try {
                val found = work(store) as? Found
                store.addDueBills()
                backup?.soon()
                store.read(removed).copy(found = found)
            } catch (_: StoreException) {
                val before = mutableState.value as? State.Open ?: return@launch
                before.copy(removed = null, saveFailed = true)
            }
        }
    }

    /** Another device had something new. Whatever is on the screen stays there. */
    private fun showNews() {
        scope.launch {
            val store = store ?: return@launch
            try {
                store.addDueBills()
                val fresh = store.read()
                mutableState.update {
                    if (it !is State.Open) return@update it
                    fresh.copy(
                        locked = it.locked, removed = it.removed, found = it.found,
                        saveFailed = it.saveFailed,
                    )
                }
            } catch (_: StoreException) {
                // It is in the storage, and is shown after the next change.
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
        val due = RegularBills.due(bills(), knownIds(), day)
        if (due.isNotEmpty()) saveAll(due)
        return due.isNotEmpty()
    }

    private fun TokasStore.knownIds(): Set<UUID> =
        all().mapTo(mutableSetOf()) { it.id } + deleted().map { it.id }

    private fun TokasStore.matcher() = Matcher(all(), bills(), knownIds(), seenBy())

    private fun TokasStore.waiting(): List<Waiting> {
        val drafts = drafts().ifEmpty { return emptyList() }
        val matcher = matcher()
        return drafts
            .sortedWith(compareByDescending(Draft::day).thenByDescending { it.foundAt })
            .map { Waiting(it, matcher.find(it).orElse(null)) }
    }

    private fun TokasStore.read(removed: Removed? = null) = State.Open(
        entries = all(),
        bills = bills(),
        goal = goal().orElse(null),
        cashCount = cashCount().orElse(null),
        lockWanted = lockWanted(),
        watchedApps = watchedApps(),
        knownIds = knownIds(),
        readIds = seenBy().keys,
        waiting = waiting(),
        removed = removed,
    )

    private fun Entry.changedNow() = withChangedAt(clock.instant())

    private fun RegularBill.changedNow() = withChangedAt(clock.instant())
}
