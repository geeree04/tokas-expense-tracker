package io.github.geeree04.tokas.screens.parts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** From here on two columns fit next to each other. */
private val WideFrom = 840.dp

/** Both columns together. In a wider window the sides stay free. */
private val WideWidth = 1040.dp

internal val ColumnGap = 16.dp

/** Whether the screens show two columns, as in the window of a computer. */
internal val LocalIsWide = compositionLocalOf { false }

/** The widest that a screen gets, without its sides. */
@Composable
internal fun screenWidth(): Dp = if (LocalIsWide.current) WideWidth else ContentWidth

/** Tells everything inside whether it has room for two columns. Large letters need more of it. */
@Composable
internal fun WithRoom(content: @Composable () -> Unit) {
    BoxWithConstraints {
        val isWide = maxWidth / LocalDensity.current.fontScale >= WideFrom
        CompositionLocalProvider(LocalIsWide provides isWide, content = content)
    }
}

/** Next to each other when there is room, and otherwise the second below the first. */
@Composable
internal fun TwoColumns(
    first: @Composable ColumnScope.() -> Unit,
    second: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    gap: Dp = 12.dp,
) {
    if (LocalIsWide.current) {
        Row(
            modifier.widthIn(max = WideWidth).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ColumnGap),
        ) {
            for (column in listOf(first, second)) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = column,
                )
            }
        }
    } else {
        Column(
            modifier,
            verticalArrangement = Arrangement.spacedBy(gap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            first()
            second()
        }
    }
}
