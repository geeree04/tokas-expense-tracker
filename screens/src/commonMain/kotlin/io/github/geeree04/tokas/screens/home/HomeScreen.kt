package io.github.geeree04.tokas.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.GoalCheck
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.MonthEnd
import io.github.geeree04.tokas.engine.MonthSummary
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.backup.SignInLine
import io.github.geeree04.tokas.screens.inbox.InboxLine
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LagoonScene
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.MoneyRing
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.RingPart
import io.github.geeree04.tokas.screens.look.ScenePalette
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.parts.Card
import io.github.geeree04.tokas.screens.parts.CardTitle
import io.github.geeree04.tokas.screens.parts.ColumnGap
import io.github.geeree04.tokas.screens.parts.ContentWidth
import io.github.geeree04.tokas.screens.parts.EntryRow
import io.github.geeree04.tokas.screens.parts.FittingText
import io.github.geeree04.tokas.screens.parts.LocalIsWide
import io.github.geeree04.tokas.screens.parts.Pill
import io.github.geeree04.tokas.screens.parts.RoundButton
import io.github.geeree04.tokas.screens.parts.Totals
import io.github.geeree04.tokas.screens.parts.TwoColumns
import io.github.geeree04.tokas.screens.parts.bare
import io.github.geeree04.tokas.screens.parts.icon
import io.github.geeree04.tokas.screens.parts.label
import io.github.geeree04.tokas.screens.parts.limitedSp
import io.github.geeree04.tokas.screens.parts.monthName
import io.github.geeree04.tokas.screens.parts.screenWidth
import io.github.geeree04.tokas.screens.parts.wordWidth
import io.github.geeree04.tokas.screens.plan.GoalWords
import java.time.LocalDate

/** The scene, down to where the first card begins to cover it. */
internal val SceneHeight = 336.dp
private const val LATEST_SHOWN = 5
private const val LATEST_SHOWN_WIDE = 9

/** Room at the end of a list, so that the last line is not under the bottom bar. */
internal val BarSpace = 116.dp

/** This month at a glance: what is left, where it went and what was added last. */
@Composable
internal fun HomeScreen(
    month: MonthSummary,
    today: LocalDate,
    sky: Sky,
    goal: GoalCheck?,
    onMonths: () -> Unit,
    onPlan: () -> Unit,
    onEntry: (Entry) -> Unit,
    modifier: Modifier = Modifier,
    waiting: Int = 0,
    onInbox: () -> Unit = {},
    signInAgain: Boolean = false,
    monthEnd: MonthEnd? = null,
    onMonthEnd: (MonthEnd, save: Boolean) -> Unit = { _, _ -> },
) {
    val notices = buildList<@Composable (Modifier) -> Unit> {
        if (waiting > 0) add { InboxLine(waiting, Modifier.clickable(onClick = onInbox).then(it)) }
        if (signInAgain) add { SignInLine(Modifier.clickable(onClick = onPlan).then(it)) }
        if (monthEnd != null) add { MonthEndOffer(monthEnd, onMonthEnd, it) }
    }
    if (isNight(sky)) NightHome(month, today, goal, notices, onMonths, onPlan, onEntry, modifier)
    else DayHome(month, today, sky, goal, notices, onMonths, onPlan, onEntry, modifier)
}

