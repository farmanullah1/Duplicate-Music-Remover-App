package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.settings.AccentPalette

object Spacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

object Sizes {
    val touch = 48.dp
    val iconSm = 20.dp
    val icon = 24.dp
    val iconLg = 32.dp
    val iconHero = 56.dp
    val thumb = 56.dp
    val thumbLg = 72.dp
    val bottomBar = 68.dp
    val railWidth = 88.dp
    val drawerWidth = 280.dp
    val maxContent = 1040.dp
    val maxContentNarrow = 720.dp
}

// Brand & Semantic Status Colors
val Teal400 = Color(0xFF2DD4BF)
val Teal600 = Color(0xFF0D9488)
val Teal900 = Color(0xFF0B3B36)
val Violet400 = Color(0xFF8B7CF6)
val Violet600 = Color(0xFF4F46E5)
val Gold400 = Color(0xFFF5C451)
val Gold700 = Color(0xFFB7791F)
val Success = Color(0xFF22C55E)
val Warning = Color(0xFFF59E0B)
val Danger = Color(0xFFEF4444)

// High-Contrast Deep Obsidian Dark & AMOLED Surfaces
val DarkBg = Color(0xFF000000)
val DarkCanvas = Color(0xFF0D0D0F)
val DarkSurface = Color(0xFF151518)
val DarkSurface2 = Color(0xFF1C1C20)
val DarkSurface3 = Color(0xFF222126)
val DarkOutline = Color(0xFF34322E)
val DarkText = Color(0xFFFFFFFF)
val DarkTextDim = Color(0xFFD2CFC7)

// Pure White Light Surfaces with muted warm neutrals
val LightBg = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurface2 = Color(0xFFF3EFE7)
val LightSurface3 = Color(0xFFEAE4D9)
val LightOutline = Color(0xFFE5DFD5)
val LightText = Color(0xFF191714)
val LightTextDim = Color(0xFF585249)

// Warm Paper Soft Light Surfaces
val WarmPaperBg = Color(0xFFFAF7F2)
val WarmPaperSurface = Color(0xFFFFFDF9)
val WarmPaperSurface2 = Color(0xFFF3EDE2)
val WarmPaperSurface3 = Color(0xFFE9E0D1)
val WarmPaperOutline = Color(0xFFE0D6C6)
val WarmPaperText = Color(0xFF1C1917)
val WarmPaperTextDim = Color(0xFF57534E)

// Soft Honey Brand Tokens
val HoneySoft = Color(0xFFF1CA62)
val HoneyButter = Color(0xFFFBEBB5)
val HoneyOchre = Color(0xFF8A6300)
val HoneyEspresso = Color(0xFF1F1805)

// Category colors
val CatAudio = Color(0xFF8B7CF6)
val CatImage = Color(0xFF0EA5E9)
val CatVideo = Color(0xFFF43F5E)
val CatDocument = Color(0xFFF59E0B)
val CatArchive = Color(0xFFF97316)
val CatApk = Color(0xFF10B981)
val CatOther = Color(0xFF94A3B8)
val CatSystem = Color(0xFF64748B)

// Legacy static gradients (maintained for fallback compatibility)
val BrandGradient = Brush.linearGradient(listOf(HoneySoft, Color(0xFFE0B44A)))
val HeroGradient = Brush.linearGradient(listOf(Color(0xFF1A1712), Color(0xFF121215), Color(0xFF0D0D0F)))
val DangerGradient = Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C)))

fun primaryButtonContentColorFor(palette: AccentPalette, dark: Boolean): Color = when (palette) {
    AccentPalette.HONEY -> if (dark) HoneyEspresso else Color(0xFF231B06)
    else -> Color.White
}

fun brandGradientFor(palette: AccentPalette, dark: Boolean): Brush {
    val stops = when (palette) {
        AccentPalette.HONEY -> if (dark) {
            listOf(Color(0xFFF3CF6B), Color(0xFFE2B649))
        } else {
            listOf(Color(0xFFF5D87F), Color(0xFFE6BE53))
        }
        AccentPalette.MONOCHROME -> if (dark) listOf(Color(0xFF2B3442), Color(0xFF171D26)) else listOf(Color(0xFF1E293B), Color(0xFF0F172A))
        AccentPalette.TEAL -> if (dark) listOf(Color(0xFF0D9488), Color(0xFF4F46E5)) else listOf(Color(0xFF0D9488), Color(0xFF4338CA))
        AccentPalette.INDIGO -> if (dark) listOf(Color(0xFF4F46E5), Color(0xFF0284C7)) else listOf(Color(0xFF4338CA), Color(0xFF0369A1))
        AccentPalette.AMBER -> if (dark) listOf(Color(0xFFD97706), Color(0xFF0D9488)) else listOf(Color(0xFFB45309), Color(0xFF0F766E))
        AccentPalette.ROSE -> if (dark) listOf(Color(0xFFE11D48), Color(0xFF7C3AED)) else listOf(Color(0xFFBE123C), Color(0xFF6D28D9))
    }
    return Brush.linearGradient(stops)
}

fun heroBrushFor(palette: AccentPalette, dark: Boolean): Brush {
    val stops = when (palette) {
        AccentPalette.HONEY -> if (dark) {
            listOf(Color(0xFF1E1B14), Color(0xFF141417), Color(0xFF0D0D0F))
        } else {
            listOf(Color(0xFF262118), Color(0xFF1A1814), Color(0xFF12110F))
        }
        AccentPalette.MONOCHROME -> if (dark) {
            listOf(Color(0xFF161B24), Color(0xFF11161F), Color(0xFF0B0E14))
        } else {
            listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF020617))
        }
        AccentPalette.TEAL -> if (dark) {
            listOf(Color(0xFF0A322E), Color(0xFF0F2744), Color(0xFF1B1646))
        } else {
            listOf(Color(0xFF0F4C46), Color(0xFF163B63), Color(0xFF2B246B))
        }
        AccentPalette.INDIGO -> if (dark) {
            listOf(Color(0xFF1E1B4B), Color(0xFF172554), Color(0xFF0C4A6E))
        } else {
            listOf(Color(0xFF2E2A72), Color(0xFF1E3A8A), Color(0xFF075985))
        }
        AccentPalette.AMBER -> if (dark) {
            listOf(Color(0xFF451A03), Color(0xFF3F2305), Color(0xFF0F3B36))
        } else {
            listOf(Color(0xFF78350F), Color(0xFF5C340A), Color(0xFF115E59))
        }
        AccentPalette.ROSE -> if (dark) {
            listOf(Color(0xFF4C0519), Color(0xFF3B0764), Color(0xFF1E1B4B))
        } else {
            listOf(Color(0xFF881337), Color(0xFF581C87), Color(0xFF312E81))
        }
    }
    return Brush.linearGradient(stops)
}
