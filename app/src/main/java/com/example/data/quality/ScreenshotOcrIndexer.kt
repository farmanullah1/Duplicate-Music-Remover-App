package com.example.data.quality

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.data.db.ScreenshotOcrDao
import com.example.data.db.ScreenshotOcrEntity
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrIndexProgress(
    val indexedNow: Int,
    val totalPending: Int,
    val totalIndexedInDb: Int
)

/**
 * Purely offline on-device OCR indexer powered by ML Kit Text Recognition.
 * Extracts text from screenshots and receipt/document photos for instant keyword search.
 */
class ScreenshotOcrIndexer(
    private val screenshotOcrDao: ScreenshotOcrDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val diagnostics: DiagnosticsLogger? = null
) {

    suspend fun indexCandidates(
        candidates: List<Pair<String, Long>>,
        maxPerBatch: Int = 60,
        onProgress: (OcrIndexProgress) -> Unit = {}
    ): Int = withContext(ioDispatcher) {
        if (candidates.isEmpty()) return@withContext 0
        val alreadyIndexed = runCatching { screenshotOcrDao.indexedPaths().toHashSet() }.getOrDefault(emptySet())
        val pending = candidates
            .filter { (path, _) -> path !in alreadyIndexed && File(path).exists() }
            .take(maxPerBatch)

        if (pending.isEmpty()) {
            onProgress(OcrIndexProgress(0, 0, alreadyIndexed.size))
            return@withContext 0
        }

        val recognizer = runCatching {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        }.onFailure { err ->
            diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "ML Kit OCR client unavailable", err.localizedMessage)
        }.getOrNull() ?: return@withContext 0

        val toSave = ArrayList<ScreenshotOcrEntity>(pending.size)
        try {
            pending.forEachIndexed { idx, (path, modMs) ->
                currentCoroutineContext().ensureActive()
                val file = File(path)
                val extracted = extractTextFromPath(recognizer, file)
                val tags = classifyExtractedTags(file.name, extracted)
                toSave.add(
                    ScreenshotOcrEntity(
                        path = path,
                        fileName = file.name,
                        extractedText = extracted.take(2400),
                        detectedTagsCsv = tags.joinToString(","),
                        fileModifiedMs = modMs,
                        indexedAt = System.currentTimeMillis()
                    )
                )
                onProgress(
                    OcrIndexProgress(
                        indexedNow = idx + 1,
                        totalPending = pending.size,
                        totalIndexedInDb = alreadyIndexed.size + toSave.size
                    )
                )
            }
            if (toSave.isNotEmpty()) {
                screenshotOcrDao.upsertAll(toSave)
            }
        } finally {
            runCatching { recognizer.close() }
        }
        toSave.size
    }

    private suspend fun extractTextFromPath(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        file: File
    ): String {
        val bitmap = decodeScaledBitmap(file, maxEdgePx = 1280) ?: return ""
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(image).awaitResult()
            result.text
                .replace('\n', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
        } catch (e: Exception) {
            diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "OCR failed for ${file.name}", e.localizedMessage)
            ""
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeScaledBitmap(file: File, maxEdgePx: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxDim <= 0) return null
            var sample = 1
            while (maxDim / sample > maxEdgePx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
        addOnCanceledListener {
            cont.cancel()
        }
    }

    companion object {
        private val OTP_REGEX = Regex("\\b(otp|verification code|one-time|passcode|pin|2fa)\\b|\\b\\d{4,8}\\b", RegexOption.IGNORE_CASE)
        private val RECEIPT_REGEX = Regex("\\b(total|subtotal|invoice|receipt|tax|gst|vat|paid|amount due|order #|bill)\\b", RegexOption.IGNORE_CASE)
        private val TICKET_REGEX = Regex("\\b(boarding|gate|seat|flight|ticket|pnr|itinerary|booking)\\b", RegexOption.IGNORE_CASE)
        private val WIFI_REGEX = Regex("\\b(wi-fi|wifi|ssid|password|network key|wpa2)\\b", RegexOption.IGNORE_CASE)
        private val ERROR_REGEX = Regex("\\b(exception|crash|stacktrace|error code|failed|nullpointer|timeout)\\b", RegexOption.IGNORE_CASE)

        fun classifyExtractedTags(fileName: String, extractedText: String): List<String> {
            val combined = "$fileName $extractedText".lowercase(Locale.US)
            val tags = mutableListOf<String>()
            if (OTP_REGEX.containsMatchIn(extractedText)) tags.add("OTP")
            if (RECEIPT_REGEX.containsMatchIn(combined)) tags.add("Receipt")
            if (TICKET_REGEX.containsMatchIn(combined)) tags.add("Ticket")
            if (WIFI_REGEX.containsMatchIn(extractedText)) tags.add("Wi-Fi")
            if (ERROR_REGEX.containsMatchIn(extractedText)) tags.add("Error Log")
            if (fileName.contains("Screenshot", ignoreCase = true)) tags.add("Screenshot")
            return tags.distinct()
        }
    }
}