/** Asked once, after a month that ended with money left. */
@Composable
private fun MonthEndOffer(
    end: MonthEnd,
    onAnswer: (MonthEnd, save: Boolean) -> Unit,
    modifier: Modifier,
) {
    val colors = LocalTokasColors.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "${end.month.monthName} ended with ${end.left.format()} left.",
            color = colors.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill({ onAnswer(end, true) }, background = colors.selected) {
                Text(
                    "Put it in savings",
                    color = colors.card, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
            Pill({ onAnswer(end, false) }, background = colors.line) {
                Text(
                    "Leave it", color = colors.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DayHome(
    month: MonthSummary,
    today: LocalDate,
    sky: Sky,
    goal: GoalCheck?,
    notices: List<@Composable (Modifier) -> Unit>,
    onMonths: () -> Unit,
    onPlan: () -> Unit,
    onEntry: (Entry) -> Unit,
    modifier: Modifier,
) {
    val headline = headline(month)
    val colors = LocalTokasColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SceneWithCard(
            sky = sky,
            header = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MonthButton(month, onMonths)
                        Spacer(Modifier.weight(1f))
                        PlanButton(onPlan)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        headline.words,
                        color = colors.ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    BigAmount(headline.amount)
                }
            },
            card = {
                Card {
                    Totals(
                        "Money in" to month.moneyIn().format(),
                        "Spent" to month.spent().format(),
                        "Saved" to month.saved().format(),
                    )
                }
            },
        )
        TwoColumns(
            first = {
                for (notice in notices) {
                    Card(padding = PaddingValues(0.dp)) {
                        notice(Modifier.padding(horizontal = 18.dp, vertical = 14.dp))
                    }
                }
                if (goal != null) {
                    Card(Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onPlan)) {
                        GoalWords(goal)
                    }
                }
                if (month.byCategory().isNotEmpty()) {
                    Card {
                        CardTitle("Where it went", Modifier.padding(bottom = 6.dp))
                        CategoryBars(month)
                    }
                }
            },
            second = {
                Card {
                    if (month.entries().isEmpty()) EmptyMonth() else Latest(month, today, onEntry)
                }
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(BarSpace + navigationBarHeight()))
    }
}

/**
 * The scene with words on it, and a card that covers its lower edge. It also fills the space
 * behind the status bar.
 */
@Composable
internal fun SceneWithCard(
    sky: Sky,
    header: @Composable () -> Unit,
    card: @Composable () -> Unit,
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.fillMaxWidth().background(ScenePalette.of(sky).skyTop)) {
            LagoonScene(
                sky,
                Modifier.padding(top = statusBar).fillMaxWidth().height(SceneHeight),
            )
        }
        Column(
            modifier = Modifier.widthIn(max = screenWidth() + 32.dp).fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .padding(start = 20.dp, end = 20.dp, top = statusBar + 22.dp)
                    // Grows with the text, so large letters push the card down instead of
                    // running into it.
                    .heightIn(min = SceneHeight - 70.dp),
            ) { header() }
            // In a wide window it is as wide as the column below it.
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(ColumnGap),
            ) {
                Box(Modifier.weight(1f)) { card() }
                if (LocalIsWide.current) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MonthButton(month: MonthSummary, onMonths: () -> Unit) {
    val colors = LocalTokasColors.current
    Pill(onClick = onMonths) {
        Text(
            month.month().monthName,
            color = colors.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
        Icon(Icons.CaretDown, contentDescription = null, Modifier.size(14.dp), colors.ink)
    }
}

@Composable
private fun PlanButton(onPlan: () -> Unit) {
    val colors = LocalTokasColors.current
    RoundButton(Icons.Target, "Plan", onPlan, background = colors.card, tint = colors.ink)
}

/** "Rs" stays small in front of the number. */
@Composable
internal fun BigAmount(amount: Money, modifier: Modifier = Modifier) {
    val colors = LocalTokasColors.current
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = amount.format() },
    ) {
        Text(
            if (amount.isNegative) "-Rs " else "Rs ",
            Modifier.alignByBaseline(),
            color = colors.ink,
            fontSize = limitedSp(26, largestScale = 1.3f),
            fontWeight = FontWeight.Bold,
        )
        FittingText(
            amount.bare().removePrefix("-"),
            largest = limitedSp(60, largestScale = 1f),
            modifier = Modifier.alignByBaseline().weight(1f, fill = false),
            color = colors.ink,
            weight = FontWeight.ExtraBold,
            letterSpacing = (-0.03).em,
        )
    }
}

@Composable
internal fun CategoryBars(month: MonthSummary) {
    val colors = LocalTokasColors.current
    val largest = month.byCategory().first().total().cents()
    for (each in month.byCategory()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 34.dp)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                each.category().icon,
                contentDescription = null,
                Modifier.size(20.dp),
                colors.of(each.category()),
            )
            Text(
                each.category().label,
                Modifier.width(wordWidth(78)),
                color = colors.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Box(Modifier.weight(1f)) {
                val share = each.total().cents().toFloat() / largest
                Box(
                    Modifier
                        .fillMaxWidth(share.coerceIn(0.02f, 1f))
                        .height(12.dp)
                        .clip(BarShape)
                        .background(colors.of(each.category())),
                )
            }
            FittingText(
                each.total().bare(),
                largest = 15.sp,
                modifier = Modifier.width(66.dp),
                weight = FontWeight.SemiBold,
                align = TextAlign.End,
            )
        }
    }
}

