package com.biofit.health.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class BiofitExtendedColors(
    val cardShadow: Color,
    val isDark: Boolean,
)

val LocalBiofitExtendedColors = staticCompositionLocalOf {
    BiofitExtendedColors(
        cardShadow = BiofitShadowLight,
        isDark = false,
    )
}

/**
 * Escala oficial de espaçamento do Biofit-Health: estritamente em múltiplos de 8.dp.
 */
object BiofitSpacing {
    val xs = 8.dp
    val sm = 16.dp
    val md = 24.dp
    val lg = 32.dp
}

@Composable
fun BiofitHealthTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: BiofitThemePalette = BiofitThemePalette.DEFAULT,
    content: @Composable () -> Unit,
) {
    val tokens = palette.tokens(darkTheme)
    val colorScheme = palette.colorScheme(darkTheme)
    val extendedColors = BiofitExtendedColors(
        cardShadow = tokens.cardShadow,
        isDark = darkTheme,
    )

    CompositionLocalProvider(LocalBiofitExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BiofitTypography,
            shapes = BiofitShapes,
            content = content,
        )
    }
}
