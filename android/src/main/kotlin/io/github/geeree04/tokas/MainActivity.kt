package io.github.geeree04.tokas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.LocalBackHandler

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = (application as TokasApplication).model
        setContent {
            CompositionLocalProvider(LocalBackHandler provides { onBack -> BackHandler { onBack() } }) {
                App(model)
            }
        }
    }
}
