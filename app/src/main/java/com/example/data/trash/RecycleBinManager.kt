package com.example.data.trash

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import com.example.core.IoDispatcher
import com.example.core.StorageAccess
import com.example.data.db.RecycleBinDao
import com.example.data.db.RecycleBinEntity
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class RestoreConflictPolicy {
    KEEP_BOTH_RENAME,
    SKIP,
    OVERWRITE,
    FAIL_ON_CONFLICT
}

sealed interface TrashOutcome {
    data class Ok(val entity: RecycleBinEntity) : TrashOutcome
    data class Fail(val path: String, val reason: String) : TrashOutcome
}

data class RestoreResult(
    val restored: Int,
    val failed: Int,
    val skippedConflicts: Int = 0,
    val renamedConflicts: Int = 0,
    val conflictPaths: List<String> = emptyList()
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
    private val io: CoroutineDispatcher
) {

    suspend fun moveToTrash(file: MediaFile): TrashOutcome = withContext(io) {
        val src = File(file.path)
        if (file.uri == null && !src.exists()) {
            return@withContext TrashOutcome.Fail(file.path, "File no longer exists")
        }
        if (fileOps.trashDir.usableSpace < file.sizeBytes + 64L * 1024 * 1024) {
            return@withContext TrashOutcome.Fail(file.path, "Not enough free space for the Recycle Bin")
        }

        val safeName = file.name.replace('/', '_').replace('\\', '_').replace(':', '_').ifBlank { "file" }
        val dest = File(fileOps.trashDir, "${UUID.randomUUID()}__${safeName}")
        try {
            fileOps.openStream(file).use { i ->
                dest.outputStream().use { o ->
                    i.copyTo(o, 64 * 1024)
                }
            }

            if (dest.length() != file.sizeBytes) {
                dest.delete()
                return@withContext TrashOutcome.Fail(file.path, "Copy verification failed")
            }

            var deleted = false
            if (file.uri != null) {
                try {
                    val count = ctx.contentResolver.delete(Uri.parse(file.uri), null, null)
                    deleted = count > 0
                } catch (e: Exception) {
                    android.util.Log.w("RecycleBinManager", "ContentResolver delete failed for ${file.uri}", e)
                }
            }
            if (!deleted && src.exists()) {
                deleted = src.delete()
            }

            if (!deleted && file.uri == null) {
                dest.delete()
                return@withContext TrashOutcome.Fail(file.path, "Could not delete original file")
            }

            val e = RecycleBinEntity(
                originalPath = file.path,
                trashPath = dest.absolutePath,
                name = file.name,
                sizeBytes = file.sizeBytes,
                category = file.category.name,
                mime = file.mime,
                deletedAt = System.currentTimeMillis()
            )
            val id = dao.insert(e)
            TrashOutcome.Ok(e.copy(id = id))
        } catch (t: Throwable) {
            dest.delete()
            TrashOutcome.Fail(file.path, t.message ?: "Unknown error")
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
        val conflictPaths = mutableListOf<String>()
        val rescans = mutableListOf<String>()

        for (item in items) {
            val trashFile = File(item.trashPath)
            if (!trashFile.exists() || !trashFile.isFile) {
                failed++
                continue
            }

            val desiredTarget = File(item.originalPath)
            val hasConflict = desiredTarget.exists()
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

            val parent = targetFile.parentFile ?: StorageAccess.primaryExternalRoot(ctx) ?: ctx.filesDir
            if (!parent.exists() && !parent.mkdirs()) {
                failed++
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
            conflictPaths = conflictPaths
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
            try {
                val f = File(item.trashPath)
                val removed = if (f.exists()) f.delete() else true
                if (removed) {
                    purgedCount++
                    purgedBytes += item.sizeBytes.coerceAtLeast(0L)
                    purgedIds.add(item.id)
                    if (purgedNames.size < 4) purgedNames.add(item.name)
                } else {
                    failedCount++
                }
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
                    val src = File(item.trashPath)
                    if (!src.exists() || !src.isFile) continue

                    val uniqueName = deduplicateZipEntryName(item.name.ifBlank { "file_${item.id}" }, usedNames)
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

    private fun resolveRestoreDestination(item: RecycleBinEntity): File {
        val target = File(item.originalPath)
        if (!target.exists()) return target

        val dir = target.parentFile ?: StorageAccess.primaryExternalRoot(ctx) ?: ctx.filesDir
        val nameWithoutExt = item.name.substringBeforeLast('.')
        val ext = item.name.substringAfterLast('.', "")
        val dotExt = if (ext.isNotEmpty()) ".$ext" else ""

        var counter = 1
        var candidate = File(dir, "${nameWithoutExt}_restored$dotExt")
        while (candidate.exists()) {
            candidate = File(dir, "${nameWithoutExt}_restored_$counter$dotExt")
            counter++
        }
        return candidate
    }
}
