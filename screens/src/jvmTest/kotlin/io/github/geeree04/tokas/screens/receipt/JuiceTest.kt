package io.github.geeree04.tokas.screens.receipt

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.geeree04.tokas.engine.Money
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.receipt.PaymentText
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.screens.look.LocalFrozenMotion
import io.github.geeree04.tokas.screens.openModel
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Payments with Juice in the whole app. The confirmation is made up. */
@OptIn(ExperimentalTestApi::class)
class JuiceTest {

    private val store = InMemoryStore()
    private val today = MadeUp.day(12, 28)
    private val clock = Clock.fixed(Instant.parse("${today}T14:00:00+04:00"), ZoneOffset.UTC)
    private val model: TokasModel = openModel(store, clock)
    private var juiceAsked by mutableStateOf(false)
    private val confirmation = """
        MCB Juice
        Payment successful
        Amount: Rs 350.00
        Merchant: Corner Taxi
        Reference: AB12345678
    """.trimIndent()

    @Test
    fun aSharedConfirmationWaitsAndThenCounts() = runComposeUiTest {
        show()
        share(confirmation)
        waitFor("Juice, today")
        onNodeWithText("Corner Taxi").assertExists()
        assertTrue(store.all().isEmpty())
        onNodeWithText("Add it").performClick()
        waitFor("All done")
        assertEquals(Money.rupees(350), store.all().single().amount)
        assertEquals(PaidWith.JUICE, store.all().single().paidWith)

        share(confirmation)
        waitFor("You have read this one before")
        assertEquals(1, store.all().size)
    }

    @Test
    fun aPaymentThatFailedIsRefusedPolitely() = runComposeUiTest {
        show()
        share(confirmation.replace("successful", "failed"))
        waitFor("ToKas found no payment in this")
        assertTrue(store.drafts().isEmpty())
    }

    @Test
    fun theQuickButtonOpensAPageWithJuiceChosen() = runComposeUiTest {
        show()
        juiceAsked = true
        waitFor("Juice")
        onNodeWithText("Juice").assertIsSelected()
        // The words do not change what the button chose.
        onNodeWithContentDescription("What was it?").performTextInput("taxi 350")
        onNodeWithText("Save Rs 350").performClick()
        waitFor("Home")
        waitUntil { store.all().isNotEmpty() }
        assertEquals(PaidWith.JUICE, store.all().single().paidWith)
        assertTrue(!juiceAsked)
    }

    private fun share(text: String) {
        model.startReading()
        model.readPayment(PaymentText.lines(text))
    }

    private fun ComposeUiTest.waitFor(text: String) =
        waitUntil { onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }

    private fun ComposeUiTest.show() {
        setContent {
            CompositionLocalProvider(LocalFrozenMotion provides 0f) {
                App(model, clock, juiceAsked = juiceAsked, onJuiceOpened = { juiceAsked = false })
            }
        }
        waitFor("Home")
    }
}
