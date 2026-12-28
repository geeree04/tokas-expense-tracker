package io.github.geeree04.tokas.screens.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.RegularBill
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.engine.text.AmountText
import io.github.geeree04.tokas.screens.add.CategoryChoice
import io.github.geeree04.tokas.screens.add.FormPage
import io.github.geeree04.tokas.screens.add.Segments
import io.github.geeree04.tokas.screens.add.TextLine
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.parts.CardTitle
import io.github.geeree04.tokas.screens.parts.label
import io.github.geeree04.tokas.screens.parts.limitedSp
import io.github.geeree04.tokas.screens.parts.ordinal
import io.github.geeree04.tokas.screens.parts.plainText

@Composable
internal fun BillPage(
    form: BillForm,
    sky: Sky,
    onChange: (BillForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val focus = LocalFocusManager.current
    FormPage(
        sky = sky,
        amountText = form.amountText,
        onKey = { onChange(form.copy(amountText = it.after(form.amountText))) },
        saveLabel = "Save ${form.amount?.format()} a month",
        missing = form.missing,
        onSave = onSave,
        onClose = onClose,
        onDelete = onDelete.takeIf { form.editing != null },
    ) {
        TextLine(
            form.name,
            onChange = { onChange(form.copy(name = it.take(RegularBill.LONGEST_NAME))) },
            name = "Name of the bill",
            hint = "What is it? Rent, internet...",
            onDone = { focus.clearFocus() },
        )
        CategoryChoice(form.category) { onChange(form.copy(category = it)) }
        Segments(
            PaidWith.entries, form.paidWith, { it.label },
            onChoose = { onChange(form.copy(paidWith = it)) },
        )
        Question(
            "Paid every ${ordinal(form.dayOfMonth)}" +
                if (form.dayOfMonth > 28) ", or on the last day of a shorter month" else "",
        )
        DayOfMonth(form.dayOfMonth, onChoose = { onChange(form.copy(dayOfMonth = it)) })
    }
}

@Composable
private fun DayOfMonth(chosen: Int, onChoose: (Int) -> Unit) {
    val colors = LocalTokasColors.current
    LazyRow(
        state = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, chosen - 4)),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items((1..31).toList()) { day ->
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (day == chosen) colors.selected else colors.card)
                    .selectable(day == chosen, role = Role.RadioButton) { onChoose(day) }
                    .semantics { contentDescription = "Day $day" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$day",
                    color = if (day == chosen) colors.background else colors.ink,
                    fontSize = limitedSp(16, largestScale = 1.4f),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
internal fun GoalPage(
    goal: Money?,
    sky: Sky,
    onSave: (Money?) -> Unit,
    onClose: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(goal?.let(::plainText).orEmpty()) }
    val amount = AmountText.read(text).orElse(null)
    FormPage(
        sky = sky,
        amountText = text,
        onKey = { text = it.after(text) },
        saveLabel = "Keep ${amount?.format()} each month",
        missing = if (amount == null) "Enter an amount" else null,
        onSave = { onSave(amount) },
        onClose = onClose,
        onDelete = if (goal != null) ({ onSave(null) }) else null,
    ) {
        Question(
            "How much do you want to keep each month? Money you put into savings counts as kept.",
        )
    }
}

/** @param expected what should be in the wallet; null before the first count */
@Composable
internal fun CountPage(
    expected: Money?,
    sky: Sky,
    onSave: (Money, explain: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var explain by rememberSaveable { mutableStateOf(true) }
    val counted = readCounted(text)
    FormPage(
        sky = sky,
        amountText = text,
        onKey = { text = it.after(text) },
        saveLabel = "Save ${counted?.format()}",
        missing = if (counted == null) "Enter what you counted" else null,
        onSave = { onSave(checkNotNull(counted), explain) },
        onClose = onClose,
    ) {
        Question("How much cash is in your wallet now?")
        val difference = if (expected != null) counted?.minus(expected) else null
        when {
            expected == null -> Unit
            difference == null -> Quiet("ToKas expects ${expected.format()}.")
            difference.cents == 0L -> Quiet("That is exactly what ToKas expects.")
            else -> {
                val missing = difference.isNegative
                Quiet(
                    if (missing) "${Money.ZERO.minus(difference).format()} less than expected."
                    else "${difference.format()} more than expected.",
                )
                Segments(
                    listOf(true, false), explain,
                    {
                        when {
                            !it -> "Leave it"
                            missing -> "Add as spent"
                            else -> "From the ATM"
                        }
                    },
                    onChoose = { explain = it },
                )
            }
        }
    }
}

@Composable
internal fun AtmPage(sky: Sky, onSave: (Money) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val amount = AmountText.read(text).orElse(null)
    FormPage(
        sky = sky,
        amountText = text,
        onKey = { text = it.after(text) },
        saveLabel = "Save ${amount?.format()}",
        missing = if (amount == null) "Enter an amount" else null,
        onSave = { onSave(checkNotNull(amount)) },
        onClose = onClose,
    ) {
        Question("How much did you take from the ATM today?")
        Quiet("It is not counted as spent until you pay something with it.")
    }
}

@Composable
private fun Question(text: String) = CardTitle(text, Modifier.padding(horizontal = 4.dp))

@Composable
private fun Quiet(text: String) = Text(
    text,
    Modifier.padding(horizontal = 4.dp),
    color = LocalTokasColors.current.quietInk,
    fontSize = 15.sp,
)
