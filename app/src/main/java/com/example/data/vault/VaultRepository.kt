package com.example.data.vault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.StorageAccess
import com.example.data.db.DuplicateDao
import com.example.data.db.ScannedFileDao
import com.example.data.db.VaultDao
import com.example.data.db.VaultItemEntity
import com.example.data.trash.FileOps
import com.example.domain.model.MediaCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext

sealed class VaultImportResult {
    data class Success(val item: VaultItemEntity, val sourceRemoved: Boolean) : VaultImportResult()
    data class Failure(val reason: String) : VaultImportResult()
}

class VaultRepository(
    private val context: Context,
    private val vaultDao: VaultDao,
    private val scannedFileDao: ScannedFileDao,
    private val duplicateDao: DuplicateDao,
    private val fileOps: FileOps,
    private val cryptoManager: VaultCryptoManager,
    private val io: CoroutineDispatcher
) {
    private val vaultDir: File
        get() = File(context.filesDir, "private_vault").apply { mkdirs() }

    private val previewCacheDir: File
        get() = File(context.cacheDir, "vault_preview_tmp").apply { mkdirs() }

    private val workspaceStore: VaultWorkspaceStore by lazy {
        VaultWorkspaceStore(File(vaultDir, "vault_workspace.enc"), cryptoManager)
    }

    val items: Flow<List<VaultItemEntity>> = vaultDao.itemsFlow()
    val totalBytes: Flow<Long> = vaultDao.totalBytes()
    val count: Flow<Int> = vaultDao.count()

    suspend fun loadWorkspace(): VaultWorkspaceData = withContext(io) {
        workspaceStore.load()
    }

    suspend fun saveWorkspace(data: VaultWorkspaceData): Boolean = withContext(io) {
        workspaceStore.save(data)
    }

    suspend fun removeItemFromWorkspace(itemId: Long) = withContext(io) {
        val current = workspaceStore.load()
        if (itemId in current.itemFolderMap) {
            workspaceStore.save(current.copy(itemFolderMap = current.itemFolderMap - itemId))
        }
    }

    suspend fun importFromPath(path: String, deleteOriginal: Boolean = true): VaultImportResult = withContext(io) {
        val src = File(path)
        if (!src.exists() || !src.isFile) {
            return@withContext VaultImportResult.Failure("File no longer exists on storage")
        }
        val vaultFileName = "${UUID.randomUUID()}.enc"
        val dest = File(vaultDir, vaultFileName)
        return@withContext runCatching {
            val size = src.inputStream().use { input ->
                dest.outputStream().use { out ->
                    cryptoManager.encryptStream(input, out)
                }
            }
            val ext = src.extension.lowercase()
            val category = inferCategory(ext, null)
            val entity = VaultItemEntity(
                displayName = src.name,
                originalPath = src.absolutePath,
                vaultFileName = vaultFileName,
                sizeBytes = size,
                category = category.name,
                mime = inferMime(ext),
                addedAt = System.currentTimeMillis()
            )
            val id = vaultDao.insert(entity)

            var sourceRemoved = false
            if (deleteOriginal) {
                sourceRemoved = runCatching { src.delete() }.getOrDefault(false)
                if (sourceRemoved) {
                    scannedFileDao.delete(path)
                    duplicateDao.removeMemberByPath(path)
                    runCatching { fileOps.rescan(listOf(path)) }
                }
            }
            VaultImportResult.Success(entity.copy(id = id), sourceRemoved)
        }.getOrElse { err ->
            runCatching { dest.delete() }
            if (err is CancellationException) throw err
            VaultImportResult.Failure(err.localizedMessage ?: "Encryption failed")
        }
    }

    suspend fun importFromUri(uri: Uri): VaultImportResult = withContext(io) {
        if (!uri.scheme.equals("content", ignoreCase = true)) {
            return@withContext VaultImportResult.Failure("Only content URIs can be imported")
        }
        val (displayName, sizeHint, mime) = resolveUriMeta(uri)
        val vaultFileName = "${UUID.randomUUID()}.enc"
        val dest = File(vaultDir, vaultFileName)
        return@withContext runCatching {
            val encryptedBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { out ->
                    cryptoManager.encryptStream(input, out)
                }
            } ?: return@withContext VaultImportResult.Failure("Unable to read selected file")

            val ext = displayName.substringAfterLast('.', "").lowercase()
            val category = inferCategory(ext, mime)
            val entity = VaultItemEntity(
                displayName = displayName,
                originalPath = uri.toString(),
                vaultFileName = vaultFileName,
                sizeBytes = if (encryptedBytes > 0) encryptedBytes else sizeHint,
                category = category.name,
                mime = mime ?: inferMime(ext),
                addedAt = System.currentTimeMillis()
            )
            val id = vaultDao.insert(entity)
            VaultImportResult.Success(entity.copy(id = id), sourceRemoved = false)
        }.getOrElse { err ->
            runCatching { dest.delete() }
            if (err is CancellationException) throw err
            VaultImportResult.Failure(err.localizedMessage ?: "Import failed")
        }
    }

    suspend fun decryptToBytes(
        item: VaultItemEntity,
        maxBytes: Long = DEFAULT_MAX_IN_MEMORY_BYTES
    ): ByteArray? = withContext(io) {
        val encFile = canonicalChildInside(vaultDir, item.vaultFileName) ?: return@withContext null
        if (!encFile.exists() || !encFile.isFile) return@withContext null
        if (maxBytes <= 0L || maxBytes > Int.MAX_VALUE) return@withContext null
        if (item.sizeBytes > maxBytes || encFile.length() > maxBytes + ENCRYPTION_OVERHEAD_MARGIN_BYTES) {
            return@withContext null
        }
        try {
            BoundedByteArrayOutputStream(maxBytes.toInt()).use { out ->
                encFile.inputStream().use { input ->
                    cryptoManager.decryptStream(input, out)
                }
                out.toByteArray()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    suspend fun decryptToTempFile(item: VaultItemEntity): File? = withContext(io) {
        val encFile = canonicalChildInside(vaultDir, item.vaultFileName) ?: return@withContext null
        if (!encFile.exists() || !encFile.isFile) return@withContext null
        val ext = sanitizeExtension(item.displayName.substringAfterLast('.', "bin"))
        val tmp = canonicalChildInside(previewCacheDir, "preview_${item.id}.$ext") ?: return@withContext null
        return@withContext try {
            encFile.inputStream().use { input ->
                tmp.outputStream().use { out ->
                    cryptoManager.decryptStream(input, out)
                }
            }
            tmp
        } catch (ce: CancellationException) {
            runCatching { tmp.delete() }
            throw ce
        } catch (_: Exception) {
            runCatching { tmp.delete() }
            null
        }
    }

    suspend fun restoreItem(item: VaultItemEntity): Result<String> = withContext(io) {
        val encFile = canonicalChildInside(vaultDir, item.vaultFileName)
            ?: return@withContext Result.failure(SecurityException("Invalid vault file reference"))
        if (!encFile.exists() || !encFile.isFile) {
            vaultDao.deleteById(item.id)
            return@withContext Result.failure(IllegalStateException("Encrypted vault file missing"))
        }

        val target = resolveRestoreDestination(item)
        var decryptCompleted = false
        return@withContext runCatching {
            target.parentFile?.mkdirs()
            encFile.inputStream().use { input ->
                target.outputStream().use { out ->
                    cryptoManager.decryptStream(input, out)
                }
            }
            decryptCompleted = true
            encFile.delete()
            vaultDao.deleteById(item.id)
            runCatching { fileOps.rescan(listOf(target.absolutePath)) }
            target.absolutePath
        }.onFailure { err ->
            if (!decryptCompleted) {
                runCatching { target.delete() }
            }
            if (err is CancellationException) throw err
        }
    }

    suspend fun shredItem(item: VaultItemEntity): Boolean = withContext(io) {
        val encFile = canonicalChildInside(vaultDir, item.vaultFileName) ?: return@withContext false
        runCatching { encFile.delete() }
        vaultDao.deleteById(item.id)
        removeItemFromWorkspace(item.id)
        true
    }

    fun purgeTempPreviews() {
        runCatching {
            previewCacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    suspend fun exportEncryptedArchive(destUri: Uri, passphrase: String): Result<Int> = withContext(io) {
        runCatching {
            val allItems = vaultDao.itemsFlow().firstOrNull().orEmpty()
            if (allItems.isEmpty()) error("Private Vault is empty")
            val outRaw = context.contentResolver.openOutputStream(destUri)
                ?: error("Cannot open destination file for export")

            var exported = 0
            outRaw.use { raw ->
                VaultPinCrypto.openPasswordEncryptingOutputStream(raw, passphrase).use { encOut ->
                    val dos = java.io.DataOutputStream(encOut)
                    val existing = allItems.mapNotNull { item ->
                        val f = canonicalChildInside(vaultDir, item.vaultFileName)
                        if (f != null && f.isFile) item to f else null
                    }
                    dos.writeInt(existing.size)
                    for ((item, encFile) in existing) {
                        coroutineContext.ensureActive()
                        val tmpPlain = File(previewCacheDir, "exp_${UUID.randomUUID()}")
                        try {
                            encFile.inputStream().use { inp ->
                                tmpPlain.outputStream().use { out ->
                                    cryptoManager.decryptStream(inp, out)
                                }
                            }
                            dos.writeUTF(item.displayName)
                            dos.writeUTF(item.category)
                            dos.writeUTF(item.mime.orEmpty())
                            dos.writeUTF(item.originalPath)
                            dos.writeLong(item.addedAt)
                            dos.writeLong(tmpPlain.length())
                            tmpPlain.inputStream().use { it.copyTo(dos, 32 * 1024) }
                            exported++
                        } finally {
                            runCatching { tmpPlain.delete() }
                        }
                    }
                    dos.flush()
                }
            }
            exported
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun importEncryptedArchive(srcUri: Uri, passphrase: String): Result<Int> = withContext(io) {
        runCatching {
            val inRaw = context.contentResolver.openInputStream(srcUri)
                ?: error("Cannot open vault archive file")
            val existingKeys = vaultDao.itemsFlow().firstOrNull().orEmpty()
                .map { it.displayName to it.originalPath }
                .toHashSet()
            var imported = 0
            inRaw.use { raw ->
                VaultPinCrypto.openPasswordDecryptingInputStream(raw, passphrase).use { decIn ->
                    val dis = java.io.DataInputStream(decIn)
                    val count = dis.readInt()
                    require(count in 0..5000) { "Invalid archive entry count" }
                    val copyBuf = ByteArray(32 * 1024)
                    repeat(count) {
                        coroutineContext.ensureActive()
                        val rawDisplayName = dis.readUTF()
                        val rawCategory = dis.readUTF()
                        val mime = dis.readUTF().ifBlank { null }?.take(120)
                        val rawOrigPath = dis.readUTF()
                        val addedAt = dis.readLong()
                        val plainLen = dis.readLong()
                        require(plainLen in 0L..MAX_ARCHIVE_ENTRY_BYTES) { "Corrupt or oversized entry length in archive" }

                        val displayName = sanitizeDisplayName(rawDisplayName, fallback = "vault_restored_item")
                        val origPath = sanitizeOriginalPath(rawOrigPath, displayName)
                        val safeCategory = runCatching { MediaCategory.valueOf(rawCategory.trim()) }
                            .getOrDefault(MediaCategory.OTHER).name

                        val isAlreadyInVault = (displayName to origPath) in existingKeys
                        val tmpPlain = File(previewCacheDir, "imp_${UUID.randomUUID()}")
                        val vaultFileName = "${UUID.randomUUID()}.enc"
                        val dest = File(vaultDir, vaultFileName)
                        try {
                            tmpPlain.outputStream().use { tmpOut ->
                                var remaining = plainLen
                                while (remaining > 0L) {
                                    coroutineContext.ensureActive()
                                    val toRead = minOf(remaining, copyBuf.size.toLong()).toInt()
                                    val read = dis.read(copyBuf, 0, toRead)
                                    if (read <= 0) error("Unexpected end of vault archive")
                                    if (!isAlreadyInVault) {
                                        tmpOut.write(copyBuf, 0, read)
                                    }
                                    remaining -= read
                                }
                            }
                            if (!isAlreadyInVault) {
                                val sizeBytes = tmpPlain.inputStream().use { inp ->
                                    dest.outputStream().use { out ->
                                        cryptoManager.encryptStream(inp, out)
                                    }
                                }
                                vaultDao.insert(
                                    VaultItemEntity(
                                        displayName = displayName,
                                        originalPath = origPath,
                                        vaultFileName = vaultFileName,
                                        sizeBytes = sizeBytes,
                                        category = safeCategory,
                                        mime = mime,
                                        addedAt = addedAt
                                    )
                                )
                                existingKeys.add(displayName to origPath)
                                imported++
                            }
                        } catch (t: Throwable) {
                            runCatching { dest.delete() }
                            throw t
                        } finally {
                            runCatching { tmpPlain.delete() }
                        }
                    }
                }
            }
            imported
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun resolveRestoreDestination(item: VaultItemEntity): File {
        val safeName = sanitizeDisplayName(item.displayName, fallback = "vault_restored_${item.id}")
        val orig = item.originalPath
        val containsTraversal = orig.contains('\u0000') || hasTraversalSegment(orig)
        val insideAppPrivate = runCatching {
            val origCan = File(orig).canonicalPath
            val filesCan = context.filesDir.canonicalPath
            val cacheCan = context.cacheDir.canonicalPath
            origCan == filesCan || origCan.startsWith(filesCan + File.separator) ||
                origCan == cacheCan || origCan.startsWith(cacheCan + File.separator)
        }.getOrDefault(false)

        if (!containsTraversal && !insideAppPrivate && !orig.startsWith("content://") && !orig.startsWith("imported://")) {
            val origFile = File(orig)
            val parent = origFile.parentFile
            if (parent != null && (parent.exists() || parent.mkdirs()) && parent.canWrite()) {
                return uniqueFile(parent, safeName)
            }
        }
        val downloads = StorageAccess.downloadsDirectory(context) ?: context.filesDir
        val restoredFolder = File(downloads, "SafaiRestored").apply { mkdirs() }
        return uniqueFile(restoredFolder, safeName)
    }

    private fun uniqueFile(dir: File, rawName: String): File {
        val name = sanitizeDisplayName(rawName, fallback = "vault_restored")
        var candidate = canonicalChildInside(dir, name) ?: File(dir, "vault_restored_${System.currentTimeMillis()}")
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val ext = sanitizeExtension(name.substringAfterLast('.', ""), fallback = "")
        var idx = 1
        while (candidate.exists()) {
            val nextName = if (ext.isNotEmpty()) "${base}_($idx).$ext" else "${base}_($idx)"
            candidate = canonicalChildInside(dir, nextName) ?: File(dir, "vault_restored_${idx}_${System.currentTimeMillis()}")
            idx++
        }
        return candidate
    }

    private fun resolveUriMeta(uri: Uri): Triple<String, Long, String?> {
        var name = "vault_item_${System.currentTimeMillis()}"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val mime = context.contentResolver.getType(uri)
        return Triple(name, size, mime)
    }

    private fun inferCategory(ext: String, mime: String?): MediaCategory = when {
        mime?.startsWith("image") == true || ext in setOf("jpg", "jpeg", "png", "webp", "heic", "gif") -> MediaCategory.IMAGE
        mime?.startsWith("video") == true || ext in setOf("mp4", "mkv", "mov", "webm", "avi") -> MediaCategory.VIDEO
        mime?.startsWith("audio") == true || ext in setOf("mp3", "flac", "wav", "m4a", "ogg", "aac") -> MediaCategory.AUDIO
        ext in setOf("pdf", "doc", "docx", "txt", "csv", "xls", "xlsx") -> MediaCategory.DOCUMENT
        else -> MediaCategory.OTHER
    }

    private fun inferMime(ext: String): String? = when (ext) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "mp4" -> "video/mp4"
        "mp3" -> "audio/mpeg"
        "pdf" -> "application/pdf"
        else -> null
    }

    private class BoundedByteArrayOutputStream(private val maxBytes: Int) : OutputStream() {
        private val buffer = ByteArrayOutputStream()
        private var written = 0

        override fun write(b: Int) {
            if (written + 1 > maxBytes) throw IOException("Decrypted vault payload exceeds limit")
            buffer.write(b)
            written++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len < 0 || off < 0 || off + len > b.size) throw IndexOutOfBoundsException()
            if (written.toLong() + len.toLong() > maxBytes.toLong()) {
                throw IOException("Decrypted vault payload exceeds limit")
            }
            buffer.write(b, off, len)
            written += len
        }

        fun toByteArray(): ByteArray = buffer.toByteArray()
    }

    companion object {
        const val DEFAULT_MAX_IN_MEMORY_BYTES = 24L * 1024L * 1024L
        private const val ENCRYPTION_OVERHEAD_MARGIN_BYTES = 64L * 1024L
        private const val MAX_ARCHIVE_ENTRY_BYTES = 512L * 1024L * 1024L

        fun decodeDownsampledBitmap(bytes: ByteArray, maxWidth: Int, maxHeight: Int): Bitmap? {
            if (bytes.isEmpty() || maxWidth <= 0 || maxHeight <= 0) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return null
            var sampleSize = 1
            while (rawW / (sampleSize * 2) >= maxWidth && rawH / (sampleSize * 2) >= maxHeight) {
                sampleSize *= 2
            }
            while (rawW / sampleSize > maxWidth * 2 || rawH / sampleSize > maxHeight * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }

        fun sanitizeDisplayName(rawName: String, fallback: String = "vault_item"): String {
            val normalized = rawName
                .replace('\u0000', '_')
                .replace('\\', '/')
                .substringAfterLast('/')
                .trim()
                .trimStart('.')
            val cleaned = buildString {
                for (ch in normalized) {
                    if (ch.code >= 32 && ch != '/' && ch != '\\' && ch != ':') {
                        append(ch)
                    } else {
                        append('_')
                    }
                }
            }.replace("..", "_").trim()
            return if (cleaned.isBlank() || cleaned == "." || cleaned == "..") fallback else cleaned.take(120)
        }

        fun sanitizeExtension(rawExt: String, fallback: String = "bin"): String {
            val cleaned = rawExt.lowercase().filter { it.isLetterOrDigit() }.take(8)
            return cleaned.ifEmpty { fallback }
        }

        fun hasTraversalSegment(path: String): Boolean {
            return path.replace('\\', '/').split('/').any { it == ".." }
        }

        fun sanitizeOriginalPath(rawOrigPath: String, safeDisplayName: String): String {
            val trimmed = rawOrigPath.replace('\u0000', '_').trim()
            if (trimmed.isBlank() || hasTraversalSegment(trimmed)) {
                return "imported://$safeDisplayName"
            }
            return trimmed
        }

        fun canonicalChildInside(baseDir: File, childFileName: String): File? {
            if (childFileName.isBlank() || hasTraversalSegment(childFileName) ||
                childFileName.contains('/') || childFileName.contains('\\') || childFileName.contains('\u0000')
            ) {
                return null
            }
            return runCatching {
                val baseCanonical = baseDir.canonicalFile
                val candidate = File(baseCanonical, childFileName).canonicalFile
                val prefix = baseCanonical.path + File.separator
                if (candidate.path.startsWith(prefix)) candidate else null
            }.getOrNull()
        }
    }
}
