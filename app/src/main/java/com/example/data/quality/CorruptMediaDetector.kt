package com.example.data.quality

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

enum class CorruptReason(val label: String) {
    ZERO_BYTES("0-byte empty file"),
    CORRUPT_IMAGE("Unreadable or truncated image"),
    CORRUPT_MEDIA("Unplayable audio/video container"),
    TRUNCATED_ARCHIVE("Invalid or empty archive header")
}

data class CorruptMediaFinding(
    val file: MediaFile,
    val reason: CorruptReason
)

/**
 * Lightweight structural detector for zero-byte files, broken/truncated images,
 * invalid archives, and unplayable audio/video files. Runs purely locally with minimal I/O.
 */
object CorruptMediaDetector {

    fun inspectFile(file: MediaFile, context: Context? = null): CorruptMediaFinding? {
        val diskFile = File(file.path)
        val hasDirectFile = diskFile.exists() && diskFile.isFile
        val contentUri = if (!hasDirectFile && context != null) {
            parseContentUri(file.uri) ?: parseContentUri(file.path)
        } else null
        if (!hasDirectFile && contentUri == null) return null

        val len = if (hasDirectFile) {
            diskFile.length()
        } else {
            val safeCtx = context ?: return null
            val safeUri = contentUri ?: return null
            resolveContentLength(safeCtx, safeUri, file.sizeBytes) ?: return null
        }
        if (len == 0L) {
            return CorruptMediaFinding(file = file, reason = CorruptReason.ZERO_BYTES)
        }

        val openStream: () -> InputStream? = {
            if (hasDirectFile) {
                runCatching { FileInputStream(diskFile) }.getOrNull()
            } else if (context != null && contentUri != null) {
                runCatching { context.contentResolver.openInputStream(contentUri) }.getOrNull()
            } else {
                null
            }
        }

        return when (file.category) {
            MediaCategory.IMAGE -> {
                if (len < 64L || !canDecodeImageBounds(hasDirectFile, diskFile, context, contentUri, openStream)) {
                    CorruptMediaFinding(file = file, reason = CorruptReason.CORRUPT_IMAGE)
                } else {
                    null
                }
            }
            MediaCategory.AUDIO, MediaCategory.VIDEO -> {
                val invalidDimsOrDuration = (file.durationMs != null && file.durationMs <= 0L) &&
                    (file.category == MediaCategory.AUDIO || (file.width == null || file.width <= 0))
                if (len < 128L || (invalidDimsOrDuration && !canReadMediaContainer(hasDirectFile, diskFile, context, contentUri))) {
                    CorruptMediaFinding(file = file, reason = CorruptReason.CORRUPT_MEDIA)
                } else {
                    null
                }
            }
            MediaCategory.ARCHIVE -> {
                if (len < 22L || (file.extension.equals("zip", ignoreCase = true) && !hasZipMagic(openStream))) {
                    CorruptMediaFinding(file = file, reason = CorruptReason.TRUNCATED_ARCHIVE)
                } else {
                    null
                }
            }
            else -> null
        }
    }

    fun scanAll(files: List<MediaFile>, context: Context? = null): List<CorruptMediaFinding> {
        val findings = ArrayList<CorruptMediaFinding>()
        for (item in files) {
            inspectFile(item, context)?.let { findings.add(it) }
        }
        return findings
    }

    private fun resolveContentLength(context: Context, uri: Uri, fallbackSize: Long): Long? {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                val len = afd.length
                if (len >= 0L) len else fallbackSize.coerceAtLeast(0L)
            }
        }.getOrNull()
    }

    private fun canDecodeImageBounds(
        hasDirectFile: Boolean,
        file: File,
        context: Context?,
        contentUri: Uri?,
        openStream: () -> InputStream?
    ): Boolean {
        if (!hasPlausibleImageHeader(openStream)) return false
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (hasDirectFile) {
                BitmapFactory.decodeFile(file.absolutePath, opts)
            } else if (context != null && contentUri != null) {
                context.contentResolver.openInputStream(contentUri)?.use { inp ->
                    BitmapFactory.decodeStream(inp, null, opts)
                }
            }
            opts.outWidth > 0 && opts.outHeight > 0
        }.getOrDefault(false)
    }

    private fun hasPlausibleImageHeader(openStream: () -> InputStream?): Boolean {
        return runCatching {
            val stream = openStream() ?: return false
            stream.use { inp ->
                val hdr = ByteArray(16)
                val read = inp.read(hdr)
                if (read < 8) return false
                val isJpeg = hdr[0] == 0xFF.toByte() && hdr[1] == 0xD8.toByte()
                val isPng = hdr[0] == 0x89.toByte() && hdr[1] == 0x50.toByte() &&
                    hdr[2] == 0x4E.toByte() && hdr[3] == 0x47.toByte()
                val isGif = hdr[0] == 0x47.toByte() && hdr[1] == 0x49.toByte() &&
                    hdr[2] == 0x46.toByte() && hdr[3] == 0x38.toByte()
                val isBmp = hdr[0] == 0x42.toByte() && hdr[1] == 0x4D.toByte()
                val isWebp = read >= 12 &&
                    hdr[0] == 0x52.toByte() && hdr[1] == 0x49.toByte() &&
                    hdr[2] == 0x46.toByte() && hdr[3] == 0x46.toByte() &&
                    hdr[8] == 0x57.toByte() && hdr[9] == 0x45.toByte() &&
                    hdr[10] == 0x42.toByte() && hdr[11] == 0x50.toByte()
                val isIsoBmff = read >= 12 &&
                    hdr[4] == 0x66.toByte() && hdr[5] == 0x74.toByte() &&
                    hdr[6] == 0x79.toByte() && hdr[7] == 0x70.toByte()
                val isTiff = (hdr[0] == 0x49.toByte() && hdr[1] == 0x49.toByte() &&
                    hdr[2] == 0x2A.toByte() && hdr[3] == 0x00.toByte()) ||
                    (hdr[0] == 0x4D.toByte() && hdr[1] == 0x4D.toByte() &&
                        hdr[2] == 0x00.toByte() && hdr[3] == 0x2A.toByte())
                isJpeg || isPng || isGif || isBmp || isWebp || isIsoBmff || isTiff
            }
        }.getOrDefault(false)
    }

    private fun canReadMediaContainer(
        hasDirectFile: Boolean,
        file: File,
        context: Context?,
        contentUri: Uri?
    ): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            if (hasDirectFile) {
                retriever.setDataSource(file.absolutePath)
            } else {
                val safeCtx = context ?: return false
                val safeUri = contentUri ?: return false
                retriever.setDataSource(safeCtx, safeUri)
            }
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != null
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != null
            dur > 0L || hasAudio || hasVideo
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun hasZipMagic(openStream: () -> InputStream?): Boolean {
        return runCatching {
            val stream = openStream() ?: return false
            stream.use { inp ->
                val hdr = ByteArray(4)
                val read = inp.read(hdr)
                read >= 2 && hdr[0] == 0x50.toByte() && hdr[1] == 0x4B.toByte()
            }
        }.getOrDefault(false)
    }

    private fun parseContentUri(raw: String?): Uri? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (!trimmed.startsWith("content://", ignoreCase = true)) return null
        return runCatching { Uri.parse(trimmed) }.getOrNull()
    }
}
