package io.github.geeree04.tokas.screens.receipt

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.receipt.TextLine
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.add.AddScreen
import io.github.geeree04.tokas.screens.add.EntryForm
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

/** Receipts in the whole app, with a stand-in for the camera. */
@OptIn(ExperimentalTestApi::class)
class ReceiptPhotosTest {

    private val store = InMemoryStore()
    private val today = MadeUp.day(12, 28)
    private val now = Instant.parse("${today}T14:00:00+04:00")
    private val receipt = lines("Corner supermarket", "27/12/2026 09:30", "Rice 310.00", "TOTAL 310.00")

    @Test
    fun aPhotoGoesToTheInboxAndThenCounts() = runComposeUiTest {
        show { receipt }
        photograph()
        waitFor("To check")
        assertTrue(store.all().isEmpty())
        onNodeWithText("Rs 310").assertExists()
        onNodeWithText("Receipt, yesterday").assertExists()
        onNodeWithText("Add it").performClick()
        waitFor("All done")
        assertEquals(Money.rupees(310), store.all().single().amount)
        assertEquals(today.minusDays(1), store.all().single().day)
    }

    @Test
    fun theSameReceiptIsNotAddedTwice() = runComposeUiTest {
        show { receipt }
        photograph()
        waitFor("Add it")
        onNodeWithText("Add it").performClick()
        waitFor("All done")
        onNodeWithContentDescription("Back").performClick()
        photograph()
        waitFor("You have read this one before")
        assertEquals(1, store.all().size)
    }

    @Test
    fun aFadedTotalIsAsked() = runComposeUiTest {
        show { lines("Corner shop", "Rice 310.00", "TOTAL 3?0.00") }
        photograph()
        waitFor("How much was it?")
    }

    @Test
    fun anotherPhotoIsRefusedPolitely() = runComposeUiTest {
        show { null }
        photograph()
        waitFor("ToKas found no receipt on this photo")
        onNodeWithText("OK").performClick()
        waitUntil {
            onAllNodesWithText("ToKas found no receipt on this photo")
                .fetchSemanticsNodes().isEmpty()
        }
        assertTrue(store.drafts().isEmpty())
    }

    @Test
    fun picturesForComparing() {
        for ((name, time, letters) in listOf(
            Triple("add-photo-14-00", "14:00", 1f), Triple("add-photo-21-00", "21:00", 1f),
            Triple("add-photo-large-letters", "14:00", 1.6f),
        )) {
            val sky = Sky.at(Instant.parse("${today}T$time:00+04:00"))
            save(name, draw(390, 844, letters = letters, sharpness = 2f) {
                TokasTheme(sky) {
                    AddScreen(
                        EntryForm.new(today), today, sky, emptyList(), {}, {}, {}, {},
                        photos = photos { },
                    )
                }
            })
        }
    }

    private fun photos(onPhoto: () -> Unit) = object : ReceiptPhotos {
        override fun take() = onPhoto()
        override fun choose() = onPhoto()
    }

    private fun lines(vararg rows: String) =
        rows.mapIndexed { i, row -> TextLine(row, 100.0, 50.0 + 40 * i, 24.0, 0.0) }

    private fun ComposeUiTest.photograph() {
        waitFor("Home")
        onNodeWithContentDescription("Add").performClick()
        onNodeWithText("Receipt").performClick()
    }

    private fun ComposeUiTest.waitFor(text: String) =
        waitUntil { onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }

    private fun ComposeUiTest.show(camera: () -> List<TextLine>?) {
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        val model: TokasModel = openModel(store, clock)
        val photos = photos {
            model.startReading()
            model.readReceipt(camera())
        }
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                App(model, clock, photos = photos)
            }
        }
    }
}
