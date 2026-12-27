package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin HSV <-> ARGB and accessible container derivation utilities for user-selected
 * custom accent colors (JVM-unit-testable with zero android.graphics.Color dependency).
 */
object CustomAccentColorMath {

    fun hsvToArgb(hue: Float, saturation: Float, value: Float): Long {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - c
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
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    fun argbToHsv(argb: Long): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFFL).toFloat() / 255f
        val g = ((argb shr 8) and 0xFFL).toFloat() / 255f
        val b = (argb and 0xFFL).toFloat() / 255f
        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin
        val hue = when {
            delta <= 0.0001f -> 0f
            cMax == r -> 60f * (((g - b) / delta) % 6f)
            cMax == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val sat = if (cMax <= 0.0001f) 0f else delta / cMax
        return Triple(hue, sat, cMax)
    }

    fun relativeLuminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val srgb = ((argb shr shift) and 0xFFL).toDouble() / 255.0
            return if (srgb <= 0.03928) srgb / 12.92 else Math.pow((srgb + 0.055) / 1.055, 2.4)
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

    fun formatHex(argb: Long): String =
        String.format(java.util.Locale.US, "#%06X", argb and 0xFFFFFFL)

    fun deriveDarkPrimaryArgb(baseArgb: Long): Long {
        val (h, s, v) = argbToHsv(baseArgb)
        val clampedS = s.coerceIn(0.28f, 0.78f)
        var candidateV = v.coerceAtLeast(0.84f)
        var candidate = hsvToArgb(h, clampedS, candidateV)
        while (contrastRatio(bestOnColorArgb(candidate), candidate) < 4.5 && candidateV < 1.0f) {
            candidateV = (candidateV + 0.04f).coerceAtMost(1.0f)
            candidate = hsvToArgb(h, clampedS, candidateV)
        }
        return candidate
    }

    fun deriveLightPrimaryArgb(baseArgb: Long): Long {
        val (h, s, v) = argbToHsv(baseArgb)
        val clampedS = s.coerceIn(0.45f, 0.92f)
        var candidateV = v.coerceIn(0.32f, 0.54f)
        var candidate = hsvToArgb(h, clampedS, candidateV)
        while (contrastRatio(bestOnColorArgb(candidate), candidate) < 4.5 && candidateV > 0.14f) {
            candidateV = (candidateV - 0.04f).coerceAtLeast(0.14f)
            candidate = hsvToArgb(h, clampedS, candidateV)
        }
        return candidate
    }

    fun deriveSecondaryArgb(baseArgb: Long, isDark: Boolean): Long {
        val (h, s, _) = argbToHsv(baseArgb)
        val shiftedHue = (h + 42f) % 360f
        return if (isDark) {
            hsvToArgb(shiftedHue, s.coerceIn(0.30f, 0.72f), 0.86f)
        } else {
            hsvToArgb(shiftedHue, s.coerceIn(0.45f, 0.85f), 0.48f)
        }
    }

    fun deriveDarkContainerArgb(baseArgb: Long): Long {
        val (h, s, _) = argbToHsv(baseArgb)
        return hsvToArgb(h, s.coerceIn(0.35f, 0.78f), 0.28f)
    }

    fun deriveDarkOnContainerArgb(baseArgb: Long): Long {
        val (h, s, _) = argbToHsv(baseArgb)
        return hsvToArgb(h, s.coerceIn(0.12f, 0.34f), 0.96f)
    }

    fun deriveLightContainerArgb(baseArgb: Long): Long {
        val (h, s, _) = argbToHsv(baseArgb)
        return hsvToArgb(h, s.coerceIn(0.14f, 0.30f), 0.96f)
    }

    fun deriveLightOnContainerArgb(baseArgb: Long): Long {
        val (h, s, _) = argbToHsv(baseArgb)
        return hsvToArgb(h, s.coerceIn(0.45f, 0.88f), 0.24f)
    }

    fun bestOnColorArgb(bgArgb: Long): Long {
        val lightInk = 0xFFFFFFFFL
        val darkInk = 0xFF0F172AL
        return if (contrastRatio(lightInk, bgArgb) >= contrastRatio(darkInk, bgArgb)) lightInk else darkInk
    }

    fun toColor(argb: Long): Color = Color(argb.toInt())
}
