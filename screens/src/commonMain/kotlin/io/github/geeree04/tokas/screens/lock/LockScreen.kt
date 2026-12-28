package io.github.geeree04.tokas.screens.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LagoonScene
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.ScenePalette
import io.github.geeree04.tokas.screens.look.isNight

/** All that can be seen before unlocking: the sky, the name and a button. No amounts. */
@Composable
internal fun LockScreen(sky: Sky, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalTokasColors.current
    // Asks at once, so that usually one touch of the finger is enough.
    LaunchedEffect(Unit) { onUnlock() }

    Box(modifier.fillMaxSize().background(ScenePalette.of(sky).skyTop)) {
        if (isNight(sky)) NightSky(Modifier.fillMaxSize()) else LagoonScene(sky, Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(colors.card),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Lock, contentDescription = null, Modifier.size(32.dp), colors.ink)
            }
            Text("ToKas", color = colors.ink, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.accent)
                .clickable(role = Role.Button, onClick = onUnlock)
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Unlock", color = colors.onAccent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
