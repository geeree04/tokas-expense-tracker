package io.github.geeree04.tokas.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.GoalCheck
import io.github.geeree04.tokas.engine.MonthEnd
import io.github.geeree04.tokas.engine.MonthSummary
import io.github.geeree04.tokas.engine.Months
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.RegularBills
import io.github.geeree04.tokas.engine.Usual
import io.github.geeree04.tokas.engine.ask.Rephraser
import io.github.geeree04.tokas.engine.inbox.Matcher
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.engine.sky.SunTimes
import io.github.geeree04.tokas.screens.add.AddScreen
import io.github.geeree04.tokas.screens.add.EntryForm
import io.github.geeree04.tokas.screens.ask.AskScreen
import io.github.geeree04.tokas.screens.backup.BackupCard
import io.github.geeree04.tokas.screens.home.HomeScreen
import io.github.geeree04.tokas.screens.inbox.InboxScreen
import io.github.geeree04.tokas.screens.lock.AppLock
import io.github.geeree04.tokas.screens.lock.DeviceLock
import io.github.geeree04.tokas.screens.lock.LockScreen
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.months.MonthsScreen
import io.github.geeree04.tokas.screens.notices.NoticeApps
import io.github.geeree04.tokas.screens.notices.NoticesScreen
import io.github.geeree04.tokas.screens.parts.BottomBar
import io.github.geeree04.tokas.screens.parts.ContentWidth
import io.github.geeree04.tokas.screens.parts.Tab
import io.github.geeree04.tokas.screens.parts.WithRoom
import io.github.geeree04.tokas.screens.plan.AtmPage
import io.github.geeree04.tokas.screens.plan.BillForm
import io.github.geeree04.tokas.screens.plan.BillPage
import io.github.geeree04.tokas.screens.plan.CountPage
import io.github.geeree04.tokas.screens.plan.GoalPage
import io.github.geeree04.tokas.screens.plan.LockChoice
import io.github.geeree04.tokas.screens.plan.PlanScreen
import io.github.geeree04.tokas.screens.receipt.ReceiptPhotos
import io.github.geeree04.tokas.screens.statement.PasswordQuestion
import io.github.geeree04.tokas.screens.voice.Voice
import io.github.geeree04.tokas.store.StoreException
import io.github.geeree04.tokas.sync.SyncException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay

private const val MESSAGE_MILLIS = 6_000L
private const val BETWEEN_COPIES = 5 * 60_000L

/**
 * The whole app. Android and Windows both open this.
 *
 * @param device the lock of the phone; null where there is none to ask, as on Windows
 * @param photos null where receipts cannot be photographed
 * @param voice null where the phone cannot turn speech into text by itself
 * @param noticeApps null where the notifications of other apps cannot be read
 * @param onStatement lets someone choose the PDF of a statement; null where that is not possible
 * @param rephraser an AI model on this device that helps to read questions; it never sees amounts
 * @param juiceAsked the quick button "Paid by Juice" was tapped outside the app
 * @param onJuiceOpened its page is open now
 */
