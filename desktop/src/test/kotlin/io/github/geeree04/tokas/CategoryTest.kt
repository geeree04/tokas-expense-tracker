package io.github.geeree04.tokas

import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.engine.receipt.PaymentText
import io.github.geeree04.tokas.model.TrainedCategoryModel
import io.github.geeree04.tokas.screens.TokasModel
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** The real category model in the app, with made-up receipts. */
class CategoryTest {

    private val model = TokasModel(
        Clock.fixed(Instant.parse("2027-02-10T10:00:00Z"), ZoneOffset.UTC),
        loadCategories = TrainedCategoryModel::load,
    ) { InMemoryStore() }

    @Test
    fun itGuessesAndLearnsFromOneCorrection() {
        val first = read("45.50")
        assertEquals(Category.FOOD, first.category)
        model.keep(first)
        val entry = waitFor { it.entries.size == 1 }.entries.single()

        model.save(
            Entry.expense(
                entry.amount, entry.day, Category.GOING_OUT, entry.paidWith, entry.note,
                entry.changedAt.plusSeconds(1),
            ),
        )
        waitFor { it.entries.size == 2 }
        assertEquals(Category.GOING_OUT, read("60.00").category)
    }

    private fun read(amount: String) = run {
        model.readPayment(PaymentText.lines("Sunrise Bakery\n10/02/2027\nTOTAL Rs $amount"))
        waitFor { it.waiting.isNotEmpty() }.waiting.single().draft
    }

    private fun waitFor(done: (TokasModel.State.Open) -> Boolean) = runBlocking {
        withTimeout(15_000) {
            model.state.first { it is TokasModel.State.Open && done(it) } as TokasModel.State.Open
        }
    }
}
