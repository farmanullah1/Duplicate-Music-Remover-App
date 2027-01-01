package com.example.core

import com.example.data.settings.DateFormatPreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    /**
     * Global display preferences synced from [com.example.data.settings.AppSettings].
     */
    @Volatile
    var useBinaryUnits: Boolean = false

    @Volatile
    var byteDecimals: Int? = null

    @Volatile
    var dateFormatPreset: DateFormatPreset = DateFormatPreset.DMY

    fun formatBytes(
        b: Long,
        binary: Boolean = useBinaryUnits,
        decimals: Int? = byteDecimals
    ): String {
        val step = if (binary) 1024.0 else 1000.0
        val units = if (binary) arrayOf("KiB", "MiB", "GiB", "TiB") else arrayOf("KB", "MB", "GB", "TB")
        if (b < step.toLong()) return "$b B"
        var v = b.toDouble()
        var i = -1
        do {
            v /= step
            i++
        } while (v >= step && i < units.lastIndex)
        val pattern = when (decimals?.coerceIn(0, 2)) {
            0 -> "%.0f %s"
            1 -> "%.1f %s"
            2 -> "%.2f %s"
            else -> if (v >= 100) "%.0f %s" else if (v >= 10) "%.1f %s" else "%.2f %s"
        }
        return String.format(Locale.US, pattern, v, units[i])
    }

    fun formatDuration(durationMs: Long): String {
        val totalSecs = (durationMs / 1000).coerceAtLeast(0)
        val minutes = totalSecs / 60
        val seconds = totalSecs % 60
        val hours = minutes / 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes % 60, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatDate(
        timeMs: Long,
        preset: DateFormatPreset = dateFormatPreset,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        if (timeMs <= 0) return "Unknown date"
        if (preset == DateFormatPreset.RELATIVE) {
            val diffMs = (nowMs - timeMs).coerceAtLeast(0L)
            val mins = diffMs / 60_000L
            val hours = diffMs / 3_600_000L
            val days = diffMs / 86_400_000L
            return when {
                mins < 1 -> "Just now"
                mins < 60 -> "${mins}m ago"
                hours < 24 -> "${hours}h ago"
                days == 1L -> "Yesterday"
                days < 30 -> "${days}d ago"
                else -> SimpleDateFormat(preset.pattern, Locale.getDefault()).format(Date(timeMs))
            }
        }
        val sdf = SimpleDateFormat(preset.pattern, Locale.getDefault())
        return sdf.format(Date(timeMs))
    }

    fun formatCount(value: Int): String =
        java.text.NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)
}
