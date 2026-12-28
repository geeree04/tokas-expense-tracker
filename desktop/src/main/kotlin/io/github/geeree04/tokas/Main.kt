package io.github.geeree04.tokas

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.singleWindowApplication
import io.github.geeree04.tokas.screens.App

fun main() = singleWindowApplication(
    title = "ToKas",
    state = WindowState(size = DpSize(1100.dp, 720.dp)),
) {
    App()
}
