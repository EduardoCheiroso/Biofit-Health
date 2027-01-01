package com.biofit.health.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@Immutable
data class BiofitPaletteTokens(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val cardShadow: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
) {
    fun toLightColorScheme(): ColorScheme = lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = outline,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
    )

    fun toDarkColorScheme(): ColorScheme = darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = outline,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
    )
}

/**
 * Catálogo central de paletas pré-definidas do Biofit-Health.
 *
 * Todas as paletas garantem contraste WCAG AA (>= 4.5:1) para os pares principais
 * de texto/fundo nos modos claro e escuro, preservando intactas as cores semânticas
 * dos gráficos de corrida/natação e o alto contraste do Modo Borda.
 */
enum class BiofitThemePalette(
    val displayName: String,
    val light: BiofitPaletteTokens,
    val dark: BiofitPaletteTokens,
) {
    ROSA(
        displayName = "Rosa",
        light = BiofitPaletteTokens(
            primary = BiofitPinkPrimary,
            onPrimary = BiofitOnPink,
            primaryContainer = BiofitPinkSoft,
            onPrimaryContainer = BiofitText,
            secondary = BiofitPinkSoft,
            onSecondary = BiofitText,
            secondaryContainer = BiofitSurfaceVariant,
            onSecondaryContainer = BiofitText,
            background = BiofitBackground,
            onBackground = BiofitText,
            surface = BiofitSurface,
            onSurface = BiofitText,
            surfaceVariant = BiofitSurfaceVariant,
            onSurfaceVariant = BiofitTextMuted,
            outline = BiofitOutline,
            cardShadow = BiofitShadowLight,
            error = BiofitErrorLight,
            onError = BiofitOnErrorLight,
            errorContainer = BiofitErrorContainerLight,
            onErrorContainer = BiofitOnErrorContainerLight,
        ),
        dark = BiofitPaletteTokens(
            primary = BiofitPinkPrimary,
            onPrimary = BiofitOnPink,
            primaryContainer = BiofitDarkPrimaryContainer,
            onPrimaryContainer = BiofitDarkOnPrimaryContainer,
            secondary = BiofitDarkPrimaryContainer,
            onSecondary = BiofitDarkOnPrimaryContainer,
            secondaryContainer = BiofitDarkSurfaceVariant,
            onSecondaryContainer = BiofitDarkText,
            background = BiofitDarkBackground,
            onBackground = BiofitDarkText,
            surface = BiofitDarkSurface,
            onSurface = BiofitDarkText,
            surfaceVariant = BiofitDarkSurfaceVariant,
            onSurfaceVariant = BiofitDarkTextMuted,
            outline = BiofitDarkOutline,
            cardShadow = BiofitShadowDark,
            error = BiofitErrorDark,
            onError = BiofitOnErrorDark,
            errorContainer = BiofitErrorContainerDark,
            onErrorContainer = BiofitOnErrorContainerDark,
        ),
    ),

    VINHO(
        displayName = "Vinho (Kiryu)",
        light = BiofitPaletteTokens(
            primary = Color(0xFF7B1E2B),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFF2D8DC),
            onPrimaryContainer = Color(0xFF3B0D14),
            secondary = Color(0xFFF2D8DC),
            onSecondary = Color(0xFF3B0D14),
            secondaryContainer = Color(0xFFF5ECEE),
            onSecondaryContainer = Color(0xFF241C1E),
            background = Color(0xFFFAF7F7),
            onBackground = Color(0xFF241C1E),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF241C1E),
            surfaceVariant = Color(0xFFF5ECEE),
            onSurfaceVariant = Color(0xFF5D4B4F),
            outline = Color(0xFFE6D5D8),
            cardShadow = Color(0x267B1E2B),
            error = BiofitErrorLight,
            onError = BiofitOnErrorLight,
            errorContainer = BiofitErrorContainerLight,
            onErrorContainer = BiofitOnErrorContainerLight,
        ),
        dark = BiofitPaletteTokens(
            primary = Color(0xFFC44557),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFF561923),
            onPrimaryContainer = Color(0xFFFDE4E7),
            secondary = Color(0xFF561923),
            onSecondary = Color(0xFFFDE4E7),
            secondaryContainer = Color(0xFF2D2325),
            onSecondaryContainer = Color(0xFFF6ECEE),
            background = Color(0xFF151011),
            onBackground = Color(0xFFF6ECEE),
            surface = Color(0xFF20191B),
            onSurface = Color(0xFFF6ECEE),
            surfaceVariant = Color(0xFF2D2325),
            onSurfaceVariant = Color(0xFFC9B6BA),
            outline = Color(0xFF453538),
            cardShadow = BiofitShadowDark,
            error = BiofitErrorDark,
            onError = BiofitOnErrorDark,
            errorContainer = BiofitErrorContainerDark,
            onErrorContainer = BiofitOnErrorContainerDark,
        ),
    ),

    AZUL_MARINHO(
        displayName = "Azul Marinho",
        light = BiofitPaletteTokens(
            primary = Color(0xFF1B4965),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFD9EAF5),
            onPrimaryContainer = Color(0xFF0D283A),
            secondary = Color(0xFFD9EAF5),
            onSecondary = Color(0xFF0D283A),
            secondaryContainer = Color(0xFFEAF1F7),
            onSecondaryContainer = Color(0xFF18222B),
            background = Color(0xFFF6F9FC),
            onBackground = Color(0xFF18222B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF18222B),
            surfaceVariant = Color(0xFFEAF1F7),
            onSurfaceVariant = Color(0xFF4A5B6B),
            outline = Color(0xFFD0DCE7),
            cardShadow = Color(0x241B4965),
            error = BiofitErrorLight,
            onError = BiofitOnErrorLight,
            errorContainer = BiofitErrorContainerLight,
            onErrorContainer = BiofitOnErrorContainerLight,
        ),
        dark = BiofitPaletteTokens(
            primary = Color(0xFF6BB2E0),
            onPrimary = Color(0xFF0B2233),
            primaryContainer = Color(0xFF173A52),
            onPrimaryContainer = Color(0xFFDCEEFB),
            secondary = Color(0xFF173A52),
            onSecondary = Color(0xFFDCEEFB),
            secondaryContainer = Color(0xFF232E38),
            onSecondaryContainer = Color(0xFFEDF3F8),
            background = Color(0xFF0F1419),
            onBackground = Color(0xFFEDF3F8),
            surface = Color(0xFF182028),
            onSurface = Color(0xFFEDF3F8),
            surfaceVariant = Color(0xFF232E38),
            onSurfaceVariant = Color(0xFFB4C4D3),
            outline = Color(0xFF364554),
            cardShadow = BiofitShadowDark,
            error = BiofitErrorDark,
            onError = BiofitOnErrorDark,
            errorContainer = BiofitErrorContainerDark,
            onErrorContainer = BiofitOnErrorContainerDark,
        ),
    ),

    VERDE_ESMERALDA(
        displayName = "Verde Esmeralda",
        light = BiofitPaletteTokens(
            primary = Color(0xFF1B5E3E),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFD8EFE2),
            onPrimaryContainer = Color(0xFF0C2E1E),
            secondary = Color(0xFFD8EFE2),
            onSecondary = Color(0xFF0C2E1E),
            secondaryContainer = Color(0xFFE9F3ED),
            onSecondaryContainer = Color(0xFF18251F),
            background = Color(0xFFF6FAF8),
            onBackground = Color(0xFF18251F),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF18251F),
            surfaceVariant = Color(0xFFE9F3ED),
            onSurfaceVariant = Color(0xFF475E52),
            outline = Color(0xFFCFE0D6),
            cardShadow = Color(0x241B5E3E),
            error = BiofitErrorLight,
            onError = BiofitOnErrorLight,
            errorContainer = BiofitErrorContainerLight,
            onErrorContainer = BiofitOnErrorContainerLight,
        ),
        dark = BiofitPaletteTokens(
            primary = Color(0xFF5FC492),
            onPrimary = Color(0xFF0A291A),
            primaryContainer = Color(0xFF16432D),
            onPrimaryContainer = Color(0xFFDDF5E8),
            secondary = Color(0xFF16432D),
            onSecondary = Color(0xFFDDF5E8),
            secondaryContainer = Color(0xFF223029),
            onSecondaryContainer = Color(0xFFECF5F0),
            background = Color(0xFF0F1612),
            onBackground = Color(0xFFECF5F0),
            surface = Color(0xFF18221D),
            onSurface = Color(0xFFECF5F0),
            surfaceVariant = Color(0xFF223029),
            onSurfaceVariant = Color(0xFFB3C8BC),
            outline = Color(0xFF34493E),
            cardShadow = BiofitShadowDark,
            error = BiofitErrorDark,
            onError = BiofitOnErrorDark,
            errorContainer = BiofitErrorContainerDark,
            onErrorContainer = BiofitOnErrorContainerDark,
        ),
    ),

    GRAFITE_AMBAR(
        displayName = "Grafite / Âmbar",
        light = BiofitPaletteTokens(
            primary = Color(0xFF3D434C),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFF6E6C5),
            onPrimaryContainer = Color(0xFF332308),
            secondary = Color(0xFFF6E6C5),
            onSecondary = Color(0xFF332308),
            secondaryContainer = Color(0xFFF0EEEA),
            onSecondaryContainer = Color(0xFF1F2124),
            background = Color(0xFFFAF9F7),
            onBackground = Color(0xFF1F2124),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1F2124),
            surfaceVariant = Color(0xFFF0EEEA),
            onSurfaceVariant = Color(0xFF52555C),
            outline = Color(0xFFDCD9D2),
            cardShadow = Color(0x243D434C),
            error = BiofitErrorLight,
            onError = BiofitOnErrorLight,
            errorContainer = BiofitErrorContainerLight,
            onErrorContainer = BiofitOnErrorContainerLight,
        ),
        dark = BiofitPaletteTokens(
            primary = Color(0xFFE5B35C),
            onPrimary = Color(0xFF2B1D05),
            primaryContainer = Color(0xFF47371D),
            onPrimaryContainer = Color(0xFFFAE8C5),
            secondary = Color(0xFF47371D),
            onSecondary = Color(0xFFFAE8C5),
            secondaryContainer = Color(0xFF282B30),
            onSecondaryContainer = Color(0xFFF2F1EE),
            background = Color(0xFF131416),
            onBackground = Color(0xFFF2F1EE),
            surface = Color(0xFF1C1E21),
            onSurface = Color(0xFFF2F1EE),
            surfaceVariant = Color(0xFF282B30),
            onSurfaceVariant = Color(0xFFC0C2C7),
            outline = Color(0xFF3D4148),
            cardShadow = BiofitShadowDark,
            error = BiofitErrorDark,
            onError = BiofitOnErrorDark,
            errorContainer = BiofitErrorContainerDark,
            onErrorContainer = BiofitOnErrorContainerDark,
        ),
    ),
    ;

    fun tokens(darkTheme: Boolean): BiofitPaletteTokens = if (darkTheme) dark else light

    fun colorScheme(darkTheme: Boolean): ColorScheme =
        if (darkTheme) dark.toDarkColorScheme() else light.toLightColorScheme()

    companion object {
        val DEFAULT: BiofitThemePalette = ROSA

        fun fromName(raw: String?): BiofitThemePalette =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * Cálculo oficial WCAG 2.1 de luminância relativa e razão de contraste entre duas cores sRGB.
 */
object WcagContrastCalculator {
    fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble().coerceIn(0.0, 1.0)
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
