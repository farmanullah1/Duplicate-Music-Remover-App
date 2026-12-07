package com.example.data.quality

import android.content.Context
import com.example.data.storage.ImageQuality
import java.io.File
import kotlin.math.log10

data class PhotoQualityScore(
    val score: Int,              // 0..100 overall quality
    val sharpnessScore: Int,     // 0..100 sharpness rating
    val brightnessPercent: Int,  // 0..100% luminance
    val isBlurry: Boolean,       // motion blur or soft focus
    val isDark: Boolean,         // underexposed / dark pocket photo
    val isOverexposed: Boolean,  // blown out highlights
    val label: String            // Human-readable verdict
)

object PhotoQualityAnalyzer {

    fun analyzeFile(file: File): PhotoQualityScore? {
        if (!file.exists() || file.length() == 0L) return null
        return analyzePath(file.absolutePath)
    }

    fun analyzePath(path: String, context: Context? = null, uri: String? = null): PhotoQualityScore? {
        val raw = ImageQuality.analyze(path, context = context, uri = uri) ?: return null

        // Sharpness: typical variance ranges from 10 (very blurry) to 2500+ (very sharp)
        val variance = raw.sharpness
        val sharpnessScore = if (variance > 0f) {
            val logVal = log10(variance.coerceAtLeast(1f))
            ((logVal / 3.3f) * 100f).toInt().coerceIn(0, 100)
        } else 0

        // Brightness: raw is 0..255
        val brightnessPercent = ((raw.brightness / 255f) * 100f).toInt().coerceIn(0, 100)

        val isBlurry = sharpnessScore < 30 || variance < 80f
        val isDark = brightnessPercent < 15
        val isOverexposed = brightnessPercent > 92

        var baseScore = sharpnessScore

        if (isDark) {
            baseScore = (baseScore * 0.4f).toInt()
        } else if (isOverexposed) {
            baseScore = (baseScore * 0.6f).toInt()
        }

        val finalScore = baseScore.coerceIn(0, 100)

        val label = when {
            isDark -> "Underexposed / Dark"
            isBlurry -> "Blurry / Soft Focus"
            isOverexposed -> "Overexposed / Blown"
            finalScore >= 80 -> "Crystal Sharp"
            finalScore >= 60 -> "Good Quality"
            else -> "Fair"
        }

        return PhotoQualityScore(
            score = finalScore,
            sharpnessScore = sharpnessScore,
            brightnessPercent = brightnessPercent,
            isBlurry = isBlurry,
            isDark = isDark,
            isOverexposed = isOverexposed,
            label = label
        )
    }
}
