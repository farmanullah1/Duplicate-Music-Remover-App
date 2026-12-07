package com.example.core

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

data class StorageVolumeSnapshot(
    val totalBytes: Long,
    val freeBytes: Long
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
}

object StorageVolumeStats {
    /**
     * Queries external storage capacity safely without throwing on unmounted, emulated,
     * or restricted volumes. Falls back to [fallbackDir] or internal data storage.
     */
    fun readExternalOrFallback(
        fallbackDir: File? = null,
        defaultTotalBytes: Long = 0L,
        defaultFreeBytes: Long = 0L
    ): StorageVolumeSnapshot {
        val candidates = buildList {
            runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let { add(it) }
            fallbackDir?.let { add(it) }
            runCatching { Environment.getDataDirectory() }.getOrNull()?.let { add(it) }
        }
        for (dir in candidates) {
            val snap = runCatching {
                if (!dir.exists()) return@runCatching null
                val statFs = StatFs(dir.absolutePath)
                val total = statFs.totalBytes.coerceAtLeast(0L)
                val avail = statFs.availableBytes
                    .coerceAtLeast(0L)
                    .coerceAtMost(if (total > 0L) total else Long.MAX_VALUE)
                if (total > 0L) {
                    StorageVolumeSnapshot(totalBytes = total, freeBytes = avail)
                } else {
                    null
                }
            }.getOrNull()
            if (snap != null) return snap
        }
        return StorageVolumeSnapshot(
            totalBytes = defaultTotalBytes,
            freeBytes = defaultFreeBytes
        )
    }

    fun availableBytes(
        context: Context? = null,
        defaultFreeBytes: Long = 0L
    ): Long = readExternalOrFallback(
        fallbackDir = context?.filesDir,
        defaultTotalBytes = 0L,
        defaultFreeBytes = defaultFreeBytes
    ).freeBytes
}
