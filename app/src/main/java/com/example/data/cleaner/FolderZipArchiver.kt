package com.example.data.cleaner

import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.data.repository.CleanupHistoryRepository
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ZipArchivePreview(
    val fileCount: Int,
    val originalBytes: Long,
    val estimatedCompressedBytes: Long,
    val estimatedSavingsBytes: Long
)

data class ZipArchiveResult(
    val archiveFile: File?,
    val archivedCount: Int,
    val originalBytes: Long,
    val archiveBytes: Long,
    val netSavedBytes: Long,
    val trashIds: List<Long>,
    val failures: List<String>
) {
    val error: String? get() = failures.firstOrNull()
}

/**
 * Compresses stale Downloads or folder contents into a portable .zip archive and optionally
 * moves original source files to the 30-day Recycle Bin with instant undo support.
 */
class FolderZipArchiver(
    private val trashUseCase: TrashUseCase? = null,
    private val cleanupHistoryRepository: CleanupHistoryRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun estimateSavings(files: List<MediaFile>): ZipArchivePreview {
        var totalOriginal = 0L
        var estimatedCompressed = 0L
        for (file in files) {
            totalOriginal += file.sizeBytes
            val ratio = when (file.category) {
                MediaCategory.DOCUMENT, MediaCategory.OTHER -> 0.42
                MediaCategory.APK, MediaCategory.ARCHIVE -> 0.94
                MediaCategory.AUDIO -> 0.96
                MediaCategory.IMAGE, MediaCategory.VIDEO -> 0.92
            }
            estimatedCompressed += (file.sizeBytes * ratio).toLong()
        }
        return ZipArchivePreview(
            fileCount = files.size,
            originalBytes = totalOriginal,
            estimatedCompressedBytes = estimatedCompressed,
            estimatedSavingsBytes = (totalOriginal - estimatedCompressed).coerceAtLeast(0L)
        )
    }

    suspend fun archiveFiles(
        files: List<MediaFile>,
        outputDir: File,
        archiveBaseName: String = "Safai_Archive",
        moveOriginalsToTrash: Boolean = true
    ): ZipArchiveResult = withContext(ioDispatcher) {
        val existingFiles = files.filter { file ->
            val f = File(file.path)
            f.exists() && f.isFile
        }
        if (existingFiles.isEmpty()) {
            return@withContext ZipArchiveResult(
                archiveFile = null,
                archivedCount = 0,
                originalBytes = 0L,
                archiveBytes = 0L,
                netSavedBytes = 0L,
                trashIds = emptyList(),
                failures = listOf("No readable local files selected to archive")
            )
        }

        if (!outputDir.exists() && !outputDir.mkdirs()) {
            return@withContext ZipArchiveResult(
                archiveFile = null,
                archivedCount = 0,
                originalBytes = 0L,
                archiveBytes = 0L,
                netSavedBytes = 0L,
                trashIds = emptyList(),
                failures = listOf("Unable to create destination folder ${outputDir.name}")
            )
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeBase = archiveBaseName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "Safai_Archive" }
        val finalZip = uniqueTargetFile(outputDir, "${safeBase}_$timestamp.zip")
        val tempZip = File(outputDir, "${finalZip.name}.tmp")

        var archivedCount = 0
        var originalBytes = 0L
        val failures = ArrayList<String>()
        val archivedMedia = ArrayList<MediaFile>(existingFiles.size)
        val usedEntryNames = HashSet<String>()

        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip))).use { zos ->
                zos.setLevel(6)
                val buf = ByteArray(65_536)
                for (media in existingFiles) {
                    coroutineContext.ensureActive()
                    val src = File(media.path)
                    try {
                        val entryName = deduplicateEntryName(src.name, usedEntryNames)
                        val entry = ZipEntry(entryName).apply {
                            time = src.lastModified()
                        }
                        zos.putNextEntry(entry)
                        BufferedInputStream(FileInputStream(src)).use { input ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buf)
                                if (read < 0) break
                                zos.write(buf, 0, read)
                            }
                        }
                        zos.closeEntry()
                        archivedCount++
                        originalBytes += src.length()
                        archivedMedia.add(media)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        failures.add("${src.name}: ${e.localizedMessage ?: "Read failed"}")
                    }
                }
            }

            if (archivedCount == 0) {
                tempZip.delete()
                return@withContext ZipArchiveResult(
                    archiveFile = null,
                    archivedCount = 0,
                    originalBytes = 0L,
                    archiveBytes = 0L,
                    netSavedBytes = 0L,
                    trashIds = emptyList(),
                    failures = failures.ifEmpty { listOf("No files could be compressed") }
                )
            }

            if (!tempZip.renameTo(finalZip)) {
                tempZip.copyTo(finalZip, overwrite = true)
                tempZip.delete()
            }
        } catch (ce: CancellationException) {
            tempZip.delete()
            throw ce
        } catch (e: Exception) {
            tempZip.delete()
            diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "ZIP creation failed", e)
            return@withContext ZipArchiveResult(
                archiveFile = null,
                archivedCount = 0,
                originalBytes = 0L,
                archiveBytes = 0L,
                netSavedBytes = 0L,
                trashIds = emptyList(),
                failures = listOf(e.localizedMessage ?: "Failed to create archive")
            )
        }

        val archiveBytes = finalZip.length()
        val trashIds = mutableListOf<Long>()
        var trashedBytes = 0L
        if (moveOriginalsToTrash && trashUseCase != null && archivedMedia.isNotEmpty()) {
            val trashResult = trashUseCase.trashFromGroups(mapOf(0L to archivedMedia))
            trashIds.addAll(trashResult.succeeded.map { it.id })
            trashedBytes = trashResult.succeeded.sumOf { it.sizeBytes }
            failures.addAll(trashResult.failed)
        }

        val netSaved = if (moveOriginalsToTrash && trashedBytes > 0L) {
            (trashedBytes - archiveBytes).coerceAtLeast(0L)
        } else {
            0L
        }
        if (cleanupHistoryRepository != null && archivedCount > 0) {
            cleanupHistoryRepository.recordRun(
                toolSource = "ZIP_ARCHIVE",
                summaryTitle = "Archived $archivedCount file(s) into ${finalZip.name}",
                itemCount = archivedCount,
                bytesFreed = netSaved,
                trashIds = trashIds,
                sampleNames = archivedMedia.map { it.name },
                movedToTrashBytes = trashedBytes
            )
        }

        ZipArchiveResult(
            archiveFile = finalZip,
            archivedCount = archivedCount,
            originalBytes = originalBytes,
            archiveBytes = archiveBytes,
            netSavedBytes = netSaved,
            trashIds = trashIds,
            failures = failures
        )
    }

    private fun uniqueTargetFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "zip")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$idx.$ext")
            idx++
        }
        return candidate
    }

    private fun deduplicateEntryName(rawName: String, seen: MutableSet<String>): String {
        if (seen.add(rawName)) return rawName
        val base = rawName.substringBeforeLast('.', rawName)
        val ext = rawName.substringAfterLast('.', "")
        var idx = 1
        while (true) {
            val candidate = if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx"
            if (seen.add(candidate)) return candidate
            idx++
        }
    }
}
