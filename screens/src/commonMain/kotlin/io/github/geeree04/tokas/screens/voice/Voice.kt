package io.github.geeree04.tokas.screens.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.screens.add.Segments
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.parts.RoundButton

/** Turns speech into text on the phone itself. */
interface Voice {
    /** The screens watch this, so it has to be kept in Compose state. */
    val state: State

    /** The one that was spoken last. */
    val language: SpokenLanguage

    fun listen(language: SpokenLanguage)

    /** Stops listening and forgets what was heard. */
    fun stop()

    sealed interface State {
        data object Quiet : State

        data class Listening(val soFar: String = "") : State

        /** @param guesses the most likely one first */
        data class Heard(val guesses: List<String>) : State

        /** @param reason says what to do, for the person */
        data class Problem(val reason: String) : State
    }
}

/** Creole is not here: the free models get most of its words wrong. It works when typed. */
enum class SpokenLanguage(internal val label: String, internal val example: String) {
    ENGLISH("English", "fifty rupees bus"),
    FRENCH("Français", "cinquante roupies bus"),
}

/** Takes the place of the text line while the phone listens. */
@Composable
internal fun ListeningCard(voice: Voice, listening: Voice.State.Listening) {
    val colors = LocalTokasColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    "Listening",
                    color = colors.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    listening.soFar.ifEmpty { "Say: ${voice.language.example}" },
                    color = colors.quietInk,
                    fontSize = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            RoundButton(
                Icons.Close, "Stop listening", voice::stop,
                background = colors.accent, tint = colors.onAccent,
            )
        }
        Segments(SpokenLanguage.entries, voice.language, { it.label }, voice::listen)
    }
}
