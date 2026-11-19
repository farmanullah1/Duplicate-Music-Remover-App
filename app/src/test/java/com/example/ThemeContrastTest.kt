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
}
