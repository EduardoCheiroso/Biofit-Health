package com.biofit.health.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BiofitThemePaletteContrastTest {

    @Test
    fun allPalettesMeetWcagAaContrastInLightAndDarkModes() {
        val minNormalTextRatio = 4.5

        BiofitThemePalette.entries.forEach { palette ->
            listOf(false to palette.light, true to palette.dark).forEach { (isDark, tokens) ->
                val mode = if (isDark) "dark" else "light"
                val pairs = listOf(
                    "onPrimary/primary" to (tokens.onPrimary to tokens.primary),
                    "onPrimaryContainer/primaryContainer" to (tokens.onPrimaryContainer to tokens.primaryContainer),
                    "onSecondary/secondary" to (tokens.onSecondary to tokens.secondary),
                    "onSecondaryContainer/secondaryContainer" to (tokens.onSecondaryContainer to tokens.secondaryContainer),
                    "onBackground/background" to (tokens.onBackground to tokens.background),
                    "onSurface/surface" to (tokens.onSurface to tokens.surface),
                    "onSurfaceVariant/surfaceVariant" to (tokens.onSurfaceVariant to tokens.surfaceVariant),
                    "onSurfaceVariant/surface" to (tokens.onSurfaceVariant to tokens.surface),
                    "onError/error" to (tokens.onError to tokens.error),
                    "onErrorContainer/errorContainer" to (tokens.onErrorContainer to tokens.errorContainer),
                )

                pairs.forEach { (pairName, colors) ->
                    val ratio = WcagContrastCalculator.contrastRatio(colors.first, colors.second)
                    assertTrue(
                        "Paleta ${palette.name} ($mode) falhou WCAG AA em $pairName: contraste=%.2f (mínimo %.1f)"
                            .format(ratio, minNormalTextRatio),
                        ratio >= minNormalTextRatio,
                    )
                }
            }
        }
    }

    @Test
    fun rosaPalettePreservesExactOriginalColors() {
        val rosa = BiofitThemePalette.ROSA
        assertEquals(BiofitPinkPrimary, rosa.light.primary)
        assertEquals(BiofitOnPink, rosa.light.onPrimary)
        assertEquals(BiofitPinkSoft, rosa.light.primaryContainer)
        assertEquals(BiofitBackground, rosa.light.background)
        assertEquals(BiofitText, rosa.light.onBackground)
        assertEquals(BiofitDarkBackground, rosa.dark.background)
        assertEquals(BiofitDarkText, rosa.dark.onBackground)
    }

    @Test
    fun vinhoKiryuPaletteMatchesRequestedTokens() {
        val vinho = BiofitThemePalette.VINHO
        assertEquals(Color(0xFF7B1E2B), vinho.light.primary)
        assertEquals(Color(0xFFFFFFFF), vinho.light.onPrimary)
        assertEquals(Color(0xFFF2D8DC), vinho.light.primaryContainer)
        assertEquals(Color(0xFF3B0D14), vinho.light.onPrimaryContainer)
        assertEquals(Color(0xFFFAF7F7), vinho.light.background)
        assertEquals(Color(0xFF241C1E), vinho.light.onBackground)

        assertEquals(Color(0xFFC44557), vinho.dark.primary)
        assertEquals(Color(0xFFFFFFFF), vinho.dark.onPrimary)
    }

    @Test
    fun fromNameFallsBackToDefaultSafely() {
        assertEquals(BiofitThemePalette.DEFAULT, BiofitThemePalette.fromName(null))
        assertEquals(BiofitThemePalette.DEFAULT, BiofitThemePalette.fromName(""))
        assertEquals(BiofitThemePalette.DEFAULT, BiofitThemePalette.fromName("inexistente"))
        assertEquals(BiofitThemePalette.VINHO, BiofitThemePalette.fromName("vinho"))
        assertEquals(BiofitThemePalette.AZUL_MARINHO, BiofitThemePalette.fromName("AZUL_MARINHO"))
    }
}