private val BarShape = RoundedCornerShape(2.dp, 6.dp, 6.dp, 2.dp)

@Composable
private fun Latest(month: MonthSummary, today: LocalDate, onEntry: (Entry) -> Unit) {
    CardTitle("Latest", Modifier.padding(bottom = 2.dp))
    val shown = if (LocalIsWide.current) LATEST_SHOWN_WIDE else LATEST_SHOWN
    for (entry in month.entries().take(shown)) {
        EntryRow(entry, today, onClick = { onEntry(entry) })
    }
}

@Composable
private fun EmptyMonth() {
    val colors = LocalTokasColors.current
    CardTitle("Nothing here yet")
    Text(
        "Tap the plus to add your salary or your first expense.",
        Modifier.padding(top = 4.dp),
        color = colors.quietInk,
        fontSize = 15.sp,
    )
}

@Composable
private fun NightHome(
    month: MonthSummary,
    today: LocalDate,
    goal: GoalCheck?,
    notices: List<@Composable (Modifier) -> Unit>,
    onMonths: () -> Unit,
    onPlan: () -> Unit,
    onEntry: (Entry) -> Unit,
    modifier: Modifier,
) {
    val colors = LocalTokasColors.current
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        NightSky(Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(WindowInsets.statusBars.asPaddingValues())
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.widthIn(max = screenWidth()).fillMaxWidth().padding(top = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pill(onMonths, background = Color.Transparent) {
                    Text(
                        month.month().monthName,
                        color = colors.ink,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        Icons.CaretDown, contentDescription = null,
                        Modifier.size(14.dp), colors.quietInk,
                    )
                }
                Spacer(Modifier.weight(1f))
                val days = month.daysToGo(today)
                if (days.isPresent) {
                    Text(
                        if (days.asInt == 1) "Last day" else "${days.asInt} days to go",
                        color = colors.quietInk,
                        fontSize = 15.sp,
                        maxLines = 1,
                    )
                }
                PlanButton(onPlan)
            }
            TwoColumns(
                first = {
                    NightRing(month, today, size = 290.dp, Modifier.padding(top = 12.dp))
                    Row(
                        Modifier
                            .widthIn(max = ContentWidth)
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 18.dp),
                    ) {
                        NightTotal("Money in", month.moneyIn(), Modifier.weight(1f))
                        NightTotal("Spent", month.spent(), Modifier.weight(1f))
                        NightTotal("Saved", month.saved(), Modifier.weight(1f))
                    }
                },
                second = {
                    NightLines(month, today, goal, notices, onPlan, onEntry)
                },
                gap = 12.dp,
            )
            Spacer(Modifier.height(BarSpace + navigationBarHeight()))
        }
    }
}

@Composable
private fun NightLines(
    month: MonthSummary,
    today: LocalDate,
    goal: GoalCheck?,
    notices: List<@Composable (Modifier) -> Unit>,
    onPlan: () -> Unit,
    onEntry: (Entry) -> Unit,
) {
    val colors = LocalTokasColors.current
    Column(Modifier.widthIn(max = ContentWidth)) {
        // Next to the ring there is nothing above it to divide from.
        if (!LocalIsWide.current) HorizontalDivider(color = colors.line)
        for (notice in notices) {
            notice(Modifier.padding(vertical = 12.dp))
            HorizontalDivider(color = colors.line)
        }
        if (goal != null) {
            GoalWords(goal, Modifier.clickable(onClick = onPlan).padding(vertical = 12.dp))
            HorizontalDivider(color = colors.line)
        }
        if (month.entries().isEmpty()) {
            Spacer(Modifier.height(16.dp))
            EmptyMonth()
        } else {
            NightLegend(month)
            HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 12.dp), color = colors.line)
            Latest(month, today, onEntry)
        }
    }
}

