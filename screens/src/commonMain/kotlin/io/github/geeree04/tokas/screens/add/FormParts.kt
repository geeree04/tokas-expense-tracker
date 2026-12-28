package io.github.geeree04.tokas.screens.add

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.parts.FittingText
import io.github.geeree04.tokas.screens.parts.icon
import io.github.geeree04.tokas.screens.parts.label

@Composable
internal fun CategoryChoice(chosen: Category?, onChoose: (Category) -> Unit) {
    val colors = LocalTokasColors.current
    Row(Modifier.fillMaxWidth()) {
        for (category in Category.entries) {
            val isChosen = category == chosen
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .selectable(isChosen, role = Role.RadioButton) { onChoose(category) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val color = colors.of(category)
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isChosen) color else colors.card),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        category.icon,
                        contentDescription = null,
                        Modifier.size(24.dp),
                        if (isChosen) Color.White else color,
                    )
                }
                FittingText(
                    category.label,
                    largest = 12.sp,
                    weight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                    align = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun <T> Segments(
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
internal fun TextLine(
    text: String,
    onChange: (String) -> Unit,
    name: String,
    hint: String,
    onDone: () -> Unit,
) {
    val colors = LocalTokasColors.current
    BasicTextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = name },
        textStyle = LocalTextStyle.current.copy(color = colors.ink, fontSize = 16.sp),
        singleLine = true,
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { field ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.card)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (text.isEmpty()) {
                    Text(
                        hint,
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
