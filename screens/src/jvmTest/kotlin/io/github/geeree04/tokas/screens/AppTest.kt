package io.github.geeree04.tokas.screens

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Money
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class AppTest {

    @Test
    fun theScreenShowsWhatTheJavaEngineFormats() = runComposeUiTest {
        setContent { App(leftToSpend = Money.rupees(9_900)) }

        onNodeWithText("Left to spend").assertIsDisplayed()
        onNodeWithText("Rs 9,900").assertIsDisplayed()
    }
}
