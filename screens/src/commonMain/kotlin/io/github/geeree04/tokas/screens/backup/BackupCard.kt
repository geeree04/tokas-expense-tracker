package io.github.geeree04.tokas.screens.backup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.sky.SunTimes
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.parts.ActionRow
import io.github.geeree04.tokas.screens.parts.CardTitle
import io.github.geeree04.tokas.screens.parts.Explanation
import io.github.geeree04.tokas.screens.parts.dayInSentence
import io.github.geeree04.tokas.sync.SyncException.Reason
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The part of the plan page about the copy in Google Drive. */
@Composable
internal fun BackupCard(backup: Backup, state: Backup.State, today: LocalDate) {
    CardTitle("Backup, and a second device")
    Explanation(
        backupWords(state, today),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    when {
        state.signingIn -> ActionRow(Icons.Close, "Stop waiting", backup::stopWaiting)
        !state.on || state.problem == Reason.SIGN_IN ->
            ActionRow(Icons.Cloud, "Sign in with Google", backup::signIn)
        !state.working -> ActionRow(Icons.Cloud, "Copy now", backup::soon)
    }
    if (state.on && !state.signingIn) {
        ActionRow(Icons.Close, "Sign out on this device", backup::signOut)
    }
}

/** On the home screen: without it, nobody would notice that the copies have stopped. */
@Composable
internal fun SignInLine(modifier: Modifier = Modifier) {
    val colors = LocalTokasColors.current
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(colors.chip),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.CloudWarning, contentDescription = null, Modifier.size(20.dp), colors.onChip)
        }
        Column(Modifier.weight(1f)) {
            Text(
                "The backup has stopped",
                color = colors.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
            Text("Sign in to Google again", color = colors.quietInk, fontSize = 14.sp)
        }
        Icon(Icons.CaretRight, contentDescription = null, Modifier.size(16.dp), colors.quietInk)
    }
}

internal fun backupWords(state: Backup.State, today: LocalDate): String {
    val last = state.finished?.let { "The last copy is from ${moment(it, today)}." }
        ?: "There is no copy yet."
    return when {
        state.signingIn -> "Google asks you to sign in and to allow the folder of ToKas."
        !state.on && state.problem != null -> when (state.problem) {
            Reason.OFFLINE -> "Google was not reached. Is the internet on?"
            Reason.SIGN_IN -> "You are not signed in. ToKas needs the permission for its folder."
            else -> "Signing in did not work on this device."
        }
        !state.on -> "Sign in on your phone and your laptop, and both show the same. ToKas keeps " +
            "the copy in a hidden folder of your own Google Drive and sees nothing else there."
        state.problem != null -> when (state.problem) {
            Reason.OFFLINE -> "No internet. ToKas tries again by itself. $last"
            Reason.SIGN_IN -> "Google wants you to sign in again. $last"
            Reason.FULL -> "Your Google storage is full. $last"
            Reason.UPDATE_NEEDED ->
                "Your other device has a newer ToKas. Install the newest version here too. $last"
            Reason.FAILED -> "The copy did not work. ToKas tries again by itself. $last"
        }
        state.working -> "Copying to your Google Drive"
        else -> last
    }
}

private fun moment(at: Instant, today: LocalDate): String {
    val there = at.atZone(SunTimes.MAURITIUS)
    return "${dayInSentence(there.toLocalDate(), today)}, ${TIME.format(there)}"
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
