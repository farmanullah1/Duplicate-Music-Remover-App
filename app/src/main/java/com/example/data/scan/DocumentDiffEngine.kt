package com.example.data.scan

import android.content.Context
import com.example.domain.model.MediaFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt

enum class DiffLineKind {
    UNCHANGED,
    ADDED,
    REMOVED
}

data class DiffLine(
    val kind: DiffLineKind,
    val lineNumberA: Int?,
    val lineNumberB: Int?,
    val text: String
)

data class DocumentDiffResult(
    val lines: List<DiffLine>,
    val addedCount: Int,
    val removedCount: Int,
    val unchangedCount: Int,
    val similarityPercent: Int,
    val truncated: Boolean,
    val isPdfExtracted: Boolean,
    val hasReadableText: Boolean
) {
    val hasDifferences: Boolean
        get() = addedCount > 0 || removedCount > 0

    companion object {
        fun unavailable(isPdfExtracted: Boolean = false): DocumentDiffResult = DocumentDiffResult(
            lines = emptyList(),
            addedCount = 0,
            removedCount = 0,
            unchangedCount = 0,
            similarityPercent = 0,
            truncated = false,
            isPdfExtracted = isPdfExtracted,
            hasReadableText = false
        )
    }
}

/**
 * Bounded, strictly offline line-level diff engine for comparing duplicate or similar documents.
 * Caps each document at [DEFAULT_MAX_LINES] lines so the LCS dynamic programming table stays
 * small (~200 KB) and fast on low-end devices.
 */
object DocumentDiffEngine {

    const val DEFAULT_MAX_LINES = 220
    private const val PDF_SEGMENT_TARGET_CHARS = 72

    fun diffTexts(
        textA: String,
        textB: String,
        isPdfExtracted: Boolean = false,
        maxLines: Int = DEFAULT_MAX_LINES
    ): DocumentDiffResult {
        val safeMax = maxLines.coerceIn(10, 400)
        val rawLinesA = splitForDiff(textA, isPdfExtracted)
        val rawLinesB = splitForDiff(textB, isPdfExtracted)
        val truncated = rawLinesA.size > safeMax || rawLinesB.size > safeMax
        val linesA = if (rawLinesA.size > safeMax) rawLinesA.subList(0, safeMax) else rawLinesA
        val linesB = if (rawLinesB.size > safeMax) rawLinesB.subList(0, safeMax) else rawLinesB

        val n = linesA.size
        val m = linesB.size

        if (n == 0 && m == 0) {
            return DocumentDiffResult(
                lines = emptyList(),
                addedCount = 0,
                removedCount = 0,
                unchangedCount = 0,
                similarityPercent = 100,
                truncated = truncated,
                isPdfExtracted = isPdfExtracted,
                hasReadableText = true
            )
        }

        // Bottom-up LCS length table: dp[i][j] = LCS length of linesA[i..n) and linesB[j..m)
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            val row = dp[i]
            val nextRow = dp[i + 1]
            val a = linesA[i]
            for (j in m - 1 downTo 0) {
                row[j] = if (a == linesB[j]) {
                    nextRow[j + 1] + 1
                } else {
                    max(nextRow[j], row[j + 1])
                }
            }
        }

        val result = ArrayList<DiffLine>(n + m)
        var i = 0
        var j = 0
        var added = 0
        var removed = 0
        var unchanged = 0

        while (i < n && j < m) {
            if (linesA[i] == linesB[j]) {
                result.add(DiffLine(DiffLineKind.UNCHANGED, i + 1, j + 1, linesA[i]))
                unchanged++
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                result.add(DiffLine(DiffLineKind.REMOVED, i + 1, null, linesA[i]))
                removed++
                i++
            } else {
                result.add(DiffLine(DiffLineKind.ADDED, null, j + 1, linesB[j]))
                added++
                j++
            }
        }
        while (i < n) {
            result.add(DiffLine(DiffLineKind.REMOVED, i + 1, null, linesA[i]))
            removed++
            i++
        }
        while (j < m) {
            result.add(DiffLine(DiffLineKind.ADDED, null, j + 1, linesB[j]))
            added++
            j++
        }

