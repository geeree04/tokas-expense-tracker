package io.github.geeree04.tokas.screens

import androidx.compose.runtime.saveable.Saver
import io.github.geeree04.tokas.screens.add.EntryForm
import io.github.geeree04.tokas.screens.plan.BillForm

/** What fills the screen. Pages that are filled in carry their form. */
internal sealed interface Page {
    /** Where "back" goes; null when it leaves the app. */
    val back: Page?

    data object Tabs : Page {
        override val back = null
    }

    data class OfEntry(val form: EntryForm) : Page {
        override val back = Tabs
    }

    data object Plan : Page {
        override val back = Tabs
    }

    data class OfBill(val form: BillForm) : Page {
        override val back = Plan
    }

    data object Goal : Page {
        override val back = Plan
    }

    data object Count : Page {
        override val back = Plan
    }

    data object Atm : Page {
        override val back = Plan
    }

    companion object {
        /** Lets Android close the app for a while without losing what was being filled in. */
        fun saver(state: TokasModel.State.Open) = Saver<Page, ArrayList<String>>(
            save = { page ->
                val form = when (page) {
                    is OfEntry -> page.form.toTexts()
                    is OfBill -> page.form.toTexts()
                    else -> emptyList()
                }
                ArrayList(listOf(page.name) + form)
            },
            restore = { texts ->
                val form = texts.drop(1)
                when (texts[0]) {
                    "entry" -> EntryForm.fromTexts(form, state.entries)?.let(::OfEntry)
                    "bill" -> BillForm.fromTexts(form, state.bills)?.let(::OfBill)
                    else -> listOf(Tabs, Plan, Goal, Count, Atm).find { it.name == texts[0] }
                }
            },
        )
    }
}

/** The same for the same kind of page, whatever is filled in. */
internal val Page.name: String
    get() = when (this) {
        Page.Tabs -> "tabs"
        is Page.OfEntry -> "entry"
        Page.Plan -> "plan"
        is Page.OfBill -> "bill"
        Page.Goal -> "goal"
        Page.Count -> "count"
        Page.Atm -> "atm"
    }

private val Page.depth: Int get() = back?.let { it.depth + 1 } ?: 0

internal fun Page.isDeeperThan(other: Page): Boolean = depth > other.depth
