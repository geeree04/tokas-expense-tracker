package io.github.geeree04.tokas.screens.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import java.time.LocalDate

/** Lines longer than this are hard to follow, so cards stop growing in a wide window. */
internal val ContentWidth = 560.dp

/** One line that shrinks instead of being cut off, for amounts of any length. */
@Composable
internal fun FittingText(
    text: String,
    largest: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = LocalTokasColors.current.ink,
    weight: FontWeight = FontWeight.Bold,
    align: TextAlign = TextAlign.Start,
    letterSpacing: TextUnit = 0.sp,
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = largest),
        fontWeight = weight,
        textAlign = align,
        maxLines = 1,
        softWrap = false,
        letterSpacing = letterSpacing,
    )
}

/** A width that grows with the letters, for a column of words. */
@Composable
internal fun wordWidth(atNormalSize: Int): Dp =
    with(LocalDensity.current) { atNormalSize.sp.toDp() }

/** A letter size that follows the phone's setting only so far, for words inside a picture. */
@Composable
internal fun limitedSp(size: Int, largestScale: Float): TextUnit =
    with(LocalDensity.current) { (size * minOf(fontScale, largestScale)).dp.toSp() }

@Composable
internal fun Card(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .widthIn(max = ContentWidth)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(LocalTokasColors.current.card)
            .padding(padding),
        content = content,
    )
}

@Composable
internal fun CardTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = LocalTokasColors.current.ink,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
    )
}

/** Three amounts next to each other, each with its name above it. */
@Composable
internal fun Totals(vararg totals: Pair<String, String>, modifier: Modifier = Modifier) {
    val colors = LocalTokasColors.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((name, amount) in totals) {
            Column(Modifier.weight(1f)) {
                FittingText(
                    name, largest = 14.sp, color = colors.quietInk, weight = FontWeight.Normal,
                )
                FittingText(amount, largest = 19.sp)
            }
        }
    }
}

@Composable
internal fun RoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    background: Color = LocalTokasColors.current.profile,
    tint: Color = Color.White,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, Modifier.size(size * 0.42f), tint)
    }
}

/** A rounded button with words in it. */
@Composable
internal fun Pill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = LocalTokasColors.current.card,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun EntryRow(
    entry: Entry,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTokasColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(colors.chip),
            contentAlignment = Alignment.Center,
        ) {
            Icon(entry.icon, contentDescription = null, Modifier.size(18.dp), colors.onChip)
        }
        Column(Modifier.weight(1f)) {
            Text(
                entry.title,
                color = colors.ink,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(entry.details(today), color = colors.quietInk, fontSize = 13.sp, maxLines = 1)
        }
        Text(
            entry.signedAmount(),
            color = colors.ink,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
        )
    }
}

/** The whole row can be tapped, not only the switch. */
@Composable
internal fun SwitchRow(text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalTokasColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f),
            color = colors.ink,
            fontSize = 15.sp,
        )
        Switch(
            checked = on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.selected,
                checkedThumbColor = colors.card,
                uncheckedTrackColor = colors.line,
                uncheckedThumbColor = colors.quietInk,
                uncheckedBorderColor = colors.quietInk,
            ),
        )
    }
}

@Composable
internal fun Explanation(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(top = 4.dp, bottom = 4.dp),
        color = LocalTokasColors.current.quietInk,
        fontSize = 15.sp,
    )
}

@Composable
internal fun ActionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    val colors = LocalTokasColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), colors.selected)
        Text(text, color = colors.selected, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
