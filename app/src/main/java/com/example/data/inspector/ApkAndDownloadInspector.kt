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
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class ApkInstallRelation {
    NOT_INSTALLED,
    SAME_VERSION,
    NEWER_THAN_INSTALLED,
    OLDER_THAN_INSTALLED,
    UNKNOWN
}

enum class ApkRiskLevel {
    LOW,
    MEDIUM,
    HIGH
}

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
    val icon: Drawable?,
    val installRelation: ApkInstallRelation = ApkInstallRelation.UNKNOWN,
    val installedVersionName: String? = null,
    val signatureShortHash: String? = null,
    val signatureMatchesInstalled: Boolean? = null,
    val sensitivePermissionCount: Int = 0,
    val riskLevel: ApkRiskLevel = ApkRiskLevel.LOW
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
    val duplicateDownloadsCount: Int = 0,
    val highRiskApkCount: Int = 0,
    val installedApkCount: Int = 0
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

        val archiveFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            (PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES).toLong()
        } else {
            (PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNATURES).toLong()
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
                            PackageManager.PackageInfoFlags.of(archiveFlags)
                        )
                    } else {
                        pm.getPackageArchiveInfo(file.absolutePath, archiveFlags.toInt())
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

                val verCode = packageVersionCode(pkgInfo)
                val archiveSig = extractPrimarySignatureBytes(pkgInfo)?.let(::computeShortSha256)
                val requestedPerms = pkgInfo?.requestedPermissions?.toList().orEmpty()
                val sensitiveCount = countSensitivePermissions(requestedPerms)

                var relation = ApkInstallRelation.UNKNOWN
                var installedVerName: String? = null
                var sigMatches: Boolean? = null

                val pkgName = pkgInfo?.packageName
                if (!pkgName.isNullOrBlank()) {
                    val installedInfo = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pm.getPackageInfo(
                                pkgName,
                                PackageManager.PackageInfoFlags.of(
                                    PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                                )
                            )
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
                        } else {
                            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
                        }
                    }.getOrNull()

                    if (installedInfo != null) {
                        installedVerName = installedInfo.versionName
                        val installedCode = packageVersionCode(installedInfo)
                        relation = when {
                            verCode > installedCode -> ApkInstallRelation.NEWER_THAN_INSTALLED
                            verCode < installedCode -> ApkInstallRelation.OLDER_THAN_INSTALLED
                            else -> ApkInstallRelation.SAME_VERSION
                        }
                        val installedSig = extractPrimarySignatureBytes(installedInfo)?.let(::computeShortSha256)
                        if (archiveSig != null && installedSig != null) {
                            sigMatches = archiveSig == installedSig
                        }
                    } else {
                        relation = ApkInstallRelation.NOT_INSTALLED
                    }
                }

                val risk = classifyApkRisk(
                    sensitivePermissionCount = sensitiveCount,
                    isSignatureMismatch = sigMatches == false,
                    isCorrupt = pkgInfo == null
                )

                rawApks.add(
                    ApkInspectItem(
                        path = file.absolutePath,
                        fileName = file.name,
                        appLabel = label,
                        packageName = pkgName,
                        versionName = pkgInfo?.versionName,
                        versionCode = verCode,
                        sizeBytes = size,
                        modifiedMs = mod,
                        ageDays = ageDays,
                        isCorrupt = pkgInfo == null,
                        isSupersededDuplicate = false,
                        icon = icon,
                        installRelation = relation,
                        installedVersionName = installedVerName,
                        signatureShortHash = archiveSig,
                        signatureMatchesInstalled = sigMatches,
                        sensitivePermissionCount = sensitiveCount,
                        riskLevel = risk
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
            duplicateDownloadsCount = sortedDownloads.count { it.isDuplicateDownload },
            highRiskApkCount = finalApks.count { it.riskLevel == ApkRiskLevel.HIGH },
            installedApkCount = finalApks.count {
                it.installRelation == ApkInstallRelation.SAME_VERSION ||
                    it.installRelation == ApkInstallRelation.OLDER_THAN_INSTALLED
            }
        )
    }

    @Suppress("DEPRECATION")
    private fun packageVersionCode(pkgInfo: PackageInfo?): Long = when {
        pkgInfo == null -> 0L
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> pkgInfo.longVersionCode
        else -> pkgInfo.versionCode.toLong()
    }

    @Suppress("DEPRECATION")
    private fun extractPrimarySignatureBytes(pkgInfo: PackageInfo?): ByteArray? {
        if (pkgInfo == null) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo ?: return null
                val signers = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
                signers?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }
        }.getOrNull()
    }

    companion object {
        val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso")

        val SENSITIVE_PERMISSIONS = setOf(
            "android.permission.READ_SMS",
            "android.permission.SEND_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.READ_CALL_LOG",
            "android.permission.WRITE_CALL_LOG",
            "android.permission.RECORD_AUDIO",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.BIND_ACCESSIBILITY_SERVICE",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.READ_CONTACTS",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.READ_PHONE_STATE"
        )

        fun countSensitivePermissions(requestedPermissions: List<String>): Int =
            requestedPermissions.count { it in SENSITIVE_PERMISSIONS }

        fun classifyApkRisk(
            sensitivePermissionCount: Int,
            isSignatureMismatch: Boolean,
            isCorrupt: Boolean = false
        ): ApkRiskLevel = when {
            isCorrupt || isSignatureMismatch || sensitivePermissionCount >= 3 -> ApkRiskLevel.HIGH
            sensitivePermissionCount >= 1 -> ApkRiskLevel.MEDIUM
            else -> ApkRiskLevel.LOW
        }

        fun computeShortSha256(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val hex = digest.take(4).joinToString("") { "%02X".format(it) }
            return "${hex.substring(0, 4)}:${hex.substring(4, 8)}"
        }
    }
}
