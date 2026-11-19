package com.example.data.vault

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import com.example.data.db.DuplicateDao
import com.example.data.db.ScannedFileDao
import com.example.data.db.VaultDao
import com.example.data.db.VaultItemEntity
import com.example.data.trash.FileOps
import com.example.domain.model.MediaCategory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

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

    val items: Flow<List<VaultItemEntity>> = vaultDao.itemsFlow()
    val totalBytes: Flow<Long> = vaultDao.totalBytes()
    val count: Flow<Int> = vaultDao.count()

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
            VaultImportResult.Failure(err.localizedMessage ?: "Encryption failed")
        }
    }

    suspend fun importFromUri(uri: Uri): VaultImportResult = withContext(io) {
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
            VaultImportResult.Failure(err.localizedMessage ?: "Import failed")
        }
    }

    suspend fun decryptToBytes(item: VaultItemEntity): ByteArray? = withContext(io) {
        val encFile = File(vaultDir, item.vaultFileName)
        if (!encFile.exists()) return@withContext null
        runCatching {
            ByteArrayOutputStream().use { baos ->
                encFile.inputStream().use { input ->
                    cryptoManager.decryptStream(input, baos)
                }
                baos.toByteArray()
            }
        }.getOrNull()
    }

    suspend fun decryptToTempFile(item: VaultItemEntity): File? = withContext(io) {
        val encFile = File(vaultDir, item.vaultFileName)
        if (!encFile.exists()) return@withContext null
        val ext = item.displayName.substringAfterLast('.', "bin")
        val tmp = File(previewCacheDir, "preview_${item.id}.$ext")
        return@withContext runCatching {
            encFile.inputStream().use { input ->
                tmp.outputStream().use { out ->
                    cryptoManager.decryptStream(input, out)
                }
            }
            tmp
        }.getOrElse {
            runCatching { tmp.delete() }
            null
        }
    }

    suspend fun restoreItem(item: VaultItemEntity): Result<String> = withContext(io) {
        val encFile = File(vaultDir, item.vaultFileName)
        if (!encFile.exists()) {
            vaultDao.deleteById(item.id)
            return@withContext Result.failure(IllegalStateException("Encrypted vault file missing"))
        }

        val target = resolveRestoreDestination(item)
        return@withContext runCatching {
            target.parentFile?.mkdirs()
            encFile.inputStream().use { input ->
                target.outputStream().use { out ->
                    cryptoManager.decryptStream(input, out)
                }
            }
            encFile.delete()
            vaultDao.deleteById(item.id)
            runCatching { fileOps.rescan(listOf(target.absolutePath)) }
            target.absolutePath
        }
    }

    suspend fun shredItem(item: VaultItemEntity): Boolean = withContext(io) {
        val encFile = File(vaultDir, item.vaultFileName)
        runCatching { encFile.delete() }
        vaultDao.deleteById(item.id)
        true
    }

    fun purgeTempPreviews() {
        runCatching {
            previewCacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun resolveRestoreDestination(item: VaultItemEntity): File {
        val orig = item.originalPath
        if (!orig.startsWith("content://")) {
            val origFile = File(orig)
            val parent = origFile.parentFile
            if (parent != null && (parent.exists() || parent.mkdirs()) && parent.canWrite()) {
                return uniqueFile(parent, item.displayName)
            }
        }
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val restoredFolder = File(downloads, "SafaiRestored").apply { mkdirs() }
        return uniqueFile(restoredFolder, item.displayName)
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            val nextName = if (ext.isNotEmpty()) "${base}_($idx).$ext" else "${base}_($idx)"
            candidate = File(dir, nextName)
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
}
