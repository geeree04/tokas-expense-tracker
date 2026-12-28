package io.github.geeree04.tokas.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.geeree04.tokas.engine.Money

/** The whole app. Android and Windows both open this. */
@Composable
fun App(leftToSpend: Money = Money.ZERO) {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.safeDrawingPadding(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Left to spend", style = MaterialTheme.typography.titleMedium)
                Text(leftToSpend.format(), style = MaterialTheme.typography.displayMedium)
            }
        }
    }
}
