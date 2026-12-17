package com.example.data.quality

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ReceiptDetectionResult(
    val isReceiptOrDoc: Boolean,
    val confidence: Int,
    val reason: String
)

object ReceiptAndBlurDetector {

    private val docNameKeywords = listOf(
        "receipt", "invoice", "bill", "ticket", "scan", "doc",
        "statement", "tax", "order", "boarding", "pass"
    )

    fun analyzePath(path: String, context: Context? = null, uri: String? = null): ReceiptDetectionResult? {
        val file = File(path)
        val fileExists = file.exists() && file.isFile
        val contentUri = if (!fileExists && context != null) {
            parseContentUri(uri) ?: parseContentUri(path)
        } else null
        if (!fileExists && contentUri == null) return null

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (fileExists) {
                BitmapFactory.decodeFile(path, bounds)
            } else {
                val safeCtx = context ?: return@runCatching null
                val safeUri = contentUri ?: return@runCatching null
                safeCtx.contentResolver.openInputStream(safeUri)?.use { inp ->
                    BitmapFactory.decodeStream(inp, null, bounds)
                }
            }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return@runCatching null

            val maxEdge = max(w, h)
            var sample = 1
            while (maxEdge / sample > 256) sample *= 2

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = if (fileExists) {
                BitmapFactory.decodeFile(path, opts)
            } else {
                val safeCtx = context ?: return@runCatching null
                val safeUri = contentUri ?: return@runCatching null
                safeCtx.contentResolver.openInputStream(safeUri)?.use { inp ->
                    BitmapFactory.decodeStream(inp, null, opts)
                }
            } ?: return@runCatching null
            try {
                analyzeBitmap(bmp, file.name)
            } finally {
                bmp.recycle()
            }
        }.getOrNull()
    }

    private fun parseContentUri(raw: String?): Uri? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (!trimmed.startsWith("content://", ignoreCase = true)) return null
        return runCatching { Uri.parse(trimmed) }.getOrNull()
    }

    fun analyzeBitmap(bitmap: Bitmap, fileName: String = ""): ReceiptDetectionResult {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) {
            return ReceiptDetectionResult(false, 0, "Too small")
        }

        val stepX = max(1, w / 96)
        val stepY = max(1, h / 96)

        var totalSamples = 0
        var paleSamples = 0
        var lowSatSamples = 0
        var textLikeRows = 0
        var checkedRows = 0

        for (y in 0 until h step stepY) {
            checkedRows++
            var transitions = 0
            var prevDark = false
            var hasPrev = false

            for (x in 0 until w step stepX) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val chroma = maxC - minC
                val luma = 0.299f * r + 0.587f * g + 0.114f * b

                totalSamples++
                if (luma >= 182f && chroma <= 42) {
                    paleSamples++
                }
                if (chroma <= 32) {
                    lowSatSamples++
                }

                val isDarkInk = luma < 125f
                if (hasPrev && isDarkInk != prevDark) {
                    transitions++
                }
                prevDark = isDarkInk
                hasPrev = true
            }
            if (transitions >= 4) {
                textLikeRows++
            }
        }

        if (totalSamples == 0 || checkedRows == 0) {
            return ReceiptDetectionResult(false, 0, "Empty image")
        }

        val paleRatio = paleSamples.toFloat() / totalSamples.toFloat()
        val lowSatRatio = lowSatSamples.toFloat() / totalSamples.toFloat()
        val textRowRatio = textLikeRows.toFloat() / checkedRows.toFloat()
        val isTallPage = h >= (w * 1.18f)
        val lowerName = fileName.lowercase()
        val hasDocName = docNameKeywords.any { it in lowerName }

        var score = 0
        if (paleRatio >= 0.45f) score += 32 else if (paleRatio >= 0.28f) score += 16
        if (lowSatRatio >= 0.65f) score += 24 else if (lowSatRatio >= 0.45f) score += 10
        if (textRowRatio >= 0.18f) score += 30 else if (textRowRatio >= 0.09f) score += 15
        if (isTallPage) score += 10
        if (hasDocName) score += 20

        val clamped = score.coerceIn(0, 100)
        val isReceiptOrDoc = clamped >= 55 && (textRowRatio >= 0.08f || hasDocName)

        val reason = when {
            hasDocName && paleRatio >= 0.3f -> "Receipt / document scan"
            paleRatio >= 0.45f && textRowRatio >= 0.15f -> "Text-dense white page scan"
            lowSatRatio >= 0.65f && textRowRatio >= 0.12f -> "Document or receipt capture"
            else -> "Standard photo"
        }

        return ReceiptDetectionResult(
            isReceiptOrDoc = isReceiptOrDoc,
            confidence = clamped,
            reason = reason
        )
    }
}
