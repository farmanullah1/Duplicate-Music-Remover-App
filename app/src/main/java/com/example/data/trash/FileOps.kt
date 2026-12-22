package com.example.data.trash

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import com.example.core.StorageVolumeStats
import com.example.domain.model.MediaFile
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

class FileOps(private val ctx: Context) {
    val trashDir: File get() = File(ctx.filesDir, "recycle_bin").apply { mkdirs() }

    fun openStream(f: MediaFile): InputStream {
        if (f.uri != null) {
            try {
                val stream = ctx.contentResolver.openInputStream(Uri.parse(f.uri))
                if (stream != null) return stream
            } catch (e: Exception) {
                android.util.Log.w("FileOps", "ContentResolver openInputStream failed for ${f.uri}; falling back to direct path", e)
            }
        }
        return FileInputStream(f.path)
    }

    fun createDeleteRequest(uris: List<Uri>): android.content.IntentSender? =
        ScopedDeleteCoordinator.buildDeleteIntentSender(ctx, uris)

    fun freeBytes(): Long = StorageVolumeStats.availableBytes(ctx, defaultFreeBytes = 0L)

    fun totalBytes(): Long = StorageVolumeStats.readExternalOrFallback(
        fallbackDir = ctx.filesDir,
        defaultTotalBytes = 1L,
        defaultFreeBytes = 0L
    ).totalBytes.coerceAtLeast(1L)

    /** Tell the system gallery/music apps about added/removed files. */
    fun rescan(paths: List<String>) {
        val validPaths = paths.filter { it.isNotBlank() }
        if (validPaths.isNotEmpty()) {
            try {
                MediaScannerConnection.scanFile(ctx, validPaths.toTypedArray(), null, null)
            } catch (e: Exception) {
                android.util.Log.w("FileOps", "MediaScannerConnection.scanFile failed", e)
            }
        }
    }
}
