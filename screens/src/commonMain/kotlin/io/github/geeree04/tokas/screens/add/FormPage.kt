package io.github.geeree04.tokas.screens.add

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key as ComputerKey
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LagoonScene
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.ScenePalette
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.parts.ContentWidth
import io.github.geeree04.tokas.screens.parts.FittingText
import io.github.geeree04.tokas.screens.parts.LocalIsWide
import io.github.geeree04.tokas.screens.parts.RoundButton
import io.github.geeree04.tokas.screens.parts.TwoColumns
import io.github.geeree04.tokas.screens.parts.label
import io.github.geeree04.tokas.screens.parts.limitedSp
import io.github.geeree04.tokas.screens.parts.screenWidth

/**
 * A page with an amount, number keys and one button to save. The entries, the bills, the goal and
 * the cash count all use it, so they look and work the same.
 *
 * @param missing what still has to be filled in; the save button then says this instead
 */
@Composable
internal fun FormPage(
    sky: Sky,
    amountText: String,
    onKey: (Key) -> Unit,
    saveLabel: String,
    missing: String?,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
    corner: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalTokasColors.current
    val isWide = LocalIsWide.current
    val keyboard = remember { FocusRequester() }
    var hasKeyboard by remember { mutableStateOf(false) }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(colors.background)
            // On a computer the amount can be typed at once. While something else is chosen, such
            // as the line of words, the keys belong to that.
            .onFocusChanged { hasKeyboard = it.isFocused }
            .onKeyEvent { event ->
                hasKeyboard && event.type == KeyEventType.KeyDown &&
                    typed(event, onKey, onSave.takeIf { missing == null })
            }
            .focusRequester(keyboard)
            .focusable(enabled = isWide),
        contentAlignment = Alignment.TopCenter,
    ) {
        // The number keys stay in place while the choices scroll, so that no digit is ever hidden.
        // While words are typed, the phone's own keyboard needs that room.
        val isTyping = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val keysStay = !isWide && !isTyping && maxHeight >= FewestForKeys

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
                        .widthIn(max = screenWidth() + 32.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .heightIn(min = if (keysStay) 150.dp else 172.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TopRow(onClose, corner)
                    Amount(amountText)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(if (isNight(sky)) Color.Transparent else colors.background)
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TwoColumns(
                        first = content,
                        second = {
                            if (!keysStay) Keys(onKey)
                            // Next to the choices there is room for it, so nothing has to scroll.
                            if (isWide) SaveRow(saveLabel, missing, onSave, onDelete, sides = 0.dp)
                            else Spacer(Modifier.height(2.dp))
                        },
                        modifier = Modifier.widthIn(max = screenWidth()),
                    )
                }
            }
            if (keysStay) {
                Keys(
                    onKey,
                    Modifier
                        .widthIn(max = ContentWidth + 32.dp)
                        .padding(start = 16.dp, end = 16.dp, top = 6.dp),
                )
            }
            if (!isWide) SaveRow(saveLabel, missing, onSave, onDelete, sides = 16.dp)
        }
    }

    LaunchedEffect(isWide) { if (isWide) keyboard.requestFocus() }
}

/** On a lower screen, the keys would leave no room for the choices. */
private val FewestForKeys = 600.dp

/** @return whether the page did something with it */
private fun typed(event: KeyEvent, onKey: (Key) -> Unit, onSave: (() -> Unit)?): Boolean {
    val letter = event.utf16CodePoint.toChar().toString().replace(',', '.')
    val key = when (event.key) {
        ComputerKey.Backspace -> Key.DELETE
        ComputerKey.Enter, ComputerKey.NumPadEnter -> {
            onSave?.invoke()
            return onSave != null
        }
        else -> Key.entries.find { it.label == letter } ?: return false
    }
    onKey(key)
    return true
}

@Composable
private fun TopRow(onClose: () -> Unit, corner: @Composable () -> Unit) {
    val colors = LocalTokasColors.current
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(
            Icons.Close, "Close", onClose, background = colors.card, tint = colors.ink,
        )
        Spacer(Modifier.weight(1f))
        corner()
    }
}

@Composable
private fun Amount(text: String) {
    val colors = LocalTokasColors.current
    Row(
        Modifier.padding(top = 2.dp).semantics(mergeDescendants = true) {
            contentDescription = "Amount: Rs ${withCommas(text)}"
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
            withCommas(text),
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

@Composable
private fun Keys(onPress: (Key) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalTokasColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
private fun SaveRow(
    label: String,
    missing: String?,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    sides: Dp,
) {
    val colors = LocalTokasColors.current
    Row(
        Modifier
            .navigationBarsPadding()
            .widthIn(max = ContentWidth + 32.dp)
            .fillMaxWidth()
            .padding(start = sides, end = sides, top = 8.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onDelete != null) {
            RoundButton(
                Icons.Trash, "Delete", onDelete,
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
                missing ?: label,
                largest = 18.sp,
                color = if (missing == null) colors.onAccent else colors.quietInk,
                weight = FontWeight.ExtraBold,
            )
        }
    }
}