@Composable
fun App(
    model: TokasModel,
    clock: Clock = Clock.systemUTC(),
    lock: AppLock = remember { AppLock { 0 } },
    device: DeviceLock? = null,
    photos: ReceiptPhotos? = null,
    voice: Voice? = null,
    noticeApps: NoticeApps? = null,
    onStatement: (() -> Unit)? = null,
    rephraser: Rephraser = Rephraser.NONE,
    juiceAsked: Boolean = false,
    onJuiceOpened: () -> Unit = {},
) {
    val now by currentTime(clock)
    val sky = remember(now) { Sky.at(now) }
    val state by model.state.collectAsState()
    // Keeps what was being filled in while the app is locked.
    val keeper = rememberSaveableStateHolder()

    TokasTheme(sky) {
        Box(Modifier.fillMaxSize().background(LocalTokasColors.current.background)) {
            when (val current = state) {
                // Opening takes a moment only, so a waiting message would just flicker.
                TokasModel.State.Opening -> Unit
                is TokasModel.State.Closed -> CannotOpen(current.reason, onRetry = model::open)
                is TokasModel.State.Open -> {
                    val locked =
                        current.lockWanted && device != null && device.isSet && lock.isLocked
                    if (locked) {
                        // The rest of the app is not under this: it is not there at all.
                        LockScreen(sky, onUnlock = { device.ask { if (it) lock.unlock() } })
                    } else {
                        keeper.SaveableStateProvider("app") {
                            WithRoom {
                                OpenApp(
                                    model, current, now, sky, clock, lock, device, photos,
                                    voice, noticeApps, onStatement, rephraser, juiceAsked,
                                    onJuiceOpened,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenApp(
    model: TokasModel,
    state: TokasModel.State.Open,
    now: Instant,
    sky: Sky,
    clock: Clock,
    lock: AppLock,
    device: DeviceLock?,
    photos: ReceiptPhotos?,
    voice: Voice?,
    noticeApps: NoticeApps?,
    onStatement: (() -> Unit)?,
    rephraser: Rephraser,
    juiceAsked: Boolean,
    onJuiceOpened: () -> Unit,
) {
    val today = now.atZone(SunTimes.MAURITIUS).toLocalDate()
    LaunchedEffect(model, today) { model.startDay(today) }
    val backup = model.backup
    val backupState = backup?.state?.collectAsState()?.value
    // Also brings in what another device wrote in the meantime.
    if (backup != null) {
        LaunchedEffect(backup) {
            while (true) {
                backup.soon()
                delay(BETWEEN_COPIES)
            }
        }
    }
    var page by rememberSaveable(stateSaver = Page.saver(state)) { mutableStateOf(Page.Tabs) }
    // Kept here, so that closing a page leads back to where it was opened.
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val thisMonth = YearMonth.from(today)
    // Goes to the new month when one begins while the app is open.
    var chosenMonth by rememberSaveable(thisMonth) { mutableStateOf(thisMonth) }

    LaunchedEffect(state.found) {
        if (state.found == TokasModel.Found.NEW) {
            page = Page.Inbox
            model.forgetFound()
        }
    }

    LaunchedEffect(juiceAsked) {
        if (juiceAsked) {
            page = Page.OfEntry(EntryForm.new(today).choose(PaidWith.JUICE))
            onJuiceOpened()
        }
    }

    val goal = remember(state, today) {
        state.goal?.let { goal ->
            val month = MonthSummary.of(YearMonth.from(today), state.entries)
            val coming =
                RegularBills.stillToCome(state.bills, state.knownIds, today)
            GoalCheck.of(month, goal, coming)
        }
    }
    val cash = remember(state, today) { state.cashCount?.expected(state.entries, today) }

    // Only made when someone writes something.
    val categories by remember(state.entries) { lazy { model.categories(state.entries) } }
    val guess = { words: String -> categories.of(words, today).orElse(null) }

    AnimatedContent(
        targetState = page,
        contentKey = { it.name },
        transitionSpec = {
            if (targetState.isDeeperThan(initialState)) {
                slideInVertically { it / 3 } + fadeIn() togetherWith fadeOut()
            } else {
                fadeIn() togetherWith slideOutVertically { it / 3 } + fadeOut()
            }
        },
    ) { shown ->
        // While a page slides away it can still be tapped. That must not save a second time.
        val whileOpen = { action: () -> Unit -> if (page.name == shown.name) action() }
        val close = { whileOpen { page = shown.back ?: Page.Tabs } }
        val closeAfter = { action: () -> Unit ->
            whileOpen {
                action()
                page = shown.back ?: Page.Tabs
            }
        }
        if (shown.back != null) LocalBackHandler.current { close() }

        when (shown) {
            Page.Tabs -> TabsPage(
                model, state, today, sky, goal, tab, chosenMonth,
                signInAgain = backupState?.on == true &&
                    backupState.problem == SyncException.Reason.SIGN_IN,
                onTab = { tab = it },
                onMonth = { chosenMonth = it },
                onOpen = { page = it },
            )
            is Page.OfEntry -> AddScreen(
                form = shown.form,
                today = today,
                sky = sky,
                usual = remember(state.entries, today) { Usual.of(state.entries, today, 3) },
                onChange = { form -> whileOpen { page = Page.OfEntry(form) } },
                onSave = { closeAfter { model.save(shown.form.toEntry(today, clock.instant())) } },
                onDelete = { closeAfter { shown.form.editing?.let(model::delete) } },
                onClose = close,
                // Closed first: afterwards the inbox opens, or home says what went wrong.
                photos = photos?.let { camera ->
                    object : ReceiptPhotos {
                        override fun take() = closeAfter(camera::take)
                        override fun choose() = closeAfter(camera::choose)
                    }
                },
                voice = voice,
                guess = guess,
                already = remember(state, shown.form) {
                    val amount = shown.form.amount.takeIf { shown.form.editing == null }
                    amount?.let {
                        Matcher.alreadyRead(
                            state.entries, state.readIds, shown.form.kind, it, shown.form.day,
                        ).orElse(null)
                    }
                },
            )
            Page.Plan -> PlanScreen(
                goal = goal,
                bills = state.bills,
                cash = cash,
                today = today,
                sky = sky,
                onGoal = { page = Page.Goal },
                onBill = { bill ->
                    page = Page.OfBill(if (bill == null) BillForm.new(today) else BillForm.edit(bill))
                },
                onCount = { page = Page.Count },
                onAtm = { page = Page.Atm },
                onClose = close,
                lock = device?.let {
                    LockChoice(state.lockWanted, device.isSet) { wanted ->
                        // Asked both ways: nobody else can turn it off, and nobody turns on
                        // something that they cannot open.
                        device.ask { yes ->
                            if (yes) {
                                lock.unlock()
                                model.saveLockWanted(wanted)
                            }
                        }
                    }
                },
                // Closed first: afterwards the inbox opens, or home says what went wrong.
                onStatement = onStatement?.let { choose -> { closeAfter(choose) } },
                watchedApps = state.watchedApps.size,
                onNotices = noticeApps?.let { { page = Page.Notices } },
                backup = backup?.let { { BackupCard(it, backupState!!, today) } },
                message = {
                    Message(state, onUndo = model::undoDelete, onDone = model::dismissMessage)
                },
            )
            Page.Notices -> noticeApps?.let { apps ->
                NoticesScreen(
                    apps = apps,
                    watched = state.watchedApps,
                    sky = sky,
                    onWatch = { app, wanted -> model.watch(app.id, wanted) },
                    onClose = close,
                )
            }
            is Page.OfBill -> BillPage(
                form = shown.form,
                sky = sky,
                onChange = { form -> whileOpen { page = Page.OfBill(form) } },
                onSave = { closeAfter { model.saveBill(shown.form.toBill(today, clock.instant())) } },
                onDelete = { closeAfter { shown.form.editing?.let(model::deleteBill) } },
                onClose = close,
            )
            Page.Ask -> AskScreen(
                entries = state.entries,
                today = today,
                sky = sky,
                rephraser = rephraser,
                onEntry = { page = Page.OfEntry(EntryForm.edit(it)) },
                onClose = close,
            )
            Page.Inbox -> InboxScreen(
                waiting = state.waiting,
                today = today,
                sky = sky,
                onKeep = model::keep,
                onJoin = model::join,
                onFillIn = { page = Page.OfDraft(it, EntryForm.fillIn(it)) },
                onThrowAway = model::throwAway,
                onKeepAll = model::keepAll,
                onJoinAll = model::joinAll,
                onClose = close,
                message = {
                    Message(state, onUndo = model::undoDelete, onDone = model::dismissMessage)
                },
            )
            is Page.OfDraft -> AddScreen(
                form = shown.form,
                today = today,
                sky = sky,
                usual = emptyList(),
                onChange = { form -> whileOpen { page = shown.copy(form = form) } },
                onSave = { closeAfter { model.fillIn(shown.form.toDraft(shown.draft, today)) } },
                onDelete = {},
                onClose = close,
                guess = guess,
            )
            Page.Goal -> GoalPage(
                state.goal, sky,
                onSave = { goal -> closeAfter { model.saveGoal(goal) } },
                onClose = close,
            )
            Page.Count -> CountPage(
                cash, sky,
                onSave = { counted, explain ->
                    closeAfter { model.countCash(counted, explain, today) }
                },
                onClose = close,
            )
            Page.Atm -> AtmPage(
                sky,
                onSave = { amount ->
                    closeAfter { model.save(Entry.toCash(amount, today, "", clock.instant())) }
                },
                onClose = close,
            )
        }
    }
    state.locked?.let { pdf ->
        key(pdf) {
            PasswordQuestion(
                wasWrong = pdf.wasWrong,
                onOpen = { model.unlock(pdf, it) },
                onCancel = model::leaveLocked,
            )
        }
    }
}

/** The home screen and the months, with the bar to change between them. */
@Composable
private fun TabsPage(
    model: TokasModel,
    state: TokasModel.State.Open,
    today: LocalDate,
    sky: Sky,
    goal: GoalCheck?,
    tab: Tab,
    chosenMonth: YearMonth,
    signInAgain: Boolean,
    onTab: (Tab) -> Unit,
    onMonth: (YearMonth) -> Unit,
    onOpen: (Page) -> Unit,
) {
    val thisMonth = YearMonth.from(today)
    val months = remember(state.entries, thisMonth) { Months.all(state.entries, thisMonth) }
    val openEntry = { entry: Entry -> onOpen(Page.OfEntry(EntryForm.edit(entry))) }

    if (tab != Tab.HOME) LocalBackHandler.current { onTab(Tab.HOME) }
    Box(Modifier.fillMaxSize()) {
        Crossfade(tab) { shownTab ->
            when (shownTab) {
                Tab.HOME -> HomeScreen(
                    month = months.first { it.month() == thisMonth },
                    today = today,
                    sky = sky,
                    goal = goal,
                    waiting = state.waiting.size,
                    onInbox = { onOpen(Page.Inbox) },
                    signInAgain = signInAgain,
                    monthEnd = remember(state, today) {
                        MonthEnd.of(state.entries, state.knownIds, today).orElse(null)
                    },
                    onMonthEnd = { end, save ->
                        if (save) model.saveMonthEnd(end) else model.leaveMonthEnd(end)
                    },
                    onMonths = { onTab(Tab.MONTHS) },
                    onPlan = { onOpen(Page.Plan) },
                    onEntry = openEntry,
                )
                Tab.MONTHS -> MonthsScreen(
                    months = months,
                    chosen = chosenMonth,
                    today = today,
                    sky = sky,
                    onChoose = onMonth,
                    onAsk = { onOpen(Page.Ask) },
                    onEntry = openEntry,
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Message(state, onUndo = model::undoDelete, onDone = model::dismissMessage)
            BottomBar(
                selected = tab,
                night = isNight(sky),
                onSelect = onTab,
                onAdd = { onOpen(Page.OfEntry(EntryForm.new(today))) },
            )
        }
    }
}

/** Says what was deleted, with a way back, what was read, or that a change was not saved. */
@Composable
private fun Message(state: TokasModel.State.Open, onUndo: () -> Unit, onDone: () -> Unit) {
    val text = when {
        state.saveFailed -> "This was not saved. Is the storage full?"
        state.removed != null -> "Deleted ${state.removed.title}"
        else -> state.found?.words ?: return
    }
    val canUndo = state.removed != null && !state.saveFailed
    val colors = LocalTokasColors.current
    LaunchedEffect(state) {
        // A failed save stays until it is read.
        if (!state.saveFailed) {
            delay(MESSAGE_MILLIS)
            onDone()
        }
    }
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .widthIn(max = ContentWidth)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.ink)
            .padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f, fill = false).padding(vertical = 10.dp),
            color = colors.background,
            fontSize = 15.sp,
            maxLines = 2,
        )
        TextButton(if (canUndo) onUndo else onDone) {
            Text(
                if (canUndo) "Undo" else "OK",
                color = colors.background,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private val TokasModel.Found.words: String?
    get() = when (this) {
        TokasModel.Found.READING -> "Reading the payment"
        TokasModel.Found.NEW -> null
        TokasModel.Found.KNOWN -> "You have read this one before"
        TokasModel.Found.NOTHING -> "ToKas found no payment in this"
        TokasModel.Found.NOT_ADDING_UP ->
            "The sums in this statement do not add up, so nothing was added"
    }

/** The data cannot be opened. It is never deleted, so this only explains and tries again. */
@Composable
private fun CannotOpen(reason: StoreException.Reason, onRetry: () -> Unit) {
    val colors = LocalTokasColors.current
    Column(
        Modifier.fillMaxSize().navigationBarsPadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "ToKas cannot open your data",
            color = colors.ink,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            when (reason) {
                StoreException.Reason.TOO_NEW ->
                    "It was saved by a newer version of ToKas. Install the newest version to see it."
                StoreException.Reason.CANNOT_UNLOCK ->
                    "Its key does not fit, or the file is damaged. Nothing was deleted."
                StoreException.Reason.FAILED ->
                    "Reading it did not work. Nothing was deleted. Is the storage full?"
            },
            color = colors.quietInk,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )
        TextButton(onRetry) {
            Text("Try again", color = colors.selected, fontWeight = FontWeight.Bold)
        }
    }
}

/** Looks at the clock again every ten seconds, which is often enough for a smooth sunset. */
@Composable
private fun currentTime(clock: Clock) = produceState(clock.instant(), clock) {
    while (true) {
        delay(10_000)
        value = clock.instant()
    }
}
