package io.github.geeree04.tokas.screens.look

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.geeree04.tokas.engine.sky.Sky
import io.github.geeree04.tokas.screens.resources.Res
import io.github.geeree04.tokas.screens.resources.figtree_400
import io.github.geeree04.tokas.screens.resources.figtree_600
import io.github.geeree04.tokas.screens.resources.figtree_700
import io.github.geeree04.tokas.screens.resources.figtree_800
import io.github.geeree04.tokas.screens.resources.inter_tight_400
import io.github.geeree04.tokas.screens.resources.inter_tight_500
import io.github.geeree04.tokas.screens.resources.inter_tight_600
import org.jetbrains.compose.resources.Font

val LocalTokasColors = staticCompositionLocalOf { TokasColors.Day }

/** Colours and letters that fit the moment of the day. */
@Composable
fun TokasTheme(sky: Sky, content: @Composable () -> Unit) {
    val colors = TokasColors.of(sky)
    val scheme = remember(colors) {
        val base = if (colors.card.luminance() > 0.5f) lightColorScheme() else darkColorScheme()
        base.copy(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.background,
            onBackground = colors.ink,
            surface = colors.card,
            onSurface = colors.ink,
            onSurfaceVariant = colors.quietInk,
            surfaceContainerHigh = colors.card,
            outline = colors.quietInk,
            outlineVariant = colors.line,
        )
    }
    val family = if (isNight(sky)) interTight() else figtree()
    CompositionLocalProvider(LocalTokasColors provides colors) {
        MaterialTheme(scheme, typography = remember(family) { typography(family) }) {
            content()
        }
    }
}

@Composable
private fun figtree() = FontFamily(
    Font(Res.font.figtree_400, FontWeight.Normal),
    Font(Res.font.figtree_600, FontWeight.SemiBold),
    Font(Res.font.figtree_700, FontWeight.Bold),
    Font(Res.font.figtree_800, FontWeight.ExtraBold),
)

@Composable
private fun interTight() = FontFamily(
    Font(Res.font.inter_tight_400, FontWeight.Normal),
    Font(Res.font.inter_tight_500, FontWeight.Medium),
    Font(Res.font.inter_tight_600, FontWeight.SemiBold),
)

private fun typography(family: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.inFamily() = copy(fontFamily = family, letterSpacing = 0.sp)
    return Typography(
        displayLarge = base.displayLarge.inFamily(),
        displayMedium = base.displayMedium.inFamily(),
        displaySmall = base.displaySmall.inFamily(),
        headlineLarge = base.headlineLarge.inFamily(),
        headlineMedium = base.headlineMedium.inFamily(),
        headlineSmall = base.headlineSmall.inFamily(),
        titleLarge = base.titleLarge.inFamily(),
        titleMedium = base.titleMedium.inFamily(),
        titleSmall = base.titleSmall.inFamily(),
        bodyLarge = base.bodyLarge.inFamily(),
        bodyMedium = base.bodyMedium.inFamily(),
        bodySmall = base.bodySmall.inFamily(),
        labelLarge = base.labelLarge.inFamily(),
        labelMedium = base.labelMedium.inFamily(),
        labelSmall = base.labelSmall.inFamily(),
    )
}
