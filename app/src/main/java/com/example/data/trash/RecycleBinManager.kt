package com.example.data.trash

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.core.SafTreeWalker
import com.example.core.StorageAccess
import com.example.data.db.RecycleBinDao
import com.example.data.db.RecycleBinEntity
import com.example.data.vault.VaultRepository
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

enum class RestoreConflictPolicy {
    KEEP_BOTH_RENAME,
    SKIP,
    OVERWRITE,
    FAIL_ON_CONFLICT
}

sealed interface TrashOutcome {
    data class Ok(val entity: RecycleBinEntity) : TrashOutcome
    data class RequiresUserConsent(
        val path: String,
        val name: String,
        val targetUri: Uri,
        val stagedFile: File,
        val pendingEntity: RecycleBinEntity,
        val intentSender: IntentSender?
    ) : TrashOutcome
    data class Fail(val path: String, val reason: String) : TrashOutcome
}

data class RestoreResult(
    val restored: Int,
    val failed: Int,
    val skippedConflicts: Int = 0,
    val renamedConflicts: Int = 0,
    val conflictPaths: List<String> = emptyList(),
    val restoredToFallback: Int = 0
)

data class PurgeResult(
    val purgedCount: Int,
    val purgedBytes: Long,
    val failedCount: Int,
    val purgedIds: List<Long>,
    val purgedNames: List<String>
)

