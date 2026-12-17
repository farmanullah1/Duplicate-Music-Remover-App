package com.example.data.scan

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.example.domain.model.MediaFile
import java.io.File
import kotlin.math.abs

data class VideoSimilarityMatch(
    val indexA: Int,
    val indexB: Int,
    val similarityScore: Float,
    val averageDistance: Float
)

/**
 * Computes compact 3-keyframe perceptual dHash signatures ("h1:h2:h3" at 15%, 50%, 85% duration)
 * to catch re-encoded, trimmed, or re-compressed video copies without reading every frame.
 */
object VideoSimilarityMatcher {

    fun computeSignature(
        path: String,
        durationMsHint: Long? = null,
        context: Context? = null,
        uri: String? = null
    ): String? {
        val file = File(path)
        val hasDirectFile = file.exists() && file.isFile && file.length() > 0L
        val contentUri = if (!hasDirectFile && context != null) {
            parseContentUri(uri) ?: parseContentUri(path)
        } else null
        if (!hasDirectFile && contentUri == null) return null

        val retriever = MediaMetadataRetriever()
        return try {
            if (hasDirectFile) {
                retriever.setDataSource(file.absolutePath)
            } else {
                val safeCtx = context ?: return null
                val safeUri = contentUri ?: return null
                retriever.setDataSource(safeCtx, safeUri)
            }
            val durationMs = durationMsHint?.takeIf { it > 0L }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: 0L
            if (durationMs < 1_000L) return null

            val fractions = doubleArrayOf(0.15, 0.50, 0.85)
            val hashes = ArrayList<Long>(3)
            for (fraction in fractions) {
                val timeUs = ((durationMs * fraction).toLong() * 1_000L).coerceAtLeast(0L)
                val bmp: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        96,
                        96
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (bmp == null) return null
                try {
                    hashes.add(PerceptualHash.dHashFromBitmap(bmp))
                } finally {
                    bmp.recycle()
                }
            }
            if (hashes.size != 3) null else formatSignature(hashes[0], hashes[1], hashes[2])
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun formatSignature(h1: Long, h2: Long, h3: Long): String =
        listOf(h1, h2, h3).joinToString(":") { java.lang.Long.toUnsignedString(it, 16) }

    fun parseSignature(sig: String?): LongArray? {
        if (sig.isNullOrBlank()) return null
        val parts = sig.split(':')
        if (parts.size != 3) return null
        return try {
            LongArray(3) { idx -> java.lang.Long.parseUnsignedLong(parts[idx], 16) }
        } catch (_: NumberFormatException) {
            null
        }
    }

    fun averageHammingDistance(sigA: LongArray, sigB: LongArray): Float {
        if (sigA.size != 3 || sigB.size != 3) return Float.MAX_VALUE
        var total = 0
        for (i in 0 until 3) {
            total += PerceptualHash.distance(sigA[i], sigB[i])
        }
        return total / 3.0f
    }

    /**
     * Finds near-duplicate video pairs by duration bucketing (+/- [maxDurationDiffMs]) and
     * 3-keyframe average Hamming distance (<= [maxAvgDistance]).
     */
    fun findSimilarVideoMatches(
        videos: List<MediaFile>,
        signatureResolver: (MediaFile) -> String? = { it.videoFrameHash },
        maxDurationDiffMs: Long = 2_000L,
        maxAvgDistance: Float = 10.0f
    ): List<VideoSimilarityMatch> {
        if (videos.size < 2) return emptyList()
        data class ParsedVideo(
            val originalIndex: Int,
            val file: MediaFile,
            val sig: LongArray,
            val durationMs: Long
        )

        val candidates = videos.mapIndexedNotNull { idx, file ->
            val dur = file.durationMs ?: return@mapIndexedNotNull null
            if (dur < 1_000L) return@mapIndexedNotNull null
            val sig = parseSignature(signatureResolver(file)) ?: return@mapIndexedNotNull null
            ParsedVideo(idx, file, sig, dur)
        }.sortedBy { it.durationMs }

        if (candidates.size < 2) return emptyList()

        val matches = ArrayList<VideoSimilarityMatch>()
        for (i in candidates.indices) {
            val a = candidates[i]
            for (j in i + 1 until candidates.size) {
                val b = candidates[j]
                if (b.durationMs - a.durationMs > maxDurationDiffMs) break
                // Exact content duplicates are handled separately by SHA-256
                if (!a.file.fullHash.isNullOrBlank() && a.file.fullHash == b.file.fullHash) continue

                val avgDist = averageHammingDistance(a.sig, b.sig)
                if (avgDist <= maxAvgDistance) {
                    val simScore = (1.0f - (avgDist / 64.0f)).coerceIn(0.75f, 0.99f)
                    matches.add(
                        VideoSimilarityMatch(
                            indexA = a.originalIndex,
                            indexB = b.originalIndex,
                            similarityScore = simScore,
                            averageDistance = avgDist
                        )
                    )
                }
            }
        }
        return matches
    }

    private fun parseContentUri(raw: String?): Uri? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (!trimmed.startsWith("content://", ignoreCase = true)) return null
        return runCatching { Uri.parse(trimmed) }.getOrNull()
    }
}
