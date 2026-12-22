package com.example.data.privacy

import android.content.Context
import android.media.MediaScannerConnection
import androidx.exifinterface.media.ExifInterface
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.ProtectedPathMatcher
import com.example.data.settings.SettingsRepository
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.TrashOutcome
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

data class ExifAuditInfo(
    val path: String,
    val fileName: String,
    val hasGps: Boolean,
    val hasCameraInfo: Boolean,
    val hasTimestamp: Boolean,
    val sensitiveTagCount: Int,
    val summaryLabels: List<String>
)

data class ExifStripSummary(
    val processedCount: Int,
    val strippedTagsCount: Int,
    val skippedCount: Int,
    val backupTrashIds: List<Long>,
    val failures: List<String>
)

/**
 * Inspects and safely strips GPS coordinates, camera serial/model details, and EXIF timestamps
 * while preserving image pixel data and visual orientation. Optionally stages backups in Recycle Bin.
 */
class ExifPrivacyStripper(
    private val context: Context,
    private val recycleBinManager: RecycleBinManager? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val settingsRepository: SettingsRepository? = null
) {

    suspend fun inspect(paths: List<String>): List<ExifAuditInfo> = withContext(ioDispatcher) {
        paths.mapNotNull { path -> inspectSingle(path) }
    }

    fun inspectSingle(path: String): ExifAuditInfo? {
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            val latLong = exif.latLong
            val hasGps = latLong != null || GPS_TAGS.any { exif.getAttribute(it) != null }
            val hasCamera = CAMERA_TAGS.any { exif.getAttribute(it) != null }
            val hasDate = DATE_TAGS.any { exif.getAttribute(it) != null }
            val count = ALL_SENSITIVE_TAGS.count { exif.getAttribute(it) != null }
            val labels = buildList {
                if (hasGps) add("GPS Location")
                if (hasCamera) add("Device / Lens")
                if (hasDate) add("Capture Time")
            }
            ExifAuditInfo(
                path = path,
                fileName = file.name,
                hasGps = hasGps,
                hasCameraInfo = hasCamera,
                hasTimestamp = hasDate,
                sensitiveTagCount = count,
                summaryLabels = labels
            )
        }.onFailure { err ->
            diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, "EXIF inspect skipped for ${file.name}", err.localizedMessage)
        }.getOrNull()
    }

    suspend fun stripBatch(
        paths: List<String>,
        keepBackupInRecycleBin: Boolean = true
    ): ExifStripSummary = withContext(ioDispatcher) {
        var processed = 0
        var tagsStripped = 0
        var skipped = 0
        val backupIds = mutableListOf<Long>()
        val failures = mutableListOf<String>()
        val rescanPaths = mutableListOf<String>()
        val protectedFolders = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()

        for (path in paths.distinct()) {
            coroutineContext.ensureActive()
            if (ProtectedPathMatcher.isProtected(path, protectedFolders)) {
                skipped++
                continue
            }
            val file = File(path)
            if (!file.exists() || !file.isFile || !isExifCapable(file.extension)) {
                skipped++
                continue
            }

            try {
                val exif = ExifInterface(file.absolutePath)
                val presentTags = ALL_SENSITIVE_TAGS.filter { exif.getAttribute(it) != null }
                if (presentTags.isEmpty()) {
                    skipped++
                    continue
                }

                // Stage a safe backup copy in Recycle Bin before mutating file in-place
                if (keepBackupInRecycleBin && recycleBinManager != null) {
                    val tempBackup = File(context.cacheDir, "exif_bak_${System.currentTimeMillis()}_${file.name}")
                    var backupCommitted = false
                    var backupFailed = false
                    try {
                        file.copyTo(tempBackup, overwrite = true)
                        val backupMedia = MediaFile(
                            path = tempBackup.absolutePath,
                            name = "${file.nameWithoutExtension}_exif_backup.${file.extension}",
                            sizeBytes = tempBackup.length(),
                            modifiedMs = file.lastModified(),
                            category = MediaCategory.IMAGE,
                            mime = null,
                            extension = file.extension.lowercase()
                        )
                        when (val outcome = recycleBinManager.moveToTrash(backupMedia)) {
                            is TrashOutcome.Ok -> {
                                backupCommitted = true
                                backupIds.add(outcome.entity.id)
                            }
                            is TrashOutcome.RequiresUserConsent -> {
                                recycleBinManager.discardStaged(outcome)
                                failures.add("${file.name}: Backup failed (system confirmation required)")
                                backupFailed = true
                            }
                            is TrashOutcome.Fail -> {
                                failures.add("${file.name}: Backup failed (${outcome.reason})")
                                backupFailed = true
                            }
                        }
                    } finally {
                        if (!backupCommitted) {
                            runCatching { tempBackup.delete() }
                        }
                    }
                    if (backupFailed) continue
                }

                val orientation = exif.getAttribute(ExifInterface.TAG_ORIENTATION)
                for (tag in presentTags) {
                    exif.setAttribute(tag, null)
                }
                if (orientation != null) {
                    exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation)
                }
                exif.saveAttributes()

                processed++
                tagsStripped += presentTags.size
                rescanPaths.add(file.absolutePath)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                failures.add("${file.name}: ${e.localizedMessage ?: "Unsupported format"}")
                diagnostics?.logWarning(
                    DiagnosticsSubsystem.STORAGE,
                    "Failed stripping EXIF for ${file.name}",
                    e.localizedMessage
                )
            }
        }

        if (rescanPaths.isNotEmpty()) {
            runCatching {
                MediaScannerConnection.scanFile(context, rescanPaths.toTypedArray(), null, null)
            }
        }

        ExifStripSummary(
            processedCount = processed,
            strippedTagsCount = tagsStripped,
            skippedCount = skipped,
            backupTrashIds = backupIds,
            failures = failures
        )
    }

    private fun isExifCapable(ext: String): Boolean {
        val lower = ext.lowercase()
        return lower in setOf("jpg", "jpeg", "webp", "png", "heic", "heif", "dng")
    }

    companion object {
        private val GPS_TAGS = listOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_GPS_AREA_INFORMATION,
            ExifInterface.TAG_GPS_SPEED,
            ExifInterface.TAG_GPS_IMG_DIRECTION
        )

        private val CAMERA_TAGS = listOf(
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_LENS_MAKE,
            ExifInterface.TAG_LENS_MODEL,
            ExifInterface.TAG_BODY_SERIAL_NUMBER,
            ExifInterface.TAG_LENS_SERIAL_NUMBER,
            ExifInterface.TAG_CAMERA_OWNER_NAME,
            ExifInterface.TAG_ARTIST,
            ExifInterface.TAG_COPYRIGHT,
            ExifInterface.TAG_USER_COMMENT,
            ExifInterface.TAG_IMAGE_UNIQUE_ID
        )

        private val DATE_TAGS = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL
        )

        val ALL_SENSITIVE_TAGS = GPS_TAGS + CAMERA_TAGS + DATE_TAGS
    }
}
