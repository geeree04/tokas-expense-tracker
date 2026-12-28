package io.github.geeree04.tokas.screens.add

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LagoonScene
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.ScenePalette
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.parts.ContentWidth
import io.github.geeree04.tokas.screens.parts.FittingText
import io.github.geeree04.tokas.screens.parts.Pill
import io.github.geeree04.tokas.screens.parts.RoundButton
import io.github.geeree04.tokas.screens.parts.dayLabel
import io.github.geeree04.tokas.screens.parts.icon
import io.github.geeree04.tokas.screens.parts.label
import io.github.geeree04.tokas.screens.parts.limitedSp
import io.github.geeree04.tokas.screens.parts.title
import java.time.LocalDate
import java.time.ZoneOffset

/** Adds an entry, or changes one: tap the buttons, or write a line such as "bus 40". */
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
) {
    val colors = LocalTokasColors.current
    var choosingDay by remember { mutableStateOf(false) }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(
        modifier.fillMaxSize().background(colors.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (isNight(sky)) {
            NightSky(Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxWidth().background(ScenePalette.of(sky).skyTop)) {
                LagoonScene(
                    sky, Modifier.padding(top = statusBar).fillMaxWidth().height(256.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = statusBar)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier
                        .widthIn(max = ContentWidth + 32.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .heightIn(min = 172.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TopRow(form, today, onClose, onDay = { choosingDay = true })
                    Amount(form)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(if (isNight(sky)) Color.Transparent else colors.background)
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.widthIn(max = ContentWidth),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (form.editing == null && form.kind == EntryKind.EXPENSE && usual.isNotEmpty()) {
                            UsualChoice(usual, onChoose = { onChange(form.repeat(it)) })
                        }
                        KindChoice(form, onChange)
                        if (form.kind == EntryKind.EXPENSE) {
                            CategoryChoice(form, onChange)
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
                        Words(form, today, onChange, onSave)
                        Keys(onPress = { onChange(form.press(it)) })
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
            SaveRow(form, onSave, onDelete)
        }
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

@Composable
private fun TopRow(form: EntryForm, today: LocalDate, onClose: () -> Unit, onDay: () -> Unit) {
    val colors = LocalTokasColors.current
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(
            Icons.Close, "Close", onClose, background = colors.card, tint = colors.ink,
        )
        Spacer(Modifier.weight(1f))
        Pill(onDay) {
            Icon(Icons.Calendar, contentDescription = "Day", Modifier.size(18.dp), colors.selected)
            Text(
                dayLabel(form.day, today),
                color = colors.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun Amount(form: EntryForm) {
    val colors = LocalTokasColors.current
    Row(
        Modifier.padding(top = 2.dp).semantics(mergeDescendants = true) {
            contentDescription = "Amount: Rs ${withCommas(form.amountText)}"
        },
    ) {
        Text(
            "Rs ",
            Modifier.alignByBaseline(),
            color = colors.ink,
            fontSize = limitedSp(26, largestScale = 1.3f),
            fontWeight = FontWeight.Bold,
        )
        FittingText(
            withCommas(form.amountText),
            largest = limitedSp(64, largestScale = 1f),
            modifier = Modifier.alignByBaseline().weight(1f, fill = false),
            weight = FontWeight.ExtraBold,
        )
    }
}

/** "1285.5" becomes "1,285.5", also while it is still being typed. */
internal fun withCommas(text: String): String {
    val rupees = text.substringBefore('.').ifEmpty { "0" }
    val grouped = rupees.reversed().chunked(3).joinToString(",").reversed()
    return if ('.' in text) "$grouped.${text.substringAfter('.')}" else grouped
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

@Composable
private fun CategoryChoice(form: EntryForm, onChange: (EntryForm) -> Unit) {
    val colors = LocalTokasColors.current
    Row(Modifier.fillMaxWidth()) {
        for (category in Category.entries) {
            val chosen = category == form.category
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .selectable(chosen, role = Role.RadioButton) { onChange(form.choose(category)) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val color = colors.of(category)
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (chosen) color else colors.card),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        category.icon,
                        contentDescription = null,
                        Modifier.size(24.dp),
                        if (chosen) Color.White else color,
                    )
                }
                FittingText(
                    category.label,
                    largest = 12.sp,
                    weight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                    align = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun <T> Segments(
    choices: List<T>,
    chosen: T,
    label: (T) -> String,
    onChoose: (T) -> Unit,
) {
    val colors = LocalTokasColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.line)
            .padding(4.dp),
    ) {
        for (choice in choices) {
            val isChosen = choice == chosen
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isChosen) colors.card else Color.Transparent)
                    .selectable(isChosen, role = Role.RadioButton) { onChoose(choice) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                FittingText(
                    label(choice),
                    largest = 15.sp,
                    weight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

// The newer text field keeps its own text. Here the form is the one place that holds it.
@Suppress("DEPRECATION")
@Composable
private fun Words(
    form: EntryForm,
    today: LocalDate,
    onChange: (EntryForm) -> Unit,
    onSave: () -> Unit,
) {
    val colors = LocalTokasColors.current
    val focus = LocalFocusManager.current
    BasicTextField(
        value = form.words,
        onValueChange = { onChange(form.write(it, today)) },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "What was it?" },
        textStyle = LocalTextStyle.current.copy(color = colors.ink, fontSize = 16.sp),
        singleLine = true,
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = { if (form.missing == null) onSave() else focus.clearFocus() },
        ),
        decorationBox = { field ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.card)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (form.words.isEmpty()) {
                    Text(
                        if (form.editing != null) "Note" else hint(form.kind),
                        color = colors.quietInk,
                        fontSize = 16.sp,
                        maxLines = 1,
                    )
                }
                field()
            }
        },
    )
}

private fun hint(kind: EntryKind): String = when (kind) {
    EntryKind.EXPENSE -> "Or write it: bus 40"
    EntryKind.INCOME -> "Or write it: salary 40,000"
    else -> "Note"
}

@Composable
private fun Keys(onPress: (Key) -> Unit) {
    val colors = LocalTokasColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in Key.entries.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (key in row) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.card)
                            .clickable(role = Role.Button) { onPress(key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (key == Key.DELETE) {
                            Icon(Icons.Backspace, key.label, Modifier.size(24.dp), colors.ink)
                        } else {
                            Text(
                                key.label,
                                color = colors.ink,
                                fontSize = limitedSp(24, largestScale = 1.4f),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveRow(form: EntryForm, onSave: () -> Unit, onDelete: () -> Unit) {
    val colors = LocalTokasColors.current
    val missing = form.missing
    Row(
        Modifier
            .navigationBarsPadding()
            .widthIn(max = ContentWidth + 32.dp)
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (form.editing != null) {
            RoundButton(
                Icons.Trash, "Delete entry", onDelete,
                size = 56.dp, background = colors.card, tint = colors.onChip,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (missing == null) colors.accent else colors.line)
                .clickable(enabled = missing == null, role = Role.Button, onClick = onSave)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            FittingText(
                missing ?: "Save ${form.amount!!.format()}",
                largest = 18.sp,
                color = if (missing == null) colors.onAccent else colors.quietInk,
                weight = FontWeight.ExtraBold,
            )
        }
    }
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
