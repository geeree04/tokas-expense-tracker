package io.github.geeree04.tokas.screens.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.EntryKind
import io.github.geeree04.tokas.engine.inbox.Draft
import io.github.geeree04.tokas.engine.inbox.Match
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.parts.Card
import io.github.geeree04.tokas.screens.parts.CardTitle
import io.github.geeree04.tokas.screens.parts.ContentWidth
import io.github.geeree04.tokas.screens.parts.Pill
import io.github.geeree04.tokas.screens.parts.RoundButton
import io.github.geeree04.tokas.screens.parts.dayInSentence
import io.github.geeree04.tokas.screens.parts.icon
import io.github.geeree04.tokas.screens.parts.label
import io.github.geeree04.tokas.screens.parts.title
import java.time.LocalDate

/** What the app read by itself. Each one waits for a tap, and counts nowhere before that. */
@Composable
internal fun InboxScreen(
    waiting: List<TokasModel.Waiting>,
    today: LocalDate,
    sky: Sky,
    onKeep: (Draft) -> Unit,
    onJoin: (Draft, Match) -> Unit,
    onFillIn: (Draft) -> Unit,
    onThrowAway: (Draft) -> Unit,
    onKeepAll: () -> Unit,
    onJoinAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    message: @Composable () -> Unit = {},
) {
    val clear = waiting.count { it.match == null && it.draft.isComplete }
    val same = waiting.count { it.match?.expected == false }
    val colors = LocalTokasColors.current
    Box(modifier.fillMaxSize().background(colors.background), Alignment.TopCenter) {
        if (isNight(sky)) NightSky(Modifier.fillMaxSize())
        // A bank statement brings a long list.
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Row(
                    Modifier.widthIn(max = ContentWidth).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(
                        Icons.CaretLeft, "Back", onClose, background = colors.card, tint = colors.ink,
                    )
                    Text(
                        "To check", color = colors.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (waiting.isEmpty()) {
                item {
                    Card {
                        CardTitle("All done")
                        Quiet("What ToKas reads by itself waits here until you have looked at it.")
                    }
                }
            }
            if (clear > 1 || same > 1) {
                item { Card { AllAtOnce(clear, same, onKeepAll, onJoinAll) } }
            }
            items(waiting, key = { it.draft.id.toString() }) { each ->
                Card {
                    Payment(each.draft, today, onThrowAway)
                    val match = each.match
                    if (match != null) {
                        SamePayment(each.draft, match, today, onKeep, onJoin, onFillIn)
                    } else {
                        Answers {
                            if (each.draft.isComplete) {
                                Answer("Add it", main = true) { onKeep(each.draft) }
                                Answer("Change") { onFillIn(each.draft) }
                            } else {
                                Answer(question(each.draft), main = true) {
                                    onFillIn(each.draft)
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) { message() }
    }
}

/** After a bank statement there can be fifty, and nobody taps fifty times. */
@Composable
private fun AllAtOnce(clear: Int, same: Int, onKeepAll: () -> Unit, onJoinAll: () -> Unit) {
    CardTitle("All at once")
    if (clear > 1) {
        Quiet("$clear are new. Have a look at what they were for.")
        Answers { Answer("Add all $clear", main = true, onClick = onKeepAll) }
    }
    if (same > 1) {
        Quiet("$same look like payments that you already have.")
        Answers { Answer("All $same are the same", main = clear <= 1, onClick = onJoinAll) }
    }
}

@Composable
private fun Payment(draft: Draft, today: LocalDate, onThrowAway: (Draft) -> Unit) {
    val colors = LocalTokasColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(
                draft.amount?.format() ?: "Amount not clear",
                color = colors.ink,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                draft.title,
                color = colors.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Quiet("${draft.source.label}, ${dayInSentence(draft.day, today)}")
            val category = draft.category
            // Often a guess, so it is shown before it is added. Without a note it is the title.
            if (category != null && draft.note.isNotEmpty()) {
                Row(
                    Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(category.icon, null, Modifier.size(16.dp), colors.of(category))
                    Quiet(category.label)
                }
            }
        }
        RoundButton(
            Icons.Trash, "Throw away ${draft.title}", { onThrowAway(draft) },
            background = Color.Transparent, tint = colors.quietInk,
        )
    }
}

/** The app only asks. It never joins two payments by itself. */
@Composable
private fun SamePayment(
    draft: Draft,
    match: Match,
    today: LocalDate,
    onKeep: (Draft) -> Unit,
    onJoin: (Draft, Match) -> Unit,
    onFillIn: (Draft) -> Unit,
) {
    val entry = match.entry
    val day = dayInSentence(entry.day, today)
    Text(
        if (match.expected) "Is this your regular bill ${entry.title}, ${entry.amount.format()}, $day?"
        else "You already have ${entry.title}, ${entry.amount.format()}, $day. Is it the same payment?",
        Modifier.padding(top = 10.dp),
        color = LocalTokasColors.current.ink,
        fontSize = 15.sp,
    )
    Answers {
        Answer("Yes, the same", main = true) { onJoin(draft, match) }
        Answer("No, add it") { if (draft.isComplete) onKeep(draft) else onFillIn(draft) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Answers(answers: @Composable () -> Unit) {
    FlowRow(
        Modifier.padding(top = 10.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { answers() }
}

@Composable
private fun Answer(text: String, main: Boolean = false, onClick: () -> Unit) {
    val colors = LocalTokasColors.current
    Pill(onClick, background = if (main) colors.selected else colors.line) {
        Text(
            text,
            color = if (main) colors.card else colors.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun Quiet(text: String) {
    Text(text, color = LocalTokasColors.current.quietInk, fontSize = 14.sp)
}

/** On the home screen, when something waits. */
@Composable
internal fun InboxLine(waiting: Int, modifier: Modifier = Modifier) {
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
            Text("$waiting", color = colors.onChip, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(
                if (waiting == 1) "1 payment to check" else "$waiting payments to check",
                color = colors.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Quiet("Not counted yet")
        }
        Icon(Icons.CaretRight, contentDescription = null, Modifier.size(16.dp), colors.quietInk)
    }
}

private fun question(draft: Draft): String =
    if (draft.amount == null) "How much was it?"
    else if (draft.kind == EntryKind.EXPENSE) "What was it for?"
    else "Change"
