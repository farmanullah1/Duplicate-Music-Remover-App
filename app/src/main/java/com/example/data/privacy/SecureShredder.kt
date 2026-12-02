package com.example.data.privacy

import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.data.db.DuplicateDao
import com.example.data.db.ScannedFileDao
import com.example.data.repository.CleanupHistoryRepository
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom
import kotlin.math.min

data class SecureShredResult(
    val shreddedCount: Int,
    val shreddedBytes: Long,
    val failures: List<String>,
    val storageNote: String = SecureShredder.FLASH_STORAGE_DISCLAIMER
)

/**
 * Performs multi-pass best-effort data wiping (cryptographic random overwrite + zero fill + fsync)
 * followed by filename randomization and deletion for sensitive personal documents or media.
 *
 * Note: On modern flash/UFS/F2FS storage, wear-leveling or OS-managed copies may retain physical
 * blocks until trimmed; wiping guarantees logical file blocks are overwritten prior to unlinking.
 */
class SecureShredder(
    private val scannedFileDao: ScannedFileDao? = null,
    private val duplicateDao: DuplicateDao? = null,
    private val cleanupHistoryRepository: CleanupHistoryRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val secureRandom = SecureRandom()

    suspend fun shredFiles(
        files: List<MediaFile>,
        passes: Int = 2
    ): SecureShredResult = withContext(ioDispatcher) {
        val effectivePasses = passes.coerceIn(1, 3)
        var shredded = 0
        var totalBytes = 0L
        val failures = ArrayList<String>()
        val shreddedNames = ArrayList<String>()

        for (media in files.distinctBy { it.path }) {
            val target = File(media.path)
            if (!target.exists() || !target.isFile) {
                failures.add("${media.name}: File unavailable")
                continue
            }
            if (!target.canWrite()) {
                failures.add("${media.name}: Storage permission prevents direct overwrite")
                continue
            }
            val length = target.length()
            try {
                overwriteFile(target, length, effectivePasses)
                val renamed = randomizeAndDelete(target)
                if (!renamed) {
                    failures.add("${media.name}: Could not unlink file after wipe")
                    continue
                }
                scannedFileDao?.delete(media.path)
                duplicateDao?.removeMemberByPath(media.path)
                shredded++
                totalBytes += length
                shreddedNames.add(media.name)
            } catch (e: Exception) {
                failures.add("${media.name}: ${e.localizedMessage ?: "Shred error"}")
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, "Secure shred failed for ${media.name}", e.localizedMessage)
            }
        }

        if (cleanupHistoryRepository != null && shredded > 0) {
            cleanupHistoryRepository.recordRun(
                toolSource = "SECURE_SHRED",
                summaryTitle = "Securely shredded $shredded file(s) ($effectivePasses-pass)",
                itemCount = shredded,
                bytesFreed = totalBytes,
                trashIds = emptyList(),
                sampleNames = shreddedNames
            )
        }

        SecureShredResult(
            shreddedCount = shredded,
            shreddedBytes = totalBytes,
            failures = failures
        )
    }

    private fun overwriteFile(target: File, fileLength: Long, passes: Int) {
        if (fileLength <= 0L) return
        val buffer = ByteArray(BUFFER_SIZE)
        RandomAccessFile(target, "rws").use { raf ->
            for (pass in 0 until passes) {
                raf.seek(0L)
                var remaining = fileLength
                val isFinalZeroPass = (pass == passes - 1)
                if (isFinalZeroPass) {
                    buffer.fill(0)
                }
                while (remaining > 0L) {
                    val toWrite = min(remaining, buffer.size.toLong()).toInt()
                    if (!isFinalZeroPass) {
                        secureRandom.nextBytes(buffer)
                    }
                    raf.write(buffer, 0, toWrite)
                    remaining -= toWrite
                }
                runCatching { raf.fd.sync() }
            }
            raf.setLength(0L)
        }
    }

    private fun randomizeAndDelete(target: File): Boolean {
        val parent = target.parentFile
        if (parent != null) {
            val decoy = File(parent, "wipe_${System.nanoTime()}.tmp")
            if (!decoy.exists() && target.renameTo(decoy)) {
                return decoy.delete()
            }
        }
        return target.delete()
    }

    companion object {
        private const val BUFFER_SIZE = 65_536
        const val FLASH_STORAGE_DISCLAIMER: String =
            "Best-effort wipe: overwrites logical file bytes and unlinks the entry. On flash/F2FS storage, wear-leveling or OS thumbnails may retain physical blocks until trimmed."
    }
}
