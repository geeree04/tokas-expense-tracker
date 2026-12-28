package io.github.geeree04.tokas.screens.look

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.geeree04.tokas.engine.sky.Sky

/** The colours of the lagoon, one set for each stage of the day. */
internal data class ScenePalette(
    val skyTop: Color,
    val skyMiddle: Color,
    val skyLow: Color,
    val sun: Color,
    val hills: Color,
    val mountain: Color,
    val mountainShade: Color,
    val seaTop: Color,
    val seaBottom: Color,
    val waveBack: Color,
    val waveFront: Color,
    val sail: Color,
    val hull: Color,
    val cloud: Color,
) {
    companion object {
        val Day = ScenePalette(
            skyTop = Color(0xFFFFE3B0),
            skyMiddle = Color(0xFFFFD09A),
            skyLow = Color(0xFFFFC08A),
            sun = Color(0xFFFFF6DC),
            hills = Color(0xFFE59A78),
            mountain = Color(0xFF1D6A70),
            mountainShade = Color(0xFF0F4F58),
            seaTop = Color(0xFF27C0B6),
            seaBottom = Color(0xFF0B8791),
            waveBack = Color(0xFF17B0AD),
            waveFront = Color(0xFF0F969C),
            sail = Color(0xFFEF6A3F),
            hull = Color(0xFF0A3540),
            cloud = Color.White,
        )
        val Sunset = ScenePalette(
            skyTop = Color(0xFFBDA3F5),
            skyMiddle = Color(0xFFF3B9D4),
            skyLow = Color(0xFFFFD3A1),
            sun = Color(0xFFFF9D3C),
            hills = Color(0xFFB98AD8),
            mountain = Color(0xFF6A48AD),
            mountainShade = Color(0xFF4B2F86),
            seaTop = Color(0xFF2FD0C8),
            seaBottom = Color(0xFF14879C),
            waveBack = Color(0xFF1FB7B8),
            waveFront = Color(0xFF139AA8),
            sail = Color(0xFFFF7A4D),
            hull = Color(0xFF231A4D),
            cloud = Color.White,
        )
        val Twilight = ScenePalette(
            skyTop = Color(0xFF33207A),
            skyMiddle = Color(0xFF5A2FB0),
            skyLow = Color(0xFFA864BD),
            sun = Color(0xFFFFB08A),
            hills = Color(0xFF6B429F),
            mountain = Color(0xFF35206F),
            mountainShade = Color(0xFF22134F),
            seaTop = Color(0xFF5F3FAE),
            seaBottom = Color(0xFF241659),
            waveBack = Color(0xFF4A2F95),
            waveFront = Color(0xFF382379),
            sail = Color(0xFFFFA98A),
            hull = Color(0xFF120A30),
            cloud = Color(0xFF8A63C9),
        )

        fun of(sky: Sky): ScenePalette =
            mix(mix(Day, Sunset, sky.sunset()), Twilight, sky.twilight())

        private fun mix(from: ScenePalette, to: ScenePalette, part: Double): ScenePalette {
            fun mix(pick: ScenePalette.() -> Color) = lerp(from.pick(), to.pick(), part.toFloat())
            return ScenePalette(
                skyTop = mix { skyTop },
                skyMiddle = mix { skyMiddle },
                skyLow = mix { skyLow },
                sun = mix { sun },
                hills = mix { hills },
                mountain = mix { mountain },
                mountainShade = mix { mountainShade },
                seaTop = mix { seaTop },
                seaBottom = mix { seaBottom },
                waveBack = mix { waveBack },
                waveFront = mix { waveFront },
                sail = mix { sail },
                hull = mix { hull },
                cloud = mix { cloud },
            )
        }
    }
}
