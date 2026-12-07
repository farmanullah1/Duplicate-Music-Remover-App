package com.example.data.inspector

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import com.example.core.StorageAccess
import com.example.data.db.ScannedFileDao
import com.example.data.scan.Names
import com.example.data.settings.AppSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class ApkInspectItem(
    val path: String,
    val fileName: String,
    val appLabel: String,
    val packageName: String?,
    val versionName: String?,
    val versionCode: Long,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val ageDays: Int,
    val isCorrupt: Boolean,
    val isSupersededDuplicate: Boolean,
    val icon: Drawable?
)

data class OldDownloadItem(
    val path: String,
    val fileName: String,
    val extension: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val ageDays: Int,
    val isArchive: Boolean = false,
    val isDuplicateDownload: Boolean = false
)

data class ApkDownloadSnapshot(
    val apks: List<ApkInspectItem>,
    val oldDownloads: List<OldDownloadItem>,
    val duplicateApkBytes: Long,
    val totalReclaimableBytes: Long,
    val archivesCount: Int = 0,
    val duplicateDownloadsCount: Int = 0
)

class ApkAndDownloadInspector(
    private val context: Context,
    private val scannedFileDao: ScannedFileDao,
    private val io: CoroutineDispatcher
) {

    @Suppress("DEPRECATION")
    suspend fun inspect(settings: AppSettings): ApkDownloadSnapshot = withContext(io) {
        val now = System.currentTimeMillis()
        val pm = context.packageManager

        val candidates = LinkedHashMap<String, File>()
        // 1. From Room scan cache
        runCatching {
            scannedFileDao.apksAndDownloads().forEach { entity ->
                val f = File(entity.path)
                if (f.exists() && f.isFile) candidates[f.absolutePath] = f
            }
        }
        // 2. Direct inspection of Downloads & external storage root if readable
        val downloadsDir = StorageAccess.downloadsDirectory(context)
        if (downloadsDir != null && downloadsDir.exists() && downloadsDir.isDirectory) {
            runCatching {
                downloadsDir.walkTopDown().maxDepth(3).forEach { f ->
                    if (f.isFile) candidates[f.absolutePath] = f
                }
            }
        }

        val rawApks = mutableListOf<ApkInspectItem>()
        val downloadItems = mutableListOf<OldDownloadItem>()
        val oldDaysThreshold = settings.oldDownloadsDays.coerceAtLeast(1)

        // Track normalized download signatures (baseName + sizeBytes) to flag "(1)" / copy downloads
        val downloadSignatureCounts = HashMap<Pair<String, Long>, Int>()
        for (file in candidates.values) {
            val ext = file.extension.lowercase()
            if (ext != "apk" && file.absolutePath.contains("/Download", ignoreCase = true)) {
                val (base, _) = Names.base(file.name)
                val sig = base to file.length()
                downloadSignatureCounts[sig] = (downloadSignatureCounts[sig] ?: 0) + 1
            }
        }

        for (file in candidates.values) {
            val ext = file.extension.lowercase()
            val mod = file.lastModified()
            val ageDays = TimeUnit.MILLISECONDS.toDays((now - mod).coerceAtLeast(0L)).toInt()
            val size = file.length()

            if (ext == "apk") {
                val pkgInfo: PackageInfo? = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageArchiveInfo(
                            file.absolutePath,
                            PackageManager.PackageInfoFlags.of(0L)
                        )
                    } else {
                        pm.getPackageArchiveInfo(file.absolutePath, 0)
                    }
                }.getOrNull()

                val appInfo = pkgInfo?.applicationInfo?.apply {
                    sourceDir = file.absolutePath
                    publicSourceDir = file.absolutePath
                }

                val label = runCatching {
                    appInfo?.let { pm.getApplicationLabel(it).toString() }
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: file.nameWithoutExtension

                val icon = runCatching {
                    appInfo?.let { pm.getApplicationIcon(it) }
                }.getOrNull()

                val verCode = if (pkgInfo == null) 0L else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode
                } else {
                    pkgInfo.versionCode.toLong()
                }

                rawApks.add(
                    ApkInspectItem(
                        path = file.absolutePath,
                        fileName = file.name,
                        appLabel = label,
                        packageName = pkgInfo?.packageName,
                        versionName = pkgInfo?.versionName,
                        versionCode = verCode,
                        sizeBytes = size,
                        modifiedMs = mod,
                        ageDays = ageDays,
                        isCorrupt = pkgInfo == null,
                        isSupersededDuplicate = false,
                        icon = icon
                    )
                )
            } else {
                val isArchive = ext in ARCHIVE_EXTENSIONS
                val inDownloads = file.absolutePath.contains("/Download", ignoreCase = true)
                val (base, hadSuffix) = Names.base(file.name)
                val isDupDownload = inDownloads && (
                    hadSuffix || (downloadSignatureCounts[base to size] ?: 0) > 1
                    )
                if (isArchive || isDupDownload || (inDownloads && ageDays >= oldDaysThreshold)) {
                    downloadItems.add(
                        OldDownloadItem(
                            path = file.absolutePath,
                            fileName = file.name,
                            extension = ext.uppercase().ifBlank { "FILE" },
                            sizeBytes = size,
                            modifiedMs = mod,
                            ageDays = ageDays,
                            isArchive = isArchive,
                            isDuplicateDownload = isDupDownload
                        )
                    )
                }
            }
        }

        // Flag superseded duplicate APK versions per packageName
        val maxVersionByPackage = rawApks
            .filter { !it.packageName.isNullOrBlank() && !it.isCorrupt }
            .groupBy { it.packageName.orEmpty() }
            .mapValues { (_, list) ->
                if (list.size > 1) list.maxOf { it.versionCode } else Long.MIN_VALUE
            }

        val seenHighestForPkg = mutableSetOf<String>()
        val finalApks = rawApks
            .sortedWith(compareByDescending<ApkInspectItem> { it.versionCode }.thenByDescending { it.modifiedMs })
            .map { apk ->
                val pkg = apk.packageName
                val maxVer = if (pkg != null) maxVersionByPackage[pkg] ?: Long.MIN_VALUE else Long.MIN_VALUE
                val countForPkg = if (pkg != null) rawApks.count { it.packageName == pkg } else 1
                val superseded = if (pkg != null && countForPkg > 1) {
                    if (apk.versionCode < maxVer) true
                    else !seenHighestForPkg.add(pkg) // exact duplicate copies of same latest version
                } else false
                apk.copy(isSupersededDuplicate = superseded)
            }
            .sortedByDescending { it.sizeBytes }

        val sortedDownloads = downloadItems.sortedByDescending { it.sizeBytes }
        val dupBytes = finalApks.filter { it.isSupersededDuplicate || it.isCorrupt }.sumOf { it.sizeBytes }
        val totalBytes = finalApks.sumOf { it.sizeBytes } + sortedDownloads.sumOf { it.sizeBytes }

        ApkDownloadSnapshot(
            apks = finalApks,
            oldDownloads = sortedDownloads,
            duplicateApkBytes = dupBytes,
            totalReclaimableBytes = totalBytes,
            archivesCount = sortedDownloads.count { it.isArchive },
            duplicateDownloadsCount = sortedDownloads.count { it.isDuplicateDownload }
        )
    }

    companion object {
        val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso")
    }
}
