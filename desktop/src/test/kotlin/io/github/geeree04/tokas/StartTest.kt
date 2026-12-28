package io.github.geeree04.tokas

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.application
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.store.InMemoryStore
import java.awt.Frame
import java.awt.GraphicsEnvironment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import org.junit.Assume.assumeFalse

/**
 * Opens the real window. The other tests draw the screens without one, so they do not notice when
 * the app stops while it starts.
 */
class StartTest {

    @Test
    fun theWindowOpensWithItsIcon() {
        assumeFalse("Needs a screen", GraphicsEnvironment.isHeadless())
        var seen: Frame? = null
        application(exitProcessOnExit = false) {
            TokasWindow(TokasModel { InMemoryStore() }, onClose = ::exitApplication)
            LaunchedEffect(Unit) {
                for (attempt in 1..100) {
                    seen = Frame.getFrames().find { it.isShowing }
                    if (seen != null) break
                    delay(100)
                }
                exitApplication()
            }
        }
        assertEquals("ToKas", seen?.title)
        assertTrue(seen!!.iconImages.isNotEmpty())
    }
}
