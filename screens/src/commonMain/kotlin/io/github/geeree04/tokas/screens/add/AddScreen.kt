package io.github.geeree04.tokas.screens.add

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.parts.FittingText
import io.github.geeree04.tokas.screens.parts.Pill
import io.github.geeree04.tokas.screens.parts.RoundButton
import io.github.geeree04.tokas.screens.parts.dayInSentence
import io.github.geeree04.tokas.screens.parts.dayLabel
import io.github.geeree04.tokas.screens.parts.icon
import io.github.geeree04.tokas.screens.parts.label
import io.github.geeree04.tokas.screens.parts.title
import io.github.geeree04.tokas.screens.receipt.ReceiptPhotos
import io.github.geeree04.tokas.screens.voice.ListeningCard
import io.github.geeree04.tokas.screens.voice.Voice
import java.time.LocalDate
import java.time.ZoneOffset

/** Adds an entry, or changes one: tap the buttons, or write or say a line such as "bus 40". */
@Composable
internal fun AddScreen(
    form: EntryForm,
    today: LocalDate,
    sky: Sky,
    usual: List<Entry>,
    onChange: (EntryForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    photos: ReceiptPhotos? = null,
    voice: Voice? = null,
    already: Entry? = null,
    guess: (String) -> Category? = { null },
) {
    var choosingDay by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    FormPage(
        sky = sky,
        amountText = form.amountText,
        onKey = { onChange(form.press(it)) },
        saveLabel = "Save ${form.amount?.format()}",
        missing = form.missing,
        onSave = onSave,
        onClose = onClose,
        modifier = modifier,
        onDelete = onDelete.takeIf { form.editing != null },
        corner = { DayButton(form.day, today, onClick = { choosingDay = true }) },
    ) {
        if (photos != null && form.editing == null && form.kind == EntryKind.EXPENSE) {
            PhotoChoice(photos)
        }
        if (form.editing == null && form.kind == EntryKind.EXPENSE && usual.isNotEmpty()) {
            UsualChoice(usual, onChoose = { onChange(form.repeat(it)) })
        }
        // Taking out cash is written down with the wallet, and only changed here.
        if (form.kind != EntryKind.TO_CASH) KindChoice(form, onChange)
        if (form.kind == EntryKind.EXPENSE) {
            CategoryChoice(form.category) { onChange(form.choose(it)) }
            Segments(
                PaidWith.entries, form.paidWith, { it.label },
                onChoose = { onChange(form.choose(it)) },
            )
        }
        if (form.kind == EntryKind.TO_SAVINGS || form.kind == EntryKind.FROM_SAVINGS) {
            Segments(
                listOf(EntryKind.TO_SAVINGS, EntryKind.FROM_SAVINGS), form.kind,
                { if (it == EntryKind.TO_SAVINGS) "Put aside" else "Take out" },
                onChoose = { onChange(form.choose(it)) },
            )
        }
        if (already != null) AlreadyThere(already, today, onSame = onClose)
        Words(voice.takeIf { form.editing == null }) {
            TextLine(
                form.words,
                onChange = { onChange(form.write(it, today, guess)) },
                name = "What was it?",
                hint = if (form.editing != null) "Note" else hint(form.kind),
                onDone = { if (form.missing == null) onSave() else focus.clearFocus() },
            )
        }
    }

    if (voice != null) {
        LaunchedEffect(voice.state) {
            (voice.state as? Voice.State.Heard)?.let {
                onChange(form.hear(it.guesses, today, guess))
                voice.stop()
            }
        }
        // Never listens when this page is not there.
        DisposableEffect(voice) { onDispose(voice::stop) }
    }

    if (choosingDay) {
        DayDialog(
            form.day,
            onChoose = {
                onChange(form.choose(it))
                choosingDay = false
            },
            onClose = { choosingDay = false },
        )
    }
}

/** Only says so; saving is still possible, because it can be a second payment. */
@Composable
private fun AlreadyThere(entry: Entry, today: LocalDate, onSame: () -> Unit) {
    val colors = LocalTokasColors.current
    Row(
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "ToKas already has ${entry.title}, ${entry.amount.format()}, " +
                "${dayInSentence(entry.day, today)}.",
            Modifier.weight(1f).padding(start = 4.dp),
            color = colors.ink,
            fontSize = 15.sp,
        )
        Pill(onSame, background = colors.line) {
            Text("The same", color = colors.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The text line, with a button to speak instead. */
@Composable
private fun Words(voice: Voice?, textLine: @Composable () -> Unit) {
    val colors = LocalTokasColors.current
    val state = voice?.state
    if (state is Voice.State.Listening) return ListeningCard(voice, state)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { textLine() }
        if (voice != null) {
            RoundButton(
                Icons.Microphone, "Say it", { voice.listen(voice.language) },
                background = colors.card, tint = colors.selected,
            )
        }
    }
    if (state is Voice.State.Problem) {
        Text(
            state.reason,
            Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = colors.ink,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun DayButton(day: LocalDate, today: LocalDate, onClick: () -> Unit) {
    val colors = LocalTokasColors.current
    Pill(onClick) {
        Icon(Icons.Calendar, contentDescription = "Day", Modifier.size(18.dp), colors.selected)
        Text(
            dayLabel(day, today),
            color = colors.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Instead of typing: photograph the receipt, or pick a photo of it. */
@Composable
private fun PhotoChoice(photos: ReceiptPhotos) {
    val colors = LocalTokasColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((icon, text, action) in listOf(
            Triple(Icons.Camera, "Receipt", photos::take),
            Triple(Icons.Photo, "From a photo", photos::choose),
        )) {
            Pill({ action() }, Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, Modifier.size(20.dp), colors.selected)
                FittingText(text, largest = 15.sp)
            }
        }
    }
}

/** What is paid again and again: one tap fills in everything. */
@Composable
private fun UsualChoice(usual: List<Entry>, onChoose: (Entry) -> Unit) {
    val colors = LocalTokasColors.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (entry in usual) {
            Pill({ onChoose(entry) }) {
                val category = entry.category!!
                Icon(category.icon, contentDescription = null, Modifier.size(18.dp), colors.of(category))
                Column(Modifier.widthIn(max = 140.dp)) {
                    Text(
                        entry.title,
                        color = colors.ink,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        entry.amount.format(),
                        color = colors.quietInk,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun KindChoice(form: EntryForm, onChange: (EntryForm) -> Unit) {
    // Both directions of saving are one choice here; the direction is asked below it.
    val shown = if (form.kind == EntryKind.FROM_SAVINGS) EntryKind.TO_SAVINGS else form.kind
    Segments(
        listOf(EntryKind.EXPENSE, EntryKind.INCOME, EntryKind.TO_SAVINGS), shown,
        {
            when (it) {
                EntryKind.INCOME -> "Money in"
                EntryKind.EXPENSE -> "Expense"
                else -> "Savings"
            }
        },
        onChoose = { if (it != shown) onChange(form.choose(it)) },
    )
}

private fun hint(kind: EntryKind): String = when (kind) {
    EntryKind.EXPENSE -> "Or write it: bus 40"
    EntryKind.INCOME -> "Or write it: salary 40,000"
    else -> "Note"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayDialog(day: LocalDate, onChoose: (LocalDate) -> Unit, onClose: () -> Unit) {
    // The picker counts in UTC, whatever the time zone is.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    val chosen = state.selectedDateMillis ?: return@TextButton
                    onChoose(LocalDate.ofEpochDay(Math.floorDiv(chosen, MILLIS_IN_A_DAY)))
                },
                enabled = state.selectedDateMillis != null,
            ) { Text("Choose") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    ) {
        DatePicker(state)
    }
}

private const val MILLIS_IN_A_DAY = 24 * 60 * 60 * 1000L
