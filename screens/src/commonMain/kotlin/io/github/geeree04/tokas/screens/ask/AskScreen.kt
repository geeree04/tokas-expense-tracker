package io.github.geeree04.tokas.screens.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.ask.Answer
import io.github.geeree04.tokas.engine.ask.AnyQuestions
import io.github.geeree04.tokas.engine.ask.PlainQuestions
import io.github.geeree04.tokas.engine.ask.Rephraser
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.add.TextLine
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.parts.Card
import io.github.geeree04.tokas.screens.parts.ContentWidth
import io.github.geeree04.tokas.screens.parts.EntryRow
import io.github.geeree04.tokas.screens.parts.FittingText
import io.github.geeree04.tokas.screens.parts.Pill
import io.github.geeree04.tokas.screens.parts.RoundButton
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ENTRIES_SHOWN = 5

private val Examples = listOf(
    "How much did I spend on food this month?",
    "What was my biggest expense last month?",
    "How often did I pay by Juice this year?",
    "How much do I spend on average per month?",
)

/** What came out of a question; [answer] is null when it was not understood. */
private class Outcome(val answer: Answer?)

/** Answers a question in words. The amounts are always added up from the entries. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AskScreen(
    entries: List<Entry>,
    today: LocalDate,
    sky: Sky,
    rephraser: Rephraser,
    onEntry: (Entry) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTokasColors.current
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    var text by rememberSaveable { mutableStateOf("") }
    var asked by rememberSaveable { mutableStateOf("") }
    // Null while the question is being read.
    var outcome by remember { mutableStateOf<Outcome?>(null) }
    val ask = { question: String ->
        focus.clearFocus()
        text = question
        asked = question.trim()
    }

    LaunchedEffect(asked, entries, today) {
        outcome = null
        if (asked.isNotEmpty()) {
            // A model on the computer can take some seconds.
            outcome = withContext(Dispatchers.IO) {
                AnyQuestions(PlainQuestions(entries), rephraser).read(asked, today)
                    .map { Outcome(Answer.to(it, entries)) }
                    .orElse(Outcome(null))
            }
        }
    }
    LaunchedEffect(Unit) { if (asked.isEmpty()) field.requestFocus() }

    Box(modifier.fillMaxSize().background(colors.background), Alignment.TopCenter) {
        if (isNight(sky)) NightSky(Modifier.fillMaxSize())
        Column(
            Modifier.widthIn(max = ContentWidth + 32.dp).fillMaxSize()
                .statusBarsPadding().navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(
                    Icons.CaretLeft, "Back", onClose, background = colors.card, tint = colors.ink,
                )
                Text(
                    "Ask about your money",
                    color = colors.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).focusRequester(field)) {
                    TextLine(
                        text = text,
                        onChange = { text = it },
                        name = "Your question",
                        hint = "How much did I spend on ...?",
                        onDone = { ask(text) },
                    )
                }
                Pill({ ask(text) }, background = colors.selected) {
                    Text("Ask", color = colors.card, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
                val shown = outcome
                when {
                    asked.isEmpty() -> Unit
                    shown == null -> Quiet("Thinking")
                    shown.answer == null -> NotUnderstood()
                    else -> AnswerCard(shown.answer, today, onEntry)
                }
            }
            if (outcome?.answer == null && (asked.isEmpty() || outcome != null)) {
                Quiet("For example")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (example in Examples) {
                        Pill({ ask(example) }) {
                            Text(example, color = colors.ink, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotUnderstood() = Card {
    FittingText("I don't know", largest = 32.sp)
    Quiet("ToKas did not fully understand the question. Try it in simpler words, one thing at a time.")
}

@Composable
private fun AnswerCard(answer: Answer, today: LocalDate, onEntry: (Entry) -> Unit) = Card {
    FittingText(headline(answer, today), largest = 32.sp)
    Quiet(understood(answer.question, today))
    if (!answer.isKnown) Quiet(whyUnknown(answer.question))
    for (entry in answer.entries.take(ENTRIES_SHOWN)) {
        EntryRow(entry, today, onClick = { onEntry(entry) })
    }
    val more = answer.entries.size - ENTRIES_SHOWN
    if (more > 0) Quiet("and $more more")
}

@Composable
private fun Quiet(text: String) = Text(
    text,
    Modifier.padding(vertical = 2.dp),
    color = LocalTokasColors.current.quietInk,
    fontSize = 15.sp,
)