        val total = n + m
        val similarity = if (total == 0) {
            100
        } else {
            ((2.0 * unchanged) / total * 100.0).roundToInt().coerceIn(0, 100)
        }

        return DocumentDiffResult(
            lines = result,
            addedCount = added,
            removedCount = removed,
            unchangedCount = unchanged,
            similarityPercent = similarity,
            truncated = truncated,
            isPdfExtracted = isPdfExtracted,
            hasReadableText = true
        )
    }

    suspend fun compareFiles(
        context: Context?,
        fileA: MediaFile,
        fileB: MediaFile,
        maxLines: Int = DEFAULT_MAX_LINES
    ): DocumentDiffResult = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val extA = fileA.extension.lowercase(Locale.ROOT)
        val extB = fileB.extension.lowercase(Locale.ROOT)
        val isPdf = extA == "pdf" || extB == "pdf"

        if (!DocumentSimilarity.isSupportedExtension(extA) || !DocumentSimilarity.isSupportedExtension(extB)) {
            return@withContext DocumentDiffResult.unavailable(isPdfExtracted = isPdf)
        }

        val textA = DocumentSimilarity.readReadableText(
            path = fileA.path,
            ext = extA,
            context = context,
            uri = fileA.uri,
            minBytes = 0
        )
        coroutineContext.ensureActive()
        val textB = DocumentSimilarity.readReadableText(
            path = fileB.path,
            ext = extB,
            context = context,
            uri = fileB.uri,
            minBytes = 0
        )
        coroutineContext.ensureActive()

        if (textA == null || textB == null) {
            return@withContext DocumentDiffResult.unavailable(isPdfExtracted = isPdf)
        }
        // Reject obvious binary payloads masquerading as text extensions
        if (!isPdf && (looksBinary(textA) || looksBinary(textB))) {
            return@withContext DocumentDiffResult.unavailable(isPdfExtracted = false)
        }

        diffTexts(
            textA = textA,
            textB = textB,
            isPdfExtracted = isPdf,
            maxLines = maxLines
        )
    }

    private fun looksBinary(text: String): Boolean {
        val sampleLen = minOf(text.length, 1024)
        if (sampleLen == 0) return false
        var nulOrControl = 0
        for (idx in 0 until sampleLen) {
            val ch = text[idx]
            if (ch == '\u0000' || (ch.code < 9 && ch.code != 0) || ch.code in 14..31) {
                nulOrControl++
            }
        }
        return nulOrControl * 10 > sampleLen
    }

    private fun splitForDiff(raw: String, isPdfExtracted: Boolean): List<String> {
        val normalized = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (normalized.isEmpty()) return emptyList()

        val rawLines = normalized.split('\n')
        val out = if (isPdfExtracted && rawLines.size <= 3 && normalized.length > PDF_SEGMENT_TARGET_CHARS) {
            segmentPdfText(normalized)
        } else {
            rawLines
        }

        // Trim only trailing completely-empty EOF lines so diff noise stays low
        var end = out.size
        while (end > 0 && out[end - 1].isBlank()) {
            end--
        }
        return if (end == out.size) out else out.subList(0, end)
    }

    private fun segmentPdfText(raw: String): List<String> {
        val collapsed = raw.replace(Regex("\\s+"), " ").trim()
        if (collapsed.isEmpty()) return emptyList()
        val words = collapsed.split(' ')
        val segments = ArrayList<String>()
        val current = StringBuilder()
        for (w in words) {
            if (current.isNotEmpty() && current.length + 1 + w.length > PDF_SEGMENT_TARGET_CHARS) {
                segments.add(current.toString())
                current.setLength(0)
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(w)
            if (w.endsWith('.') || w.endsWith('!') || w.endsWith('?')) {
                if (current.length >= 28) {
                    segments.add(current.toString())
                    current.setLength(0)
                }
            }
        }
        if (current.isNotEmpty()) {
            segments.add(current.toString())
        }
        return segments
    }
}
