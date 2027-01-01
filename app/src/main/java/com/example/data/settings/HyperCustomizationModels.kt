package com.example.data.settings

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class NavIconStyle(val label: String) {
    FILLED("Filled"),
    OUTLINED("Outlined"),
    MINIMAL("Minimal")
}

enum class FabPosition(val label: String) {
    END("Bottom Right"),
    START("Bottom Left"),
    CENTER("Centered"),
    HIDDEN("Hidden")
}

enum class ToolsLayoutMode(val label: String) {
    LIST("List"),
    GRID_2("2-Column"),
    GRID_3("3-Column")
}

enum class CleanViewMode(val label: String) {
    DECK("Swipe Deck"),
    GRID("Grid"),
    LIST("List")
}

enum class CleanBadgeStyle(val label: String) {
    PILL("Pill"),
    OUTLINE("Outline"),
    DOT("Minimal Dot")
}

enum class StorageChartStyle(val label: String) {
    DONUT("Donut"),
    HORIZONTAL_BARS("Bars"),
    STACKED_BAR("Stacked")
}

enum class DateFormatPreset(val label: String, val pattern: String) {
    RELATIVE("Relative", "dd MMM yyyy"),
    DMY("DD MMM YYYY", "dd MMM yyyy"),
    MDY("MM/DD/YYYY", "MM/dd/yyyy"),
    ISO("YYYY-MM-DD", "yyyy-MM-dd")
}

enum class SettingsCategory(val id: String) {
    ALL("all"),
    THEMES("themes"),
    NAV("nav"),
    SCREENS("screens"),
    FORMAT("format"),
    PRESETS("presets"),
    CORE("core")
}

enum class ContrastGrade(val label: String, val passesBody: Boolean) {
    AAA("AAA", true),
    AA("AA", true),
    AA_LARGE("AA Large", false),
    LOW("Low", false)
}

data class ColorThemeOverride(
    val primaryHex: Long? = null,
    val secondaryHex: Long? = null,
    val surfaceTintHex: Long? = null
) {
    val isEmpty: Boolean get() = primaryHex == null && secondaryHex == null && surfaceTintHex == null

    fun toJson(): JSONObject = JSONObject().apply {
        if (primaryHex != null) put("primary", primaryHex)
        if (secondaryHex != null) put("secondary", secondaryHex)
        if (surfaceTintHex != null) put("surfaceTint", surfaceTintHex)
    }

    fun encode(): String = if (isEmpty) "" else toJson().toString()

    companion object {
        fun fromJson(obj: JSONObject?): ColorThemeOverride {
            if (obj == null) return ColorThemeOverride()
            return ColorThemeOverride(
                primaryHex = obj.optLongOrNull("primary"),
                secondaryHex = obj.optLongOrNull("secondary"),
                surfaceTintHex = obj.optLongOrNull("surfaceTint")
            )
        }

        fun decode(raw: String?): ColorThemeOverride {
            if (raw.isNullOrBlank()) return ColorThemeOverride()
            return runCatching { fromJson(JSONObject(raw)) }.getOrDefault(ColorThemeOverride())
        }
    }
}

data class SemanticStatusColors(
    val keepHex: Long? = null,
    val trashHex: Long? = null,
    val warningHex: Long? = null
) {
    val isEmpty: Boolean get() = keepHex == null && trashHex == null && warningHex == null

    fun toJson(): JSONObject = JSONObject().apply {
        if (keepHex != null) put("keep", keepHex)
        if (trashHex != null) put("trash", trashHex)
        if (warningHex != null) put("warning", warningHex)
    }

    fun encode(): String = if (isEmpty) "" else toJson().toString()

    companion object {
        fun fromJson(obj: JSONObject?): SemanticStatusColors {
            if (obj == null) return SemanticStatusColors()
            return SemanticStatusColors(
                keepHex = obj.optLongOrNull("keep"),
                trashHex = obj.optLongOrNull("trash"),
                warningHex = obj.optLongOrNull("warning")
            )
        }

        fun decode(raw: String?): SemanticStatusColors {
            if (raw.isNullOrBlank()) return SemanticStatusColors()
            return runCatching { fromJson(JSONObject(raw)) }.getOrDefault(SemanticStatusColors())
        }
    }
}