@Composable
private fun NightRing(
    month: MonthSummary,
    today: LocalDate,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTokasColors.current
    val headline = headline(month)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        MoneyRing(
            parts = ringParts(month, colors::of, colors.saved),
            left = shareLeft(month),
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            Modifier.width(size * 0.68f).padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                headline.words,
                color = colors.quietInk,
                fontSize = limitedSp(15, largestScale = 1.2f),
            )
            FittingText(
                headline.amount.bare(),
                largest = limitedSp(62, largestScale = 1f),
                weight = FontWeight.Normal,
                align = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                letterSpacing = (-0.03).em,
            )
            if (month.daysToGo(today).isPresent && !month.left().isNegative) {
                Text(
                    "${month.leftPerDay(today).format()} a day",
                    // The water can reach up to here.
                    color = colors.ink,
                    fontSize = limitedSp(15, largestScale = 1.2f),
                )
            }
        }
    }
}

internal class Headline(val words: String, val amount: Money)

/**
 * The bank statement brings the salary at the end of the month. Until any money is written down,
 * nobody can say that too much was spent.
 */
internal fun headline(month: MonthSummary): Headline = when {
    month.moneyIn() == Money.ZERO && month.spent() != Money.ZERO ->
        Headline("Spent so far", month.spent())
    month.left().isNegative -> Headline("Overspent", month.left())
    else -> Headline("Left to spend", month.left())
}

/**
 * Shares of the money that came in. When more went out than came in, the ring is full and shows
 * how the spending was divided.
 */
internal fun ringParts(
    month: MonthSummary,
    colorOf: (Category) -> Color,
    savedColor: Color,
): List<RingPart> {
    val saved = month.saved().cents().coerceAtLeast(0)
    val whole = maxOf(month.moneyIn().cents(), month.spent().cents() + saved).toFloat()
    if (whole == 0f) return emptyList()
    val parts = month.byCategory().map { RingPart(it.total().cents() / whole, colorOf(it.category())) }
    return if (saved == 0L) parts else parts + RingPart(saved / whole, savedColor)
}

internal fun shareLeft(month: MonthSummary): Float {
    val moneyIn = month.moneyIn().cents()
    if (moneyIn == 0L) return 0f
    return (month.left().cents().toFloat() / moneyIn).coerceIn(0f, 1f)
}

@Composable
private fun NightTotal(name: String, amount: Money, modifier: Modifier) {
    val colors = LocalTokasColors.current
    Column(
        modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(name, color = colors.quietInk, fontSize = 14.sp, maxLines = 1)
        FittingText(
            amount.bare(), largest = 23.sp, weight = FontWeight.Medium, align = TextAlign.Center,
        )
    }
}

/** What the colours of the ring mean, two next to each other unless the letters are large. */
@Composable
private fun NightLegend(month: MonthSummary) {
    val colors = LocalTokasColors.current
    val lines = month.byCategory().map { Triple(it.category().label, it.total(), colors.of(it.category())) } +
        listOf(Triple("Saved", month.saved(), colors.saved)).filter { it.second != Money.ZERO }
    Column(Modifier.padding(top = 8.dp)) {
        val inARow = if (LocalDensity.current.fontScale > 1.2f) 1 else 2
        for (pair in lines.chunked(inARow)) {
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                for ((name, amount, color) in pair) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 34.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                        Text(
                            name,
                            Modifier.weight(1f),
                            color = colors.ink,
                            fontSize = 15.sp,
                            maxLines = 1,
                        )
                        FittingText(amount.bare(), largest = 15.sp, weight = FontWeight.SemiBold)
                    }
                }
                if (pair.size < inARow) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun navigationBarHeight(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
