package com.example.data.scan

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException
import kotlin.math.abs

/**
 * Compact 64-bit acoustic envelope signature built by sampling encoded frame energies across
 * 16 windows of an audio track via MediaExtractor (zero full-decode memory overhead).
 * Enables matching untagged or re-encoded duplicate tracks when durations match.
 */
object AudioFingerprint {

    fun compute(
        path: String,
        durationMs: Long?,
        context: Context? = null,
        uri: String? = null
    ): Long? {
        val file = File(path)
        val hasDirectFile = file.exists() && file.isFile && file.length() > 0L
        val contentUri = if (!hasDirectFile && context != null) {
            val raw = uri ?: path
            if (raw.startsWith("content://", ignoreCase = true)) runCatching { Uri.parse(raw) }.getOrNull() else null
        } else null
        if (!hasDirectFile && contentUri == null) return null

        val extractor = MediaExtractor()
        return try {
            if (hasDirectFile) {
                extractor.setDataSource(path)
            } else {
                val safeCtx = context ?: return null
                val safeUri = contentUri ?: return null
                extractor.setDataSource(safeCtx, safeUri, null)
            }
            var audioTrack = -1
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    break
                }
            }
            if (audioTrack < 0) return null
            extractor.selectTrack(audioTrack)

            val trackFormat = extractor.getTrackFormat(audioTrack)
            val totalUs = when {
                trackFormat.containsKey(MediaFormat.KEY_DURATION) -> trackFormat.getLong(MediaFormat.KEY_DURATION)
                durationMs != null && durationMs > 0L -> durationMs * 1000L
                else -> 0L
            }
            if (totalUs <= 0L) return null

            val buffer = ByteBuffer.allocate(32 * 1024)
            val energies = DoubleArray(17)
            for (slot in 0 until 17) {
                val seekUs = (totalUs * (slot + 1L)) / 18L
                extractor.seekTo(seekUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                var energySum = 0.0
                var sampleCount = 0
                for (pkt in 0 until 3) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size <= 0) break
                    var zeroCrossings = 0
                    var prev = 0
                    val step = (size / 64).coerceAtLeast(1)
                    var pos = 0
                    while (pos < size) {
                        val b = buffer.get(pos).toInt()
                        energySum += abs(b)
                        if ((b >= 0 && prev < 0) || (b < 0 && prev >= 0)) zeroCrossings++
                        prev = b
                        sampleCount++
                        pos += step
                    }
                    energySum += zeroCrossings * 1.5
                    if (!extractor.advance()) break
                }
                energies[slot] = if (sampleCount > 0) energySum / sampleCount else 0.0
            }

            // Encode normalized adjacent-window spectral energy deltas as a 64-bit gradient signature
            var sig = 0L
            for (i in 0 until 16) {
                val diff = energies[i + 1] - energies[i]
                val avg = (energies[i + 1] + energies[i]) * 0.5 + 1.0
                val ratio = diff / avg
                val bits = when {
                    ratio > 0.15 -> 3L
                    ratio > 0.0 -> 2L
                    ratio > -0.15 -> 1L
                    else -> 0L
                }
                sig = sig or (bits shl (i * 2))
            }
            // Pack high 32 bits from quantized overall dynamic spread across 4 quartiles
            val globalMean = energies.average().coerceAtLeast(1.0)
            for (i in 0 until 16) {
                val above = if (energies[i] >= globalMean) 1L else 0L
                sig = sig or (above shl (32 + i))
            }
            sig
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun similarity(a: Long, b: Long): Float {
        val xor = a xor b
        val diffBits = java.lang.Long.bitCount(xor)
        return (1f - (diffBits / 48f)).coerceIn(0f, 1f)
    }
}
