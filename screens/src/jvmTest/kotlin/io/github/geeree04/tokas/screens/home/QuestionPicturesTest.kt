package io.github.geeree04.tokas.screens.home

import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.PaidWith
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.App
import io.github.geeree04.tokas.screens.MadeUp
import io.github.geeree04.tokas.screens.add.AddScreen
import io.github.geeree04.tokas.screens.add.EntryForm
import io.github.geeree04.tokas.screens.draw
import io.github.geeree04.tokas.screens.look.TokasTheme
import io.github.geeree04.tokas.screens.openModel
import io.github.geeree04.tokas.screens.save
import io.github.geeree04.tokas.store.InMemoryStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test

/** Draws the two questions of version 0.2, for looking at them. */
class QuestionPicturesTest {

    @Test
    fun theMonthEnd() {
        val store = InMemoryStore().apply { saveAll(MadeUp.december) }
        for (time in listOf("14:00", "21:00")) {
            val clock = Clock.fixed(Instant.parse("2027-01-01T$time:00+04:00"), ZoneOffset.UTC)
            val model = openModel(store, clock)
            save("month-end-${time.replace(':', '-')}", draw(390, 844, sharpness = 2f) {
                App(model, clock)
            })
        }
    }

    @Test
    fun aPaymentThatIsAlreadyThere() {
        val today = MadeUp.day(12, 28)
        val taxi = MadeUp.spent(350, today, Category.TRANSPORT, PaidWith.JUICE, "Corner taxi")
        val form = EntryForm.new(today).write("taxi 350", today)
        for ((name, letters) in listOf("already-there" to 1f, "already-there-large" to 1.6f)) {
            val sky = Sky.at(Instant.parse("${today}T14:00:00+04:00"))
            save(name, draw(390, 844, letters = letters) {
                TokasTheme(sky) {
                    AddScreen(form, today, sky, emptyList(), {}, {}, {}, {}, already = taxi)
                }
            })
        }
    }
}
