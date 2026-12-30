package com.example.ui.analyzer

import androidx.annotation.StringRes
import com.example.R
import com.example.data.db.ScannedFileEntity
import java.util.Locale

enum class VoiceNoteFilter(@StringRes val labelRes: Int) {
    ALL(R.string.w23_analyzer_voice_all),
    SHORT_UNDER_5S(R.string.w23_analyzer_voice_short),
    OLDER_30D(R.string.w23_analyzer_voice_old),
    LARGE_5MB(R.string.w23_analyzer_voice_large)
}

data class HeavyVideoItem(
    val file: ScannedFileEntity,
    val mbPerMinute: Float,
    val estimatedSavingsBytes: Long
)

data class VoiceNoteItem(
    val file: ScannedFileEntity,
    val isShort: Boolean,
    val isOld: Boolean,
    val isLarge: Boolean,
    val sourceLabel: String
)

object MediaAnalyzerEngine {
    private const val BYTES_PER_MB = 1024.0 * 1024.0
    private const val DAY_MS = 86_400_000L
    private const val HEAVY_MB_PER_MIN = 80f
    private const val HEAVY_BITRATE_KBPS = 6_000
    private const val HEAVY_SIZE_BYTES = 100L * 1024L * 1024L
    private const val LARGE_VOICE_BYTES = 5L * 1024L * 1024L

    fun analyzeHeavyVideos(videos: List<ScannedFileEntity>): List<HeavyVideoItem> {
        return videos
            .mapNotNull { file ->
                val minutes = ((file.durationMs ?: 0L).coerceAtLeast(1_000L) / 60_000.0)
                val mbPerMin = ((file.sizeBytes / BYTES_PER_MB) / minutes).toFloat()
                val bitrate = file.bitrateKbps ?: 0
                val isHeavy = bitrate >= HEAVY_BITRATE_KBPS ||
                    (file.durationMs != null && mbPerMin >= HEAVY_MB_PER_MIN) ||
                    file.sizeBytes >= HEAVY_SIZE_BYTES
                if (!isHeavy) return@mapNotNull null

                val saveRatio = when {
                    bitrate >= 12_000 || mbPerMin >= 160f -> 0.62f
                    bitrate >= 6_000 || mbPerMin >= 80f -> 0.48f
                    else -> 0.35f
                }
                val estimatedSavings = (file.sizeBytes * saveRatio).toLong().coerceAtLeast(0L)
                HeavyVideoItem(
                    file = file,
                    mbPerMinute = mbPerMin.coerceAtMost(9999f),
                    estimatedSavingsBytes = estimatedSavings
                )
            }
            .sortedWith(compareByDescending<HeavyVideoItem> { it.estimatedSavingsBytes }.thenByDescending { it.mbPerMinute })
    }

    fun analyzeVoiceNotes(
        audioFiles: List<ScannedFileEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<VoiceNoteItem> {
        return audioFiles
            .mapNotNull { file ->
                val p = file.path.lowercase(Locale.US)
                val n = file.name.lowercase(Locale.US)
                val source = when {
                    p.contains("whatsapp voice") || p.contains("voice notes") || n.startsWith("ptt-") -> "WhatsApp"
                    p.contains("telegram audio") || p.contains("telegram/telegram audio") -> "Telegram"
                    p.contains("/recordings") || p.contains("voice recorder") || n.startsWith("rec_") || n.contains("voice") -> "Recordings"
                    else -> null
                } ?: return@mapNotNull null

                val durationMs = file.durationMs ?: -1L
                val isShort = durationMs in 1L..4_999L
                val isOld = ((nowMs - file.modifiedMs).coerceAtLeast(0L) / DAY_MS) >= 30L
                val isLarge = file.sizeBytes >= LARGE_VOICE_BYTES
                VoiceNoteItem(
                    file = file,
                    isShort = isShort,
                    isOld = isOld,
                    isLarge = isLarge,
                    sourceLabel = source
                )
            }
            .sortedByDescending { it.file.sizeBytes }
    }

    fun filterVoiceNotes(items: List<VoiceNoteItem>, filter: VoiceNoteFilter): List<VoiceNoteItem> =
        when (filter) {
            VoiceNoteFilter.ALL -> items
            VoiceNoteFilter.SHORT_UNDER_5S -> items.filter { it.isShort }
            VoiceNoteFilter.OLDER_30D -> items.filter { it.isOld }
            VoiceNoteFilter.LARGE_5MB -> items.filter { it.isLarge }
        }
}
