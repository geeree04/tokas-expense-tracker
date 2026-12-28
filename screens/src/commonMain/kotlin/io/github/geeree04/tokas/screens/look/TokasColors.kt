package io.github.geeree04.tokas.screens.look

import androidx.compose.ui.graphics.Color
import io.github.geeree04.tokas.engine.Category
import io.github.geeree04.tokas.engine.sky.Sky

/**
 * The colours of text, cards and buttons.
 *
 * The scene fades slowly, but these change at once: halfway between dark text on white and white
 * text on dark there would be some minutes in which nothing can be read.
 */
data class TokasColors(
    val background: Color,
    val card: Color,
    val ink: Color,
    val quietInk: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    val selected: Color,
    val profile: Color,
    val chip: Color,
    val onChip: Color,
    val saved: Color,
    val categories: Map<Category, Color>,
) {
    fun of(category: Category): Color = categories.getValue(category)

    companion object {
        private val LagoonCategories = mapOf(
            Category.FOOD to Color(0xFFEF6A3F),
            Category.BILLS to Color(0xFF00869A),
            Category.TRANSPORT to Color(0xFFE0A100),
            Category.SHOPPING to Color(0xFF7C5BD6),
            Category.GOING_OUT to Color(0xFF2F9BE0),
            Category.OTHER to Color(0xFF7A8C92),
        )

        val Day = TokasColors(
            background = Color(0xFFEEF6F6),
            card = Color.White,
            ink = Color(0xFF0A3540),
            quietInk = Color(0xFF4C6A72),
            line = Color(0xFFDFEAEC),
            accent = Color(0xFFEF6A3F),
            onAccent = Color(0xFF2A0D02),
            selected = Color(0xFF00869A),
            profile = Color(0xFF0A3540),
            chip = Color(0xFFFDE6DD),
            onChip = Color(0xFFC9451C),
            saved = Color(0xFF1FA38A),
            categories = LagoonCategories,
        )
        val Sunset = Day.copy(
            background = Color(0xFFF3F0FB),
            ink = Color(0xFF231A4D),
            quietInk = Color(0xFF5D5683),
            line = Color(0xFFE3DCF6),
            accent = Color(0xFF6F42D6),
            onAccent = Color.White,
            selected = Color(0xFF6F42D6),
            profile = Color(0xFF231A4D),
        )
        val Twilight = Day.copy(
            background = Color(0xFF170C33),
            card = Color(0xFF2B1A58),
            ink = Color(0xFFFBF7FF),
            quietInk = Color(0xFFBFAEE6),
            line = Color(0xFF3A2670),
            accent = Color(0xFF8556E3),
            onAccent = Color.White,
            selected = Color(0xFF3FB6C8),
            profile = Color(0xFF4A2F91),
            chip = Color(0xFF4A2F91),
            onChip = Color(0xFFFF9D80),
            categories = LagoonCategories +
                mapOf(
                    Category.BILLS to Color(0xFF3FB6C8),
                    Category.SHOPPING to Color(0xFF9A7BEA),
                    Category.OTHER to Color(0xFF9DADB5),
                ),
        )
        val Night = Twilight.copy(
            accent = Color(0xFFC49BFF),
            onAccent = Color(0xFF170C33),
            selected = Color(0xFFC49BFF),
            saved = Color(0xFFEFE6FF),
            categories = mapOf(
                Category.FOOD to Color(0xFFEE5F8C),
                Category.BILLS to Color(0xFF3D9BD9),
                Category.TRANSPORT to Color(0xFFC98A1B),
                Category.SHOPPING to Color(0xFF9A70F5),
                Category.GOING_OUT to Color(0xFF1FA38A),
                Category.OTHER to Color(0xFF9DADB5),
            ),
        )

        fun of(sky: Sky): TokasColors = when {
            isNight(sky) -> Night
            sky.twilight() >= DARK_FROM -> Twilight
            sky.sunset() >= 0.5 -> Sunset
            else -> Day
        }

        /** From this point white is easier to read on the sky than the dark ink. */
        private const val DARK_FROM = 0.4
    }
}

/** The night has its own layout, with the ring instead of the lagoon. */
fun isNight(sky: Sky): Boolean = sky.night() >= 0.5
