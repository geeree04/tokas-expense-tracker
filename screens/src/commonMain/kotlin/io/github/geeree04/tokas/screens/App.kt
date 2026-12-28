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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.geeree04.tokas.engine.Months
import io.github.geeree04.tokas.engine.Usual
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.engine.sky.SunTimes
import io.github.geeree04.tokas.screens.add.AddScreen
import io.github.geeree04.tokas.screens.add.EntryForm
import io.github.geeree04.tokas.screens.home.HomeScreen
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.months.MonthsScreen
import io.github.geeree04.tokas.screens.parts.BottomBar
import io.github.geeree04.tokas.screens.parts.ContentWidth
import io.github.geeree04.tokas.screens.parts.Tab
import io.github.geeree04.tokas.screens.parts.title
import io.github.geeree04.tokas.store.StoreException
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.delay

private const val MESSAGE_MILLIS = 6_000L

/** The whole app. Android and Windows both open this. */
@Composable
fun App(model: TokasModel, clock: Clock = Clock.systemUTC()) {
    val now by currentTime(clock)
    val sky = remember(now) { Sky.at(now) }
    val state by model.state.collectAsState()

    TokasTheme(sky) {
        Box(Modifier.fillMaxSize().background(LocalTokasColors.current.background)) {
            when (val current = state) {
                // Opening takes a moment only, so a waiting message would just flicker.
                TokasModel.State.Opening -> Unit
                is TokasModel.State.Closed -> CannotOpen(current.reason, onRetry = model::open)
                is TokasModel.State.Open -> OpenApp(model, current, now, sky, clock)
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
) {
    val today = now.atZone(SunTimes.MAURITIUS).toLocalDate()
    val thisMonth = YearMonth.from(today)
    val months = remember(state.entries, thisMonth) { Months.all(state.entries, thisMonth) }

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    // Goes to the new month when one begins while the app is open.
    var chosenMonth by rememberSaveable(thisMonth) { mutableStateOf(thisMonth) }
    var form by rememberSaveable(
        stateSaver = Saver<EntryForm?, ArrayList<String>>(
            save = { form -> form?.let { ArrayList(it.toTexts()) } },
            restore = { EntryForm.fromTexts(it, state.entries) },
        ),
    ) { mutableStateOf<EntryForm?>(null) }
    val usual = remember(state.entries, today) { Usual.of(state.entries, today, 3) }
    val openEntry = { entry: Entry -> form = EntryForm.edit(entry) }

    AnimatedContent(
        targetState = form != null,
        transitionSpec = {
            if (targetState) {
                slideInVertically { it / 3 } + fadeIn() togetherWith fadeOut()
            } else {
                fadeIn() togetherWith slideOutVertically { it / 3 } + fadeOut()
            }
        },
    ) { adding ->
        // While the screen slides away, it still shows the form as it was.
        val shown = remember { mutableStateOf(form) }.also { if (form != null) it.value = form }
        val current = shown.value
        if (adding && current != null) {
            LocalBackHandler.current { form = null }
            AddScreen(
                form = current,
                today = today,
                sky = sky,
                usual = usual,
                onChange = { if (form != null) form = it },
                onSave = {
                    // A second tap while the screen slides away must not save again.
                    if (form != null) {
                        model.save(current.toEntry(today, clock.instant()))
                        form = null
                    }
                },
                onDelete = {
                    current.editing?.let { model.delete(it.id) }
                    form = null
                },
                onClose = { form = null },
            )
        } else {
            Box(Modifier.fillMaxSize()) {
                if (tab != Tab.HOME) LocalBackHandler.current { tab = Tab.HOME }
                Crossfade(tab) { shownTab ->
                    when (shownTab) {
                        Tab.HOME -> HomeScreen(
                            month = months.first { it.month() == thisMonth },
                            today = today,
                            sky = sky,
                            onMonths = { tab = Tab.MONTHS },
                            onEntry = openEntry,
                        )
                        Tab.MONTHS -> MonthsScreen(
                            months = months,
                            chosen = chosenMonth,
                            today = today,
                            sky = sky,
                            onChoose = { chosenMonth = it },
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
                        onSelect = { tab = it },
                        onAdd = { form = EntryForm.new(today) },
                    )
                }
            }
        }
    }
}

/** Says that something was deleted, with a way back, or that a change was not saved. */
@Composable
private fun Message(state: TokasModel.State.Open, onUndo: () -> Unit, onDone: () -> Unit) {
    val deleted = state.justDeleted
    if (deleted == null && !state.saveFailed) return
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
            if (state.saveFailed) "This was not saved. Is the storage full?"
            else "Deleted ${deleted!!.title}",
            Modifier.weight(1f, fill = false).padding(vertical = 10.dp),
            color = colors.background,
            fontSize = 15.sp,
            maxLines = 2,
        )
        TextButton(if (state.saveFailed) onDone else onUndo) {
            Text(
                if (state.saveFailed) "OK" else "Undo",
                color = colors.background,
                fontWeight = FontWeight.Bold,
            )
        }
    }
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
