package io.github.geeree04.tokas.screens

import io.github.geeree04.tokas.engine.Entry
import io.github.geeree04.tokas.store.InMemoryStore
import io.github.geeree04.tokas.store.StoreException
import io.github.geeree04.tokas.store.TokasStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class TokasModelTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), ZoneOffset.UTC)
    private val entry = MadeUp.december.last()

    @Test
    fun whatIsShownIsAlsoSaved() {
        val store = InMemoryStore()
        val model = openModel(store, clock)
        model.save(entry)
        assertEquals(listOf(entry), model.waitFor { it.entries.isNotEmpty() }.entries)
        assertEquals(listOf(entry), store.all())
    }

    @Test
    fun aDeletedEntryCanBeBroughtBack() {
        val store = InMemoryStore().apply { save(entry) }
        val model = openModel(store, clock)

        model.delete(entry)
        assertEquals("Dholl puri", model.waitFor { it.entries.isEmpty() }.removed?.title)

        model.undoDelete()
        val back = model.waitFor { it.entries.isNotEmpty() }
        assertEquals(entry.id, back.entries.single().id)
        assertEquals(null, back.removed)
        assertTrue(store.deleted().isEmpty())
        // Later than the deletion, so that it also wins on another device.
        assertTrue(store.all().single().changedAt > clock.instant())
    }

    @Test
    fun aFailedSaveIsSaidAndNotShownAsSaved() {
        val broken = object : TokasStore by InMemoryStore() {
            override fun save(entry: Entry): Unit = throw failure(StoreException.Reason.FAILED)
        }
        val model = openModel(broken, clock)
        model.save(entry)
        assertTrue(model.waitFor { it.saveFailed }.entries.isEmpty())

        model.dismissMessage()
        model.waitFor { !it.saveFailed }
    }

    @Test
    fun openingCanBeTriedAgain() {
        var working = false
        val model = TokasModel(clock) {
            if (working) InMemoryStore() else throw failure(StoreException.Reason.CANNOT_UNLOCK)
        }
        val closed = TokasModel.State.Closed(StoreException.Reason.CANNOT_UNLOCK)
        runBlocking { withTimeout(5_000) { model.state.first { it == closed } } }

        working = true
        model.open()
        model.waitFor { true }
    }

    private fun failure(reason: StoreException.Reason) = StoreException(reason, "made up", null)

    private fun TokasModel.waitFor(check: (TokasModel.State.Open) -> Boolean) = runBlocking {
        withTimeout(5_000) {
            state.first { it is TokasModel.State.Open && check(it) } as TokasModel.State.Open
        }
    }
}
