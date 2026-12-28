package io.github.geeree04.tokas.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.Months
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.engine.sky.SunTimes
import io.github.geeree04.tokas.screens.home.HomeScreen
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.look.isNight
import io.github.geeree04.tokas.screens.months.MonthsScreen
import io.github.geeree04.tokas.screens.parts.BottomBar
import io.github.geeree04.tokas.screens.parts.Tab
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay

/** The whole app. Android and Windows both open this. */
@Composable
fun App(entries: List<Entry> = emptyList(), clock: Clock = Clock.systemUTC()) {
    val now by currentTime(clock)
    val sky = remember(now) { Sky.at(now) }
    val today = now.atZone(SunTimes.MAURITIUS).toLocalDate()
    val thisMonth = YearMonth.from(today)
    val months = remember(entries, thisMonth) { Months.all(entries, thisMonth) }

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    // Goes to the new month when one begins while the app is open.
    var chosenMonth by rememberSaveable(thisMonth) { mutableStateOf(thisMonth) }

    TokasTheme(sky) {
        Box(Modifier.fillMaxSize()) {
            Crossfade(tab) { shown ->
                when (shown) {
                    Tab.HOME -> HomeScreen(
                        month = months.first { it.month() == thisMonth },
                        today = today,
                        sky = sky,
                        onMonths = { tab = Tab.MONTHS },
                        onEntry = {},
                    )
                    Tab.MONTHS -> MonthsScreen(
                        months = months,
                        chosen = chosenMonth,
                        today = today,
                        sky = sky,
                        onChoose = { chosenMonth = it },
                        onEntry = {},
                    )
                }
            }
            BottomBar(
                selected = tab,
                night = isNight(sky),
                onSelect = { tab = it },
                onAdd = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Looks at the clock again every ten seconds, which is often enough for a smooth sunset. */
@Composable
private fun currentTime(clock: Clock) = produceState(clock.instant(), clock) {
    while (true) {
        delay(10_000)
        value = clock.instant()
    }
}
