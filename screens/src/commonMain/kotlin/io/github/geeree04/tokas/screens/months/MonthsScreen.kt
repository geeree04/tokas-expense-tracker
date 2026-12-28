package io.github.geeree04.tokas.screens.months

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.MonthSummary
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.home.BarSpace
import io.github.geeree04.tokas.screens.home.BigAmount
import io.github.geeree04.tokas.screens.home.SceneWithCard
import io.github.geeree04.tokas.screens.home.navigationBarHeight
import io.github.geeree04.tokas.screens.look.Icons
import io.github.geeree04.tokas.screens.look.LocalTokasColors
import io.github.geeree04.tokas.screens.look.NightSky
import io.github.geeree04.tokas.screens.look.TokasColors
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
import io.github.geeree04.tokas.screens.parts.fullName
import io.github.geeree04.tokas.screens.parts.label
import io.github.geeree04.tokas.screens.parts.monthName
import io.github.geeree04.tokas.screens.parts.screenWidth
import io.github.geeree04.tokas.screens.parts.shortName
import io.github.geeree04.tokas.screens.parts.wordWidth
import java.time.LocalDate
import java.time.YearMonth

private const val MONTHS_IN_CHART = 5

/** One month to look back at, compared with the month before it. */
@Composable
internal fun MonthsScreen(
    months: List<MonthSummary>,
    chosen: YearMonth,
    today: LocalDate,
    sky: Sky,
    onChoose: (YearMonth) -> Unit,
    onAsk: () -> Unit,
    onEntry: (Entry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTokasColors.current
    val isWide = LocalIsWide.current
    // Newest first. The chosen month can disappear when its last entry is deleted.
    val index = months.indexOfFirst { it.month() == chosen }
        .takeIf { it >= 0 } ?: months.indexOfFirst { it.month() == YearMonth.from(today) }
    val month = months[index]
    val before = months.getOrNull(index + 1)
    val header: @Composable () -> Unit = {
        MonthHeader(
            month = month,
            onOlder = before?.let { { onChoose(it.month()) } },
            onNewer = months.getOrNull(index - 1)?.let { { onChoose(it.month()) } },
        )
    }
    val totals: @Composable () -> Unit = {
        Card {
            val difference = before?.takeIf { it.entries().isNotEmpty() }?.let { compare(month, it) }
            if (difference == null) {
                Totals(
                    "Money in" to month.moneyIn().format(),
                    "Spent" to month.spent().format(),
                    "Saved" to month.saved().format(),
                )
            } else {
                Totals(
                    "Money in" to month.moneyIn().format(),
                    "Spent" to month.spent().format(),
                    "Vs ${before.month().monthName}" to difference,
                )
            }
        }
    }

    Box(modifier.fillMaxSize().background(colors.background)) {
        if (isNight(sky)) NightSky(Modifier.fillMaxSize())
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = BarSpace + navigationBarHeight()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                if (isNight(sky)) {
                    Column(
                        Modifier
                            .widthIn(max = screenWidth() + 32.dp)
                            .padding(WindowInsets.statusBars.asPaddingValues())
                            .padding(start = 16.dp, end = 16.dp, top = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        header()
                        // In a wide window it is as wide as the column below it.
                        Row(horizontalArrangement = Arrangement.spacedBy(ColumnGap)) {
                            Box(Modifier.weight(1f)) { totals() }
                            if (isWide) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    SceneWithCard(sky, header, totals)
                }
            }
            item {
                Pill(onAsk, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                    Text(
                        "Ask about your money",
                        color = colors.selected, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            val hasComparison =
                month.byCategory().isNotEmpty() || before?.byCategory()?.isNotEmpty() == true
            if (isWide) {
                item {
                    TwoColumns(
                        first = {
                            if (hasComparison) Card { Comparison(month, before) }
                            if (months.size > 1) Card { KeptEachMonth(months, index, onChoose) }
                        },
                        second = {
                            Card {
                                Everything(month)
                                for (entry in month.entries()) {
                                    EntryRow(entry, today, onClick = { onEntry(entry) })
                                }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                return@LazyColumn
            }
            if (hasComparison) item { Section { Comparison(month, before) } }
            if (months.size > 1) item { Section { KeptEachMonth(months, index, onChoose) } }
            item {
                Column(Modifier.widthIn(max = ContentWidth).fillMaxWidth().padding(top = 18.dp)) {
                    Everything(month, Modifier.padding(horizontal = 20.dp))
                }
            }
            items(month.entries(), key = { it.id().toString() }) { entry ->
                EntryRow(
                    entry,
                    today,
                    onClick = { onEntry(entry) },
                    Modifier.widthIn(max = ContentWidth).padding(horizontal = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun Everything(month: MonthSummary, modifier: Modifier = Modifier) = CardTitle(
    if (month.entries().isEmpty()) "Nothing in this month" else "Everything",
    modifier.padding(vertical = 4.dp),
)

@Composable
private fun Section(content: @Composable () -> Unit) {
    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Card { content() }
    }
}

@Composable
private fun MonthHeader(
    month: MonthSummary,
    onOlder: (() -> Unit)?,
    onNewer: (() -> Unit)?,
) {
    val colors = LocalTokasColors.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onOlder != null) RoundButton(Icons.CaretLeft, "Month before", onOlder)
            else Spacer(Modifier.size(48.dp))
            Text(
                month.month().fullName,
                Modifier.weight(1f),
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            if (onNewer != null) RoundButton(Icons.CaretRight, "Month after", onNewer)
            else Spacer(Modifier.size(48.dp))
        }
        Spacer(Modifier.height(8.dp))
        // Without a salary yet, nobody has spent too much. The home screen says the same.
        val onlySpent = month.moneyIn() == Money.ZERO && month.spent() != Money.ZERO
        Text(
            when {
                onlySpent -> "Spent"
                month.kept().isNegative -> "Overspent"
                else -> "You kept"
            },
            color = colors.ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        BigAmount(if (onlySpent) month.spent() else month.kept())
    }
}

/** "3,700 less" or "250 more". */
internal fun compare(month: MonthSummary, before: MonthSummary): String {
    val difference = month.spent().minus(before.spent())
    return when {
        difference == Money.ZERO -> "The same"
        difference.isNegative -> "${difference.bare().removePrefix("-")} less"
        else -> "${difference.bare()} more"
    }
}

@Composable
private fun Comparison(month: MonthSummary, before: MonthSummary?) {
    val colors = LocalTokasColors.current
    val categories = Category.entries.filter {
        month.spentOn(it) != Money.ZERO || (before != null && before.spentOn(it) != Money.ZERO)
    }
    val largest = categories.maxOf {
        maxOf(month.spentOn(it).cents(), before?.spentOn(it)?.cents() ?: 0)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CardTitle(if (before == null) "Where it went" else "Compared", Modifier.weight(1f))
        if (before != null) {
            Key(month.month().shortName, colors.selected)
            Spacer(Modifier.width(12.dp))
            Key(before.month().shortName, colors.quietBar())
        }
    }
    Spacer(Modifier.height(6.dp))
    for (category in categories) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                category.label,
                Modifier.width(wordWidth(78)),
                color = colors.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Bar(month.spentOn(category), largest, colors.selected)
                if (before != null) Bar(before.spentOn(category), largest, colors.quietBar())
            }
            FittingText(
                month.spentOn(category).bare(),
                largest = 15.sp,
                modifier = Modifier.width(66.dp),
                weight = FontWeight.SemiBold,
                align = TextAlign.End,
            )
        }
    }
}

@Composable
private fun Key(name: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(name, color = LocalTokasColors.current.quietInk, fontSize = 13.sp)
    }
}

@Composable
private fun Bar(amount: Money, largest: Long, color: Color) {
    if (amount == Money.ZERO) {
        Spacer(Modifier.height(9.dp))
        return
    }
    Box(
        Modifier
            .fillMaxWidth((amount.cents().toFloat() / largest).coerceIn(0.02f, 1f))
            .height(9.dp)
            .clip(RoundedCornerShape(2.dp, 5.dp, 5.dp, 2.dp))
            .background(color),
    )
}

/** Up to five months that end with the chosen one, or later when there are fewer before it. */
internal fun monthsInChart(count: Int, chosen: Int): IntRange {
    val newest = minOf(chosen, count - MONTHS_IN_CHART).coerceAtLeast(0)
    return newest..minOf(newest + MONTHS_IN_CHART - 1, count - 1)
}

@Composable
private fun KeptEachMonth(
    months: List<MonthSummary>,
    chosen: Int,
    onChoose: (YearMonth) -> Unit,
) {
    val colors = LocalTokasColors.current
    val shown = monthsInChart(months.size, chosen).map { months[it] }.reversed()
    val largest = shown.maxOf { it.kept().cents() }.coerceAtLeast(1)
    CardTitle("Kept each month", Modifier.padding(bottom = 8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        for (month in shown) {
            val isChosen = month == months[chosen]
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .selectable(isChosen, role = Role.Tab) { onChoose(month.month()) }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val ink = if (isChosen) colors.ink else colors.quietInk
                val weight = if (isChosen) FontWeight.Bold else FontWeight.Medium
                FittingText(month.kept().bare(), largest = 13.sp, color = ink, weight = weight)
                val share = month.kept().cents().coerceAtLeast(0).toFloat() / largest
                Box(
                    Modifier
                        .size(width = 24.dp, height = 2.dp + 46.dp * share)
                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                        .background(if (isChosen) colors.accent else colors.accent.copy(alpha = 0.4f)),
                )
                Text(month.month().shortName, color = ink, fontSize = 13.sp, fontWeight = weight)
            }
        }
    }
}

private fun TokasColors.quietBar(): Color =
    quietInk.copy(alpha = 0.4f)