private fun JSONObject.optLongOrNull(key: String): Long? =
    if (has(key) && !isNull(key)) {
        val v = optLong(key, Long.MIN_VALUE)
        if (v == Long.MIN_VALUE) null else (0xFF000000L or (v and 0x00FFFFFFL))
    } else null

/**
 * Pure-JVM WCAG 2.1 contrast & color-space math so it runs cleanly in unit tests
 * and live Color Mixer UI without Android framework coupling.
 */
object ContrastMath {

    fun parseHexColor(input: String): Long? {
        val cleaned = input.trim().removePrefix("#").uppercase()
        if (cleaned.length != 6 && cleaned.length != 8) return null
        val rgb = cleaned.takeLast(6).toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }

    fun formatHex(argb: Long): String =
        String.format("#%06X", (argb and 0x00FFFFFFL).toInt())

    fun relativeLuminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val srgb = ((argb shr shift) and 0xFFL).toDouble() / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun grade(ratio: Double): ContrastGrade = when {
        ratio >= 7.0 -> ContrastGrade.AAA
        ratio >= 4.5 -> ContrastGrade.AA
        ratio >= 3.0 -> ContrastGrade.AA_LARGE
        else -> ContrastGrade.LOW
    }

    fun argbToHsl(argb: Long): FloatArray {
        val r = ((argb shr 16) and 0xFFL).toFloat() / 255f
        val g = ((argb shr 8) and 0xFFL).toFloat() / 255f
        val b = (argb and 0xFFL).toFloat() / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val d = maxC - minC
        val l = (maxC + minC) / 2f
        val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
        val h = when {
            d == 0f -> 0f
            maxC == r -> 60f * (((g - b) / d) % 6f)
            maxC == g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun hslToArgb(hue: Float, sat: Float, light: Float): Long {
        val h = ((hue % 360f) + 360f) % 360f
        val s = sat.coerceIn(0f, 1f)
        val l = light.coerceIn(0f, 1f)
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).toInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).toInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).toInt().coerceIn(0, 255)
        return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    /**
     * Nudges foreground lightness away from [bgArgb] until contrast reaches at least [minRatio].
     */
    fun autoFixForeground(fgArgb: Long, bgArgb: Long, minRatio: Double = 4.5): Long {
        if (contrastRatio(fgArgb, bgArgb) >= minRatio) return fgArgb
        val hsl = argbToHsl(fgArgb)
        val lighten = relativeLuminance(bgArgb) < 0.35
        var best = fgArgb
        var bestRatio = contrastRatio(fgArgb, bgArgb)
        for (step in 1..40) {
            val delta = step * 0.025f
            val nextL = if (lighten) (hsl[2] + delta).coerceAtMost(0.97f) else (hsl[2] - delta).coerceAtLeast(0.05f)
            val candidate = hslToArgb(hsl[0], hsl[1], nextL)
            val ratio = contrastRatio(candidate, bgArgb)
            if (ratio > bestRatio) {
                best = candidate
                bestRatio = ratio
            }
            if (ratio >= minRatio) return candidate
        }
        val fallback = if (lighten) 0xFFF8FAFC else 0xFF0F172A
        return if (contrastRatio(fallback, bgArgb) >= bestRatio) fallback else best
    }
}

data class NavTabOption(
    val route: String,
    val label: String,
    val isCore: Boolean = false
)

object HyperCustomizationDefaults {
    const val MIN_PINNED_TABS = 3
    const val MAX_PINNED_TABS = 5
    const val MAX_QUICK_ACTIONS = 6

