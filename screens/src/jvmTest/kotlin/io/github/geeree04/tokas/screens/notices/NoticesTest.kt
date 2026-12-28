package io.github.geeree04.tokas.screens.notices

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.draw
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.openModel
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Payment notifications in the whole app. The apps and payments are made up. */
@OptIn(ExperimentalTestApi::class)
class NoticesTest {

    private val store = InMemoryStore()
    private val today = MadeUp.day(12, 28)
    private val clock = Clock.fixed(Instant.parse("${today}T14:00:00+04:00"), ZoneOffset.UTC)
    private val model: TokasModel = openModel(store, clock)
    private val phone = StandIn()

    @Test
    fun onlyThePickedAppIsRead() = runComposeUiTest {
        show()
        onNodeWithContentDescription("Plan").performClick()
        waitFor("Pick the apps")
        onNodeWithText("Pick the apps").performScrollTo().performClick()
        waitFor("Open the settings")
        onNodeWithText("Open the settings").performClick()
        waitFor("Made-up Bank")
        onNodeWithText("Made-up Bank").assertIsOff().performClick()
        waitUntil { store.watchedApps().isNotEmpty() }
        onNodeWithText("Made-up Bank").assertIsOn()
        onNodeWithContentDescription("Back").performClick()
        waitFor("ToKas reads them from 1 app.")

        var looked = false
        model.readNotice("made.up.chat") {
            looked = true
            notice("You paid Rs 999 at Corner Shop")
        }
        model.readNotice("made.up.bank") { notice("You paid Rs 350 at Corner Taxi") }
        model.readNotice("made.up.bank") { notice("Your code is 123456") }
        waitUntil { store.drafts().isNotEmpty() }
        assertEquals(Money.rupees(350), store.drafts().single().amount)
        assertTrue(!looked, "The text of another app was looked at")

        onNodeWithContentDescription("Back").performClick()
        waitFor("1 payment to check")
        onNodeWithText("1 payment to check").performClick()
        waitFor("Notification, today")
        onNodeWithText("Add it").performClick()
        waitFor("All done")
        assertEquals(1, store.all().size)
    }

    @Test
    fun anAppCanBeTurnedOffAgain() = runComposeUiTest {
        store.saveWatchedApps(setOf("made.up.bank"), clock.instant())
        phone.allowed = true
        model.watch("made.up.bank", false)
        show()
        waitUntil { store.watchedApps().isEmpty() }
    }

    @Test
    fun picturesForComparing() {
        for ((name, time, letters) in listOf(
            Triple("notices-14-00", "14:00", 1f), Triple("notices-21-00", "21:00", 1f),
            Triple("notices-large-letters", "14:00", 1.6f),
        )) {
            phone.allowed = letters == 1f
            val sky = Sky.at(Instant.parse("${today}T$time:00+04:00"))
            save(name, draw(390, 844, letters = letters, sharpness = 2f) {
                TokasTheme(sky) {
                    NoticesScreen(phone, setOf("made.up.bank"), sky, { _, _ -> }, {})
                }
            })
        }
    }

    private class StandIn : NoticeApps {
        override var allowed by mutableStateOf(false)

        override fun askToAllow() {
            allowed = true
        }

        override suspend fun installed() = listOf(
            InstalledApp("made.up.chat", "Made-up Chat"),
            InstalledApp("made.up.bank", "Made-up Bank"),
            InstalledApp("made.up.music", "Music"),
        )
    }

    private fun notice(text: String) =
        TokasModel.Notice("Made-up Bank", "Card", text, clock.instant())

    private fun ComposeUiTest.waitFor(text: String) =
        waitUntil { onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }

    private fun ComposeUiTest.show() {
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                App(model, clock, noticeApps = phone)
            }
        }
        waitFor("Home")
    }
}
