package io.github.geeree04.tokas.screens.notices

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.parts.Card
import io.github.geeree04.tokas.screens.parts.CardTitle
import io.github.geeree04.tokas.screens.parts.ContentWidth
import io.github.geeree04.tokas.screens.parts.Pill
import io.github.geeree04.tokas.screens.parts.RoundButton
import io.github.geeree04.tokas.screens.parts.SwitchRow

/** Picks the apps whose payment notifications are read. */
@Composable
internal fun NoticesScreen(
    apps: NoticeApps,
    watched: Set<String>,
    sky: Sky,
    onWatch: (InstalledApp, Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTokasColors.current
    val installed by produceState(emptyList<InstalledApp>(), apps) { value = apps.installed() }
    // Sorted once, so that a row does not jump away when it is tapped.
    val shown = remember(installed) {
        installed.sortedWith(compareBy({ it.id !in watched }, { it.name.lowercase() }))
    }
    Box(modifier.fillMaxSize().background(colors.background), Alignment.TopCenter) {
        if (isNight(sky)) NightSky(Modifier.fillMaxSize())
        LazyColumn(
            Modifier.widthIn(max = ContentWidth + 32.dp).fillMaxSize()
                .statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(
                        Icons.CaretLeft, "Back", onClose,
                        background = colors.card, tint = colors.ink,
                    )
                    Text(
                        "Payment notifications",
                        color = colors.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            item {
                Card(Modifier.padding(bottom = 8.dp)) {
                    CardTitle(if (apps.allowed) "Pick your payment apps" else "Allow it first")
                    Quiet(
                        if (apps.allowed) {
                            "ToKas reads only the notifications of the apps you turn on here. A " +
                                "payment waits in the inbox until you have looked at it."
                        } else {
                            "Android will warn that ToKas can read all notifications. It looks only " +
                                "at those of the apps you pick. If its switch is grey, open the app " +
                                "info of ToKas, tap the three dots and choose \"Allow restricted " +
                                "settings\"."
                        },
                    )
                    if (!apps.allowed) {
                        Pill(
                            apps::askToAllow, Modifier.padding(top = 10.dp),
                            background = colors.selected,
                        ) {
                            Text(
                                "Open the settings",
                                color = colors.card, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            if (apps.allowed) {
                items(shown, key = { it.id }) { app ->
                    SwitchRow(app.name, app.id in watched, { onWatch(app, it) })
                }
            }
        }
    }
}

@Composable
private fun Quiet(text: String) = Text(
    text,
    Modifier.padding(top = 4.dp),
    color = LocalTokasColors.current.quietInk,
    fontSize = 15.sp,
)
