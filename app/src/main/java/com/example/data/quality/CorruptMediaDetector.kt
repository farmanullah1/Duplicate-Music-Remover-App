package com.example.data.quality

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.core.ProtectedPathMatcher
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

enum class CorruptReason(val label: String) {
    ZERO_BYTES("Zero-Byte File"),
    CORRUPT_IMAGE("Corrupt / Unreadable Image"),
    TRUNCATED_ARCHIVE("Truncated / Invalid Archive"),
    CORRUPT_MEDIA("Unplayable Media")
}

data class CorruptFinding(
    val file: MediaFile,
    val reason: CorruptReason,
    val detail: String
)

enum class CorruptIssueType {
    ZERO_BYTE,
    BAD_HEADER,
    BROKEN_IMAGE,
    TRUNCATED_STUB
}

data class CorruptMediaFinding(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val extension: String,
    val issueType: CorruptIssueType,
    val reason: String
)

/**
 * Strictly offline, read-only detector for zero-byte media, corrupt/mismatched file headers,
 * unreadable image dimensions, and leftover download stubs.
 */
object CorruptMediaDetector {
    private val mediaAndDocExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "gif",
        "mp4", "mkv", "mov", "avi",
        "mp3", "m4a", "wav", "flac", "ogg",
        "pdf", "zip", "apk", "docx", "xlsx"
    )
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif")
    private val archiveExtensions = setOf("zip", "apk", "docx", "xlsx")
    private val stubExtensions = setOf("part", "crdownload", "tmp")
    private val protectedMarkerNames = setOf(".nomedia", ".keep")

    /**
     * Legacy / MediaFile inspection overload used by ScanUseCase and PhotoAuditViewModel.
     * Supports both file paths and content:// URIs safely when context is provided.
     */
    fun inspectFile(media: MediaFile, context: Context? = null): CorruptFinding? {
        val path = media.path
        val uriStr = media.uri ?: if (path.startsWith("content://")) path else null
        val diskFile = if (!path.startsWith("content://")) File(path) else null
        val diskExists = diskFile != null && diskFile.exists() && diskFile.isFile

        if (!diskExists && (uriStr == null || context == null)) {
            return null
        }

        val actualSize = if (diskExists) diskFile.length() else media.sizeBytes
        val ext = media.extension.ifEmpty {
            media.name.substringAfterLast('.', "")
        }.lowercase()

        if (actualSize == 0L) {
            return CorruptFinding(
                file = media,
                reason = CorruptReason.ZERO_BYTES,
                detail = "0-byte empty file"
            )
        }

        val header = readHeader(diskFile.takeIf { diskExists }, uriStr, context, 16) ?: return null

        if (media.category == MediaCategory.IMAGE || ext in imageExtensions) {
            val validHeader = if (ext in imageExtensions) hasValidHeader(ext, header) else true
            if (!validHeader) {
                return CorruptFinding(
                    file = media,
                    reason = CorruptReason.CORRUPT_IMAGE,
                    detail = "Invalid .$ext header signature"
                )
            }
            val readable = try {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (diskExists) {
                    BitmapFactory.decodeFile(diskFile.absolutePath, opts)
                } else if (uriStr != null && context != null) {
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
                opts.outWidth > 0 && opts.outHeight > 0
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            }
            if (!readable) {
                return CorruptFinding(
                    file = media,
                    reason = CorruptReason.CORRUPT_IMAGE,
                    detail = "Unreadable image dimensions"
                )
            }
            return null
        }

        if (media.category == MediaCategory.ARCHIVE || ext in archiveExtensions) {
            if (!hasValidHeader(ext.ifEmpty { "zip" }, header)) {
                return CorruptFinding(
                    file = media,
                    reason = CorruptReason.TRUNCATED_ARCHIVE,
                    detail = "Invalid or truncated archive signature"
                )
            }
            return null
        }

        if (media.category == MediaCategory.AUDIO || media.category == MediaCategory.VIDEO) {
            if (actualSize < 256L && (media.durationMs ?: 0L) <= 0L) {
                return CorruptFinding(
                    file = media,
                    reason = CorruptReason.CORRUPT_MEDIA,
                    detail = "Undersized unplayable media file"
                )
            }
            if (!hasValidHeader(ext, header)) {
                return CorruptFinding(
                    file = media,
                    reason = CorruptReason.CORRUPT_MEDIA,
                    detail = "Invalid .$ext header signature"
                )
            }
        }

        return null
    }

    suspend fun scanDirectories(
        roots: List<File>,
        protectedFolders: Set<String> = emptySet(),
        maxFilesToInspect: Int = 5_000,
        maxDepth: Int = 6,
        onProgress: ((inspected: Int, found: Int) -> Unit)? = null
    ): List<CorruptMediaFinding> {
        val findings = mutableListOf<CorruptMediaFinding>()
        val seenPaths = HashSet<String>()
        var inspected = 0

        suspend fun walk(dir: File, depth: Int) {
            currentCoroutineContext().ensureActive()
            if (depth > maxDepth || inspected >= maxFilesToInspect) return
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return
            if (dir.name.startsWith(".")) return
            val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            if (ProtectedPathMatcher.isProtected(canonical, protectedFolders)) return

            val children = dir.listFiles() ?: return
            for (child in children) {
                currentCoroutineContext().ensureActive()
                if (inspected >= maxFilesToInspect) break
                val childPath = child.absolutePath
                if (child.isDirectory) {
                    if (child.name.startsWith(".") || child.name.equals("Android", ignoreCase = true)) continue
                    val childCanon = runCatching { child.canonicalPath }.getOrDefault(childPath)
                    if (childCanon != childPath) continue // skip symlinks
                    walk(child, depth + 1)
                } else if (child.isFile) {
                    if (!seenPaths.add(childPath)) continue
                    if (ProtectedPathMatcher.isProtected(childPath, protectedFolders)) continue
                    inspected++
                    val finding = inspectFile(child, checkBitmapBounds = true)
                    if (finding != null) {
                        findings.add(finding)
                    }
                    if (inspected % 100 == 0) {
                        onProgress?.invoke(inspected, findings.size)
                    }
                }
            }
        }

        for (root in roots) {
            walk(root, 0)
        }
        onProgress?.invoke(inspected, findings.size)
        return findings.sortedWith(
            compareBy<CorruptMediaFinding> { it.issueType.ordinal }
                .thenByDescending { it.sizeBytes }
        )
    }

    /**
     * Inspects a single file read-only. Returns null when the file appears healthy or irrelevant.
     */
    fun inspectFile(file: File, checkBitmapBounds: Boolean = true): CorruptMediaFinding? {
        if (!file.exists() || !file.isFile) return null
        val name = file.name
        if (name.lowercase() in protectedMarkerNames) return null
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return null
        val size = file.length()
        val modified = file.lastModified()

        if (ext in stubExtensions) {
            return CorruptMediaFinding(
                path = file.absolutePath,
                name = name,
                sizeBytes = size,
                modifiedMs = modified,
                extension = ext,
                issueType = CorruptIssueType.TRUNCATED_STUB,
                reason = "Incomplete .$ext download stub"
            )
        }

        if (ext !in mediaAndDocExtensions) return null

        if (size == 0L) {
            return CorruptMediaFinding(
                path = file.absolutePath,
                name = name,
                sizeBytes = 0L,
                modifiedMs = modified,
                extension = ext,
                issueType = CorruptIssueType.ZERO_BYTE,
                reason = "Zero-byte empty .$ext file"
            )
        }

        val header = readHeader(file, 16) ?: return null
        if (!hasValidHeader(ext, header)) {
            return CorruptMediaFinding(
                path = file.absolutePath,
                name = name,
                sizeBytes = size,
                modifiedMs = modified,
                extension = ext,
                issueType = CorruptIssueType.BAD_HEADER,
                reason = "Invalid or truncated .$ext header signature"
            )
        }

        if (checkBitmapBounds && ext in imageExtensions) {
            val readable = try {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                opts.outWidth > 0 && opts.outHeight > 0
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            }
            if (!readable) {
                return CorruptMediaFinding(
                    path = file.absolutePath,
                    name = name,
                    sizeBytes = size,
                    modifiedMs = modified,
                    extension = ext,
                    issueType = CorruptIssueType.BROKEN_IMAGE,
                    reason = "Unreadable image dimensions (corrupt stream)"
                )
            }
        }
        return null
    }

    internal fun hasValidHeader(ext: String, header: ByteArray): Boolean {
        fun u(idx: Int): Int = if (idx < header.size) header[idx].toInt() and 0xFF else -1
        fun ascii(offset: Int, value: String): Boolean {
            if (offset + value.length > header.size) return false
            for (i in value.indices) {
                if (header[offset + i].toInt().toChar() != value[i]) return false
            }
            return true
        }
        return when (ext.lowercase()) {
            "jpg", "jpeg" -> header.size >= 3 && u(0) == 0xFF && u(1) == 0xD8 && u(2) == 0xFF
            "png" -> header.size >= 8 &&
                u(0) == 0x89 && u(1) == 0x50 && u(2) == 0x4E && u(3) == 0x47 &&
                u(4) == 0x0D && u(5) == 0x0A && u(6) == 0x1A && u(7) == 0x0A
            "gif" -> header.size >= 6 && (ascii(0, "GIF87a") || ascii(0, "GIF89a"))
            "webp" -> header.size >= 12 && ascii(0, "RIFF") && ascii(8, "WEBP")
            "pdf" -> header.size >= 5 && ascii(0, "%PDF-")
            "zip", "apk", "docx", "xlsx" -> header.size >= 4 &&
                u(0) == 0x50 && u(1) == 0x4B &&
                (u(2) == 0x03 || u(2) == 0x05 || u(2) == 0x07)
            "wav" -> header.size >= 12 && ascii(0, "RIFF") && ascii(8, "WAVE")
            "flac" -> header.size >= 4 && ascii(0, "fLaC")
            "ogg" -> header.size >= 4 && ascii(0, "OggS")
            "mp4", "m4a", "mov" -> header.size >= 12 && ascii(4, "ftyp")
            else -> true // don't false-positive on loosely framed formats (mp3/mkv/avi)
        }
    }

    private fun readHeader(file: File, maxBytes: Int): ByteArray? = runCatching {
        file.inputStream().use { input ->
            val buf = ByteArray(maxBytes)
            val read = input.read(buf)
            if (read <= 0) ByteArray(0) else buf.copyOf(read)
        }
    }.getOrNull()

    private fun readHeader(
        diskFile: File?,
        uriStr: String?,
        context: Context?,
        maxBytes: Int
    ): ByteArray? = runCatching {
        val stream = when {
            diskFile != null -> diskFile.inputStream()
            uriStr != null && context != null -> context.contentResolver.openInputStream(Uri.parse(uriStr))
            else -> null
        } ?: return null
        stream.use { input ->
            val buf = ByteArray(maxBytes)
            val read = input.read(buf)
            if (read <= 0) ByteArray(0) else buf.copyOf(read)
        }
    }.getOrNull()
}
