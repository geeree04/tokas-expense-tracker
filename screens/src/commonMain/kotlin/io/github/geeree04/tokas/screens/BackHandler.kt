package io.github.geeree04.tokas.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Listens for "back" while it is on the screen: the back gesture on Android and Escape on
 * Windows. Each app provides its own, because the two systems do this differently.
 */
val LocalBackHandler = staticCompositionLocalOf<@Composable (onBack: () -> Unit) -> Unit> { {} }