    const val MIN_OPACITY_SCALE = 0.55f
    const val MAX_OPACITY_SCALE = 1.0f
    const val MIN_BLUR_SCALE = 0.0f
    const val MAX_BLUR_SCALE = 1.6f
    const val MIN_CORNER_RADIUS_DP = 0f
    const val MAX_CORNER_RADIUS_DP = 32f
    const val MIN_SPACING_SCALE = 0.72f
    const val MAX_SPACING_SCALE = 1.25f
    const val MIN_ELEVATION_SCALE = 0.0f
    const val MAX_ELEVATION_SCALE = 2.0f
    const val MIN_ANIMATION_SPEED = 0.0f
    const val MAX_ANIMATION_SPEED = 1.5f

    val NAV_TAB_CATALOG: List<NavTabOption> = listOf(
        NavTabOption("home", "Home", isCore = true),
        NavTabOption("clean", "Clean", isCore = true),
        NavTabOption("storage", "Storage", isCore = true),
        NavTabOption("tools", "Tools", isCore = true),
        NavTabOption("vault", "Vault"),
        NavTabOption("duplicates", "Duplicates"),
        NavTabOption("screenshots", "Screenshots"),
        NavTabOption("history", "History"),
        NavTabOption("analyzer", "Analyzer"),
        NavTabOption("settings", "Settings")
    )

    val DEFAULT_PINNED_TABS: List<String> = listOf("home", "clean", "storage", "tools")

    val START_SCREEN_OPTIONS: List<NavTabOption> = NAV_TAB_CATALOG.filter { it.route != "settings" }

    val COLOR_SWATCHES: List<Long> = listOf(
        0xFFF1CA62L, // Honey
        0xFF2DD4BFL, // Teal
        0xFF818CF8L, // Indigo
        0xFFFB7185L, // Rose
        0xFF34D399L, // Emerald
        0xFF38BDF8L, // Sky
        0xFFF97316L, // Tangerine
        0xFFA78BFAL, // Violet
        0xFFEAB308L, // Amber
        0xFF94A3B8L  // Slate
    )

    val DEFAULT_START_TOOL_ORDER: List<String> = listOf(
        "vault",
        "duplicates",
        "photo_audit",
        "junk",
        "smart_rules",
        "apk_inspector",
        "social_cleaner",
        "compressor",
        "screenshots",
        "analyzer",
        "storage",
        "recycle_bin",
        "quick_folders",
        "file_explorer",
        "history"
    )

    fun normalizePinnedTabs(raw: List<String>): List<String> {
        val allowed = NAV_TAB_CATALOG.map { it.route }.toSet()
        val distinct = raw.filter { it in allowed }.distinct().take(MAX_PINNED_TABS)
        if (distinct.size >= MIN_PINNED_TABS) return distinct
        val filled = distinct.toMutableList()
        for (fallback in DEFAULT_PINNED_TABS) {
            if (filled.size >= MIN_PINNED_TABS) break
            if (fallback !in filled) filled.add(fallback)
        }
        return filled
    }

    fun clampOpacity(value: Float): Float = value.coerceIn(MIN_OPACITY_SCALE, MAX_OPACITY_SCALE)
    fun clampBlur(value: Float): Float = value.coerceIn(MIN_BLUR_SCALE, MAX_BLUR_SCALE)
    fun clampCornerDp(value: Float): Float = value.coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP)
    fun clampSpacing(value: Float): Float = value.coerceIn(MIN_SPACING_SCALE, MAX_SPACING_SCALE)
    fun clampElevation(value: Float): Float = value.coerceIn(MIN_ELEVATION_SCALE, MAX_ELEVATION_SCALE)
    fun clampAnimationSpeed(value: Float): Float = value.coerceIn(MIN_ANIMATION_SPEED, MAX_ANIMATION_SPEED)
    fun clampExplorerColumns(value: Int): Int = value.coerceIn(2, 4)
    fun clampByteDecimals(value: Int): Int = value.coerceIn(0, 2)
}
