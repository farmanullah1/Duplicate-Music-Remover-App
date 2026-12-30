package com.example.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    /**
     * Global display preference synced from [com.example.data.settings.AppSettings.useBinaryByteUnits].
     * Kept as a volatile flag so existing call sites update instantaneously when the user toggles units.
     */
    @Volatile
    var useBinaryUnits: Boolean = false

    fun formatBytes(b: Long, binary: Boolean = useBinaryUnits): String {
        val step = if (binary) 1024.0 else 1000.0
        val units = if (binary) arrayOf("KiB", "MiB", "GiB", "TiB") else arrayOf("KB", "MB", "GB", "TB")
        if (b < step.toLong()) return "$b B"
        var v = b.toDouble()
        var i = -1
        do {
            v /= step
            i++
        } while (v >= step && i < units.lastIndex)
        val pattern = if (v >= 100) "%.0f %s" else if (v >= 10) "%.1f %s" else "%.2f %s"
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

    fun formatDate(timeMs: Long): String {
        if (timeMs <= 0) return "Unknown date"
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return sdf.format(Date(timeMs))
    }

    fun formatCount(value: Int): String =
        java.text.NumberFormat.getIntegerInstance(Locale.getDefault()).format(value)
}
