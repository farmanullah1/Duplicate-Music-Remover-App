package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.data.settings.AccentPalette
import com.example.data.settings.LightSurfaceStyle
import com.example.ui.theme.buildDarkScheme
import com.example.ui.theme.buildLightScheme
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ThemeContrastTest {

    private fun contrastRatio(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        val brighter = max(l1, l2)
        val darker = min(l1, l2)
        return (brighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun allDarkPalettesAndMonochromeMeetWcagContrast() {
        for (palette in AccentPalette.entries) {
            for (amoled in listOf(false, true)) {
                val scheme = buildDarkScheme(palette = palette, amoledBlack = amoled, highContrast = false)
                assertTrue(
                    "onBackground/background contrast failed for $palette amoled=$amoled",
                    contrastRatio(scheme.onBackground, scheme.background) >= 4.5
                )
                assertTrue(
                    "onSurface/surface contrast failed for $palette amoled=$amoled",
                    contrastRatio(scheme.onSurface, scheme.surface) >= 4.5
                )
                assertTrue(
                    "onSurfaceVariant/surfaceContainerHigh contrast failed for $palette amoled=$amoled",
                    contrastRatio(scheme.onSurfaceVariant, scheme.surfaceContainerHigh) >= 4.5
                )
                assertTrue(
                    "onPrimary/primary contrast failed for $palette amoled=$amoled",
                    contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5
                )
                assertTrue(
                    "onPrimaryContainer/primaryContainer contrast failed for $palette amoled=$amoled",
                    contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5
                )
                assertTrue(
                    "Dark onErrorContainer/errorContainer contrast failed for $palette amoled=$amoled",
                    contrastRatio(scheme.onErrorContainer, scheme.errorContainer) >= 4.5
                )
                assertTrue(
                    "Dark onSurface/surfaceContainer contrast failed for $palette amoled=$amoled",
                    contrastRatio(scheme.onSurface, scheme.surfaceContainer) >= 4.5
                )
            }
        }
    }

    @Test
    fun allLightPalettesAndWarmPaperMeetWcagContrast() {
        for (palette in AccentPalette.entries) {
            for (style in LightSurfaceStyle.entries) {
                val scheme = buildLightScheme(palette = palette, highContrast = false, lightSurfaceStyle = style)
                assertTrue(
                    "Light onBackground/background failed for $palette style=$style",
                    contrastRatio(scheme.onBackground, scheme.background) >= 4.5
                )
                assertTrue(
                    "Light onSurface/surface failed for $palette style=$style",
                    contrastRatio(scheme.onSurface, scheme.surface) >= 4.5
                )
                assertTrue(
                    "Light onSurfaceVariant/surfaceContainerHigh failed for $palette style=$style",
                    contrastRatio(scheme.onSurfaceVariant, scheme.surfaceContainerHigh) >= 4.5
                )
                assertTrue(
                    "Light onPrimary/primary failed for $palette style=$style",
                    contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5
                )
                assertTrue(
                    "Light onErrorContainer/errorContainer failed for $palette style=$style",
                    contrastRatio(scheme.onErrorContainer, scheme.errorContainer) >= 4.5
                )
            }
        }
    }

    @Test
    fun highContrastDarkAndLightMeetWcagContrast() {
        for (palette in AccentPalette.entries) {
            for (amoled in listOf(false, true)) {
                val dark = buildDarkScheme(palette = palette, amoledBlack = amoled, highContrast = true)
                assertTrue(
                    "HC Dark onSurface/surface failed for $palette amoled=$amoled",
                    contrastRatio(dark.onSurface, dark.surface) >= 4.5
                )
                assertTrue(
                    "HC Dark onSurfaceVariant/surfaceContainerHigh failed for $palette amoled=$amoled",
                    contrastRatio(dark.onSurfaceVariant, dark.surfaceContainerHigh) >= 4.5
                )
                assertTrue(
                    "HC Dark onPrimary/primary failed for $palette amoled=$amoled",
                    contrastRatio(dark.onPrimary, dark.primary) >= 4.5
                )
            }
            for (style in LightSurfaceStyle.entries) {
                val light = buildLightScheme(palette = palette, highContrast = true, lightSurfaceStyle = style)
                assertTrue(
                    "HC Light onSurface/surface failed for $palette style=$style",
                    contrastRatio(light.onSurface, light.surface) >= 4.5
                )
                assertTrue(
                    "HC Light onSurfaceVariant/surfaceContainerHigh failed for $palette style=$style",
                    contrastRatio(light.onSurfaceVariant, light.surfaceContainerHigh) >= 4.5
                )
                assertTrue(
                    "HC Light onPrimary/primary failed for $palette style=$style",
                    contrastRatio(light.onPrimary, light.primary) >= 4.5
                )
            }
        }
    }

    @Test
    fun customAccentDerivedColorsMeetWcagContrast() {
        val samples = listOf(
            com.example.ui.theme.CustomAccentColorMath.hsvToArgb(0f, 0.9f, 0.95f),   // Red
            com.example.ui.theme.CustomAccentColorMath.hsvToArgb(58f, 0.95f, 0.98f), // Yellow
            com.example.ui.theme.CustomAccentColorMath.hsvToArgb(180f, 0.85f, 0.9f), // Cyan
            com.example.ui.theme.CustomAccentColorMath.hsvToArgb(275f, 0.7f, 0.8f),  // Purple
            com.example.ui.theme.CustomAccentColorMath.hsvToArgb(210f, 0.12f, 0.25f),// Muted dark
            com.example.ui.theme.CustomAccentColorMath.hsvToArgb(320f, 0.35f, 0.98f) // Pastel pink
        )
        for (hex in samples) {
            val darkPrimary = com.example.ui.theme.CustomAccentColorMath.deriveDarkPrimaryArgb(hex)
            val darkOnPrimary = com.example.ui.theme.CustomAccentColorMath.bestOnColorArgb(darkPrimary)
            val darkContainer = com.example.ui.theme.CustomAccentColorMath.deriveDarkContainerArgb(hex)
            val darkOnContainer = com.example.ui.theme.CustomAccentColorMath.deriveDarkOnContainerArgb(hex)
            assertTrue(
                "Custom dark primary contrast failed for ${com.example.ui.theme.CustomAccentColorMath.formatHex(hex)}",
                com.example.ui.theme.CustomAccentColorMath.contrastRatio(darkOnPrimary, darkPrimary) >= 4.5
            )
            assertTrue(
                "Custom dark container contrast failed for ${com.example.ui.theme.CustomAccentColorMath.formatHex(hex)}",
                com.example.ui.theme.CustomAccentColorMath.contrastRatio(darkOnContainer, darkContainer) >= 4.5
            )

            val lightPrimary = com.example.ui.theme.CustomAccentColorMath.deriveLightPrimaryArgb(hex)
            val lightOnPrimary = com.example.ui.theme.CustomAccentColorMath.bestOnColorArgb(lightPrimary)
            val lightContainer = com.example.ui.theme.CustomAccentColorMath.deriveLightContainerArgb(hex)
            val lightOnContainer = com.example.ui.theme.CustomAccentColorMath.deriveLightOnContainerArgb(hex)
            assertTrue(
                "Custom light primary contrast failed for ${com.example.ui.theme.CustomAccentColorMath.formatHex(hex)}",
                com.example.ui.theme.CustomAccentColorMath.contrastRatio(lightOnPrimary, lightPrimary) >= 4.5
            )
            assertTrue(
                "Custom light container contrast failed for ${com.example.ui.theme.CustomAccentColorMath.formatHex(hex)}",
                com.example.ui.theme.CustomAccentColorMath.contrastRatio(lightOnContainer, lightContainer) >= 4.5
            )
        }
    }
}
