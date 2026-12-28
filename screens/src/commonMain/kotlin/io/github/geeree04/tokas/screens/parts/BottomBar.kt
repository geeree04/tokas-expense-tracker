package io.github.geeree04.tokas.screens.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors

internal enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.House),
    MONTHS("Months", Icons.Calendar),
}

/** By day a bar with the plus rising out of it, and at night a floating pill beside the plus. */
@Composable
internal fun BottomBar(
    selected: Tab,
    night: Boolean,
    onSelect: (Tab) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (night) NightBar(selected, onSelect, onAdd, modifier)
    else DayBar(selected, onSelect, onAdd, modifier)
}

@Composable
private fun DayBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    val colors = LocalTokasColors.current
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .padding(top = 26.dp)
                .fillMaxWidth()
                .background(colors.card)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.widthIn(max = ContentWidth).fillMaxWidth().height(72.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (tab in Tab.entries) {
                    val color = if (tab == selected) colors.ink else colors.quietInk
                    Column(
                        modifier = Modifier
                            .size(width = 96.dp, height = 60.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .selectable(tab == selected, role = Role.Tab) { onSelect(tab) },
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            Modifier.size(24.dp),
                            if (tab == selected) colors.selected else colors.quietInk,
                        )
                        Text(
                            tab.label,
                            color = color,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Box(
            Modifier.clip(CircleShape).background(colors.card).padding(6.dp),
        ) {
            RoundButton(
                Icons.Plus, "Add", onAdd,
                size = 64.dp, background = colors.accent, tint = colors.onAccent,
            )
        }
    }
}

@Composable
private fun NightBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    val colors = LocalTokasColors.current
    Row(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .widthIn(max = ContentWidth)
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(60.dp)
                .clip(CircleShape)
                .background(colors.card)
                .padding(6.dp),
        ) {
            for (tab in Tab.entries) {
                val chosen = tab == selected
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(CircleShape)
                        .then(if (chosen) Modifier.background(colors.chip) else Modifier)
                        .selectable(chosen, role = Role.Tab) { onSelect(tab) },
                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = null,
                        Modifier.size(20.dp),
                        if (chosen) colors.selected else colors.quietInk,
                    )
                    Text(
                        tab.label,
                        color = if (chosen) colors.ink else colors.quietInk,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
        RoundButton(
            Icons.Plus, "Add", onAdd,
            size = 60.dp, background = colors.accent, tint = colors.onAccent,
        )
    }
}