class RecycleBinManager(
    private val ctx: Context,
    private val dao: RecycleBinDao,
    private val fileOps: FileOps,
    private val io: CoroutineDispatcher,
    private val scopedDeletePrompter: ScopedDeletePrompter? = null
) {

    suspend fun moveToTrash(
        file: MediaFile,
        deferScopedConsent: Boolean = false
    ): TrashOutcome = withContext(io) {
        coroutineContext.ensureActive()
        val isContentSource = file.uri != null || file.path.startsWith("content://")
        val src = File(file.path)
        if (!isContentSource && !src.exists()) {
            return@withContext TrashOutcome.Fail(file.path, "File no longer exists")
        }
        if (fileOps.trashDir.usableSpace < file.sizeBytes + 64L * 1024 * 1024) {
            return@withContext TrashOutcome.Fail(file.path, "Not enough free space for the Recycle Bin")
        }

        val safeName = VaultRepository.sanitizeDisplayName(file.name, fallback = "file")
        val dest = File(fileOps.trashDir, "${UUID.randomUUID()}__${safeName}")
        try {
            fileOps.openStream(file).use { i ->
                dest.outputStream().use { o ->
                    i.copyTo(o, 64 * 1024)
                }
            }

            val copiedBytes = dest.length()
            if (file.sizeBytes > 0L && copiedBytes != file.sizeBytes) {
                dest.delete()
                return@withContext TrashOutcome.Fail(file.path, "Copy verification failed")
            }
            val effectiveSizeBytes = if (file.sizeBytes > 0L) file.sizeBytes else copiedBytes

            val targetUri = if (isContentSource) Uri.parse(file.uri ?: file.path) else null
            val isSafUri = targetUri != null && SafTreeWalker.isSafDocumentUri(ctx, targetUri)
            var deleted = false
            var recoverableSender: IntentSender? = null

            if (targetUri != null) {
                if (isSafUri) {
                    deleted = SafTreeWalker.deleteSafDocument(ctx, targetUri)
                } else {
                    try {
                        val count = ctx.contentResolver.delete(targetUri, null, null)
                        deleted = count > 0
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (se: SecurityException) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && se is RecoverableSecurityException) {
                            recoverableSender = se.userAction.actionIntent.intentSender
                        }
                        android.util.Log.w("RecycleBinManager", "ContentResolver delete requires consent for $targetUri", se)
                    } catch (e: Exception) {
                        android.util.Log.w("RecycleBinManager", "ContentResolver delete failed for $targetUri", e)
                    }
                }
            }
            if (!deleted && !isSafUri && !file.path.startsWith("content://") && src.exists()) {
                deleted = runCatching { src.delete() }.getOrDefault(false)
            }

            val pendingEntity = RecycleBinEntity(
                originalPath = file.path,
                trashPath = dest.absolutePath,
                name = file.name,
                sizeBytes = effectiveSizeBytes,
                category = file.category.name,
                mime = file.mime,
                deletedAt = System.currentTimeMillis()
            )

            if (!deleted) {
                if (!isSafUri && targetUri != null && targetUri.scheme == "content") {
                    val sender = ScopedDeleteCoordinator.buildDeleteIntentSender(
                        context = ctx,
                        uris = listOf(targetUri),
                        recoverableSender = recoverableSender
                    )
                    if (deferScopedConsent) {
                        return@withContext TrashOutcome.RequiresUserConsent(
                            path = file.path,
                            name = file.name,
                            targetUri = targetUri,
                            stagedFile = dest,
                            pendingEntity = pendingEntity,
                            intentSender = sender
                        )
                    }
                    if (sender != null && scopedDeletePrompter != null) {
                        val granted = scopedDeletePrompter.requestDeleteConsent(sender, listOf(targetUri))
                        if (granted) {
                            val id = dao.insert(pendingEntity)
                            return@withContext TrashOutcome.Ok(pendingEntity.copy(id = id))
                        }
                        dest.delete()
                        return@withContext TrashOutcome.Fail(file.path, "System delete confirmation was cancelled")
                    }
                }
                dest.delete()
                return@withContext TrashOutcome.Fail(
                    file.path,
                    if (isSafUri) "Folder permission does not allow deleting this file" else "Could not delete original file"
                )
            }

            val id = dao.insert(pendingEntity)
            TrashOutcome.Ok(pendingEntity.copy(id = id))
        } catch (ce: CancellationException) {
            runCatching { dest.delete() }
            throw ce
        } catch (t: Throwable) {
            runCatching { dest.delete() }
            TrashOutcome.Fail(file.path, t.message ?: "Unknown error")
        }
    }

    suspend fun commitStaged(staged: TrashOutcome.RequiresUserConsent): RecycleBinEntity = withContext(io) {
        val id = dao.insert(staged.pendingEntity)
        staged.pendingEntity.copy(id = id)
    }

    suspend fun discardStaged(staged: TrashOutcome.RequiresUserConsent) = withContext(io) {
        val stagedFile = canonicalInsideTrashDir(staged.stagedFile.path) ?: return@withContext
        if (stagedFile.exists()) {
            runCatching { stagedFile.delete() }
                .onFailure { android.util.Log.w("RecycleBinManager", "Failed to delete discarded staged copy ${stagedFile.name}", it) }
        }
    }

    suspend fun restore(
        ids: List<Long>,
        conflictPolicy: RestoreConflictPolicy = RestoreConflictPolicy.KEEP_BOTH_RENAME
    ): RestoreResult = withContext(io) {
        if (ids.isEmpty()) return@withContext RestoreResult(0, 0)
        val items = ids.chunked(500).flatMap { dao.byIds(it) }
        var restored = 0
        var failed = 0
        var skippedConflicts = 0
        var renamedConflicts = 0
        var restoredToFallback = 0
        val conflictPaths = mutableListOf<String>()
        val rescans = mutableListOf<String>()

        for (item in items) {
            coroutineContext.ensureActive()
            val trashFile = canonicalInsideTrashDir(item.trashPath)
            if (trashFile == null || !trashFile.exists() || !trashFile.isFile || item.originalPath.contains('\u0000')) {
                failed++
                continue
            }

            val desiredTarget = File(item.originalPath)
            val hasConflict = !item.originalPath.startsWith("content://") && desiredTarget.exists()
            if (hasConflict) {
                conflictPaths.add(item.originalPath)
                when (conflictPolicy) {
                    RestoreConflictPolicy.SKIP -> {
                        skippedConflicts++
                        continue
                    }
                    RestoreConflictPolicy.FAIL_ON_CONFLICT -> {
                        failed++
                        continue
                    }
                    RestoreConflictPolicy.KEEP_BOTH_RENAME -> Unit
                    RestoreConflictPolicy.OVERWRITE -> Unit
                }
            }

            val targetFile = when {
                !hasConflict -> desiredTarget
                conflictPolicy == RestoreConflictPolicy.OVERWRITE -> desiredTarget
                else -> {
                    renamedConflicts++
                    resolveRestoreDestination(item)
                }
            }

            val parent = if (item.originalPath.startsWith("content://")) {
                null
            } else {
                targetFile.parentFile ?: StorageAccess.primaryExternalRoot(ctx) ?: ctx.filesDir
            }
            val canWriteDirect = parent != null && (parent.exists() || parent.mkdirs()) && parent.canWrite()
            if (!canWriteDirect) {
                if (restoreViaSafGrant(trashFile, item)) {
                    trashFile.delete()
                    dao.delete(listOf(item.id))
                    restored++
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && restoreViaMediaStore(trashFile, item)) {
                    trashFile.delete()
                    dao.delete(listOf(item.id))
                    restored++
                    restoredToFallback++
                } else {
                    failed++
                }
                continue
            }

            val stagingFile = File(parent, ".safai_restore_${UUID.randomUUID()}.tmp")
            try {
                FileInputStream(trashFile).use { input ->
                    stagingFile.outputStream().use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }

                val expectedBytes = trashFile.length()
                val byteSizeOk = stagingFile.length() == expectedBytes &&
                    (item.sizeBytes <= 0L || stagingFile.length() == item.sizeBytes)
                val checksumOk = if (byteSizeOk) filesCrcMatch(trashFile, stagingFile) else false

                if (!byteSizeOk || !checksumOk) {
                    stagingFile.delete()
                    failed++
                    continue
                }

                if (hasConflict && conflictPolicy == RestoreConflictPolicy.OVERWRITE) {
                    val backupExisting = File(parent, ".safai_overwrite_bak_${UUID.randomUUID()}.tmp")
                    if (!targetFile.renameTo(backupExisting)) {
                        stagingFile.delete()
                        failed++
                        continue
                    }
                    if (!stagingFile.renameTo(targetFile)) {
                        backupExisting.renameTo(targetFile)
                        stagingFile.delete()
                        failed++
                        continue
                    }
                    backupExisting.delete()
                } else {
                    if (!stagingFile.renameTo(targetFile)) {
                        stagingFile.copyTo(targetFile, overwrite = false)
                        stagingFile.delete()
                        if (targetFile.length() != expectedBytes) {
                            targetFile.delete()
                            failed++
                            continue
                        }
                    }
                }

                trashFile.delete()
                dao.delete(listOf(item.id))
                rescans.add(targetFile.absolutePath)
                restored++
            } catch (ce: CancellationException) {
                stagingFile.delete()
                throw ce
            } catch (e: Exception) {
                stagingFile.delete()
                android.util.Log.w("RecycleBinManager", "Failed to restore trashed file ${item.name}", e)
                failed++
            }
        }

        if (rescans.isNotEmpty()) {
            fileOps.rescan(rescans)
        }
        RestoreResult(
            restored = restored,
            failed = failed,
            skippedConflicts = skippedConflicts,
            renamedConflicts = renamedConflicts,
            conflictPaths = conflictPaths,
            restoredToFallback = restoredToFallback
        )
    }

    private fun filesCrcMatch(a: File, b: File): Boolean {
        if (a.length() != b.length()) return false
        val crcA = java.util.zip.CRC32()
        val crcB = java.util.zip.CRC32()
        val buf = ByteArray(64 * 1024)
        FileInputStream(a).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                crcA.update(buf, 0, read)
            }
        }
        FileInputStream(b).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                crcB.update(buf, 0, read)
            }
        }
        return crcA.value == crcB.value
    }

    suspend fun purgeDetailed(ids: List<Long>? = null): PurgeResult = withContext(io) {
        val items = if (ids == null) {
            dao.all()
        } else if (ids.isEmpty()) {
            emptyList()
        } else {
            ids.chunked(500).flatMap { dao.byIds(it) }
        }
        if (items.isEmpty()) {
            return@withContext PurgeResult(0, 0L, 0, emptyList(), emptyList())
        }
        var purgedCount = 0
        var purgedBytes = 0L
        var failedCount = 0
        val purgedIds = mutableListOf<Long>()
        val purgedNames = mutableListOf<String>()

        for (item in items) {
            coroutineContext.ensureActive()
            try {
                val f = canonicalInsideTrashDir(item.trashPath)
                if (f == null) {
                    failedCount++
                    android.util.Log.w("RecycleBinManager", "Refused to purge path outside Recycle Bin for id=${item.id}")
                    continue
                }
                val removed = if (f.exists()) f.delete() else true
                if (removed) {
                    purgedCount++
                    purgedBytes += item.sizeBytes.coerceAtLeast(0L)
                    purgedIds.add(item.id)
                    if (purgedNames.size < 4) purgedNames.add(item.name)
                } else {
                    failedCount++
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                failedCount++
                android.util.Log.w("RecycleBinManager", "Failed to purge trashed file ${item.trashPath}", e)
            }
        }
        if (purgedIds.isNotEmpty()) {
            purgedIds.chunked(500).forEach { dao.delete(it) }
        }
        PurgeResult(
            purgedCount = purgedCount,
            purgedBytes = purgedBytes,
            failedCount = failedCount,
            purgedIds = purgedIds,
            purgedNames = purgedNames
        )
    }

    suspend fun purge(ids: List<Long>): Int = purgeDetailed(ids).purgedCount

    suspend fun purgeOlderThan(days: Int): Int = withContext(io) {
        val cutoff = System.currentTimeMillis() - (days.toLong() * 86_400_000L)
        val stale = dao.stale(cutoff)
        purgeDetailed(stale.map { it.id }).purgedCount
    }

    suspend fun emptyTrash(): Int = purgeDetailed(null).purgedCount

    suspend fun autoPurge(days: Int): Int = purgeOlderThan(days)
    suspend fun deletePermanently(ids: List<Long>): Int = purge(ids)
    suspend fun emptyBin(): Int = emptyTrash()

    suspend fun exportToZip(destUri: Uri, ids: List<Long>? = null): Pair<Int, Long> = withContext(io) {
        val items = if (ids.isNullOrEmpty()) dao.all() else ids.chunked(500).flatMap { dao.byIds(it) }
        if (items.isEmpty()) return@withContext (0 to 0L)

        var exportedCount = 0
        var exportedBytes = 0L
        val usedNames = mutableSetOf<String>()

        ctx.contentResolver.openOutputStream(destUri)?.use { outStream ->
            ZipOutputStream(outStream).use { zos ->
                for (item in items) {
                    coroutineContext.ensureActive()
                    val src = canonicalInsideTrashDir(item.trashPath)
                    if (src == null || !src.exists() || !src.isFile) continue

                    val safeEntry = VaultRepository.sanitizeDisplayName(item.name, fallback = "file_${item.id}")
                    val uniqueName = deduplicateZipEntryName(safeEntry, usedNames)
                    usedNames.add(uniqueName)

                    zos.putNextEntry(ZipEntry(uniqueName))
                    FileInputStream(src).use { input ->
                        input.copyTo(zos, 64 * 1024)
                    }
                    zos.closeEntry()

                    exportedCount++
                    exportedBytes += src.length()
                }
            }
        }
        exportedCount to exportedBytes
    }

    private fun deduplicateZipEntryName(original: String, usedNames: Set<String>): String {
        if (original !in usedNames) return original
        val base = original.substringBeforeLast('.', original)
        val ext = original.substringAfterLast('.', "")
        val dotExt = if (ext.isNotEmpty() && original.contains('.')) ".$ext" else ""
        var index = 1
        var candidate = "$base ($index)$dotExt"
        while (candidate in usedNames) {
            index++
            candidate = "$base ($index)$dotExt"
        }
        return candidate
    }

    private fun canonicalInsideTrashDir(rawPath: String): File? {
        if (rawPath.isBlank() || rawPath.contains('\u0000')) return null
        return runCatching {
            val baseCanonical = fileOps.trashDir.canonicalFile
            val candidate = File(rawPath).canonicalFile
            val prefix = baseCanonical.path + File.separator
            if (candidate.path.startsWith(prefix)) candidate else null
        }.getOrNull()
    }

    private fun resolveRestoreDestination(item: RecycleBinEntity): File {
        val target = File(item.originalPath)
        if (!target.exists()) return target

        val dir = target.parentFile ?: StorageAccess.primaryExternalRoot(ctx) ?: ctx.filesDir
        val safeName = VaultRepository.sanitizeDisplayName(item.name, fallback = "file_${item.id}")
        val nameWithoutExt = safeName.substringBeforeLast('.')
        val ext = safeName.substringAfterLast('.', "")
        val dotExt = if (ext.isNotEmpty() && safeName.contains('.')) ".$ext" else ""

        var counter = 1
        var candidate = File(dir, "${nameWithoutExt}_restored$dotExt")
        while (candidate.exists()) {
            candidate = File(dir, "${nameWithoutExt}_restored_$counter$dotExt")
            counter++
        }
        return candidate
    }

    private fun restoreViaSafGrant(trashFile: File, item: RecycleBinEntity): Boolean {
        if (item.originalPath.startsWith("content://")) return false
        val grants = StorageAccess.persistedSafGrants(ctx)
        val grant = SafTreeWalker.findDeepestWritableGrant(item.originalPath, grants) ?: return false
        val createdUri = SafTreeWalker.createFileInGrant(
            context = ctx,
            grant = grant,
            originalLogicalPath = item.originalPath,
            displayName = item.name,
            mimeType = item.mime
        ) ?: return false
        return try {
            val outStream = ctx.contentResolver.openOutputStream(createdUri)
            if (outStream == null) {
                SafTreeWalker.deleteSafDocument(ctx, createdUri)
                return false
            }
            var copied = 0L
            outStream.use { out ->
                FileInputStream(trashFile).use { input ->
                    copied = input.copyTo(out, 64 * 1024)
                }
            }
            if (copied != trashFile.length()) {
                SafTreeWalker.deleteSafDocument(ctx, createdUri)
                return false
            }
            true
        } catch (e: Exception) {
            android.util.Log.w("RecycleBinManager", "SAF restore failed for ${item.name}", e)
            SafTreeWalker.deleteSafDocument(ctx, createdUri)
            false
        }
    }

    private fun restoreViaMediaStore(trashFile: File, item: RecycleBinEntity): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val collection: Uri
        val defaultRelativeDir: String
        when (item.category) {
            MediaCategory.IMAGE.name -> {
                collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                defaultRelativeDir = "${Environment.DIRECTORY_PICTURES}/SafaiRestored"
            }
            MediaCategory.VIDEO.name -> {
                collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                defaultRelativeDir = "${Environment.DIRECTORY_MOVIES}/SafaiRestored"
            }
            MediaCategory.AUDIO.name -> {
                collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                defaultRelativeDir = "${Environment.DIRECTORY_MUSIC}/SafaiRestored"
            }
            else -> {
                collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                defaultRelativeDir = "${Environment.DIRECTORY_DOWNLOADS}/SafaiRestored"
            }
        }
        val values = ContentValues().apply {
            val safeDisplay = VaultRepository.sanitizeDisplayName(item.name, fallback = "restored_${item.id}")
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeDisplay)
            item.mime?.let { put(MediaStore.MediaColumns.MIME_TYPE, it) }
            put(MediaStore.MediaColumns.RELATIVE_PATH, defaultRelativeDir)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val inserted = runCatching { ctx.contentResolver.insert(collection, values) }.getOrNull() ?: return false
        return try {
            var copied = 0L
            val outStream = ctx.contentResolver.openOutputStream(inserted)
            if (outStream == null) {
                runCatching { ctx.contentResolver.delete(inserted, null, null) }
                return false
            }
            outStream.use { out ->
                FileInputStream(trashFile).use { input ->
                    copied = input.copyTo(out, 64 * 1024)
                }
            }
            if (copied != trashFile.length()) {
                runCatching { ctx.contentResolver.delete(inserted, null, null) }
                return false
            }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            ctx.contentResolver.update(inserted, done, null, null)
            true
        } catch (e: Exception) {
            android.util.Log.w("RecycleBinManager", "MediaStore restore failed for ${item.name}", e)
            runCatching { ctx.contentResolver.delete(inserted, null, null) }
            false
        }
    }
}
