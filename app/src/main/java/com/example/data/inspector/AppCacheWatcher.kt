package com.example.data.inspector

import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import com.example.core.ActionOutcome
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.SafeFileActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

data class InstalledAppItem(
    val packageName: String,
    val appName: String,
    val sizeBytes: Long,
    val isSystemApp: Boolean,
    val appBytes: Long = sizeBytes,
    val dataBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val hasUsageStats: Boolean = false
)

enum class AppFootprintSort(val label: String) {
    CACHE("Cache"),
    TOTAL_SIZE("Total Size"),
    NAME("Name")
}

data class AppCacheWatchReport(
    val evaluatedApps: List<InstalledAppItem>,
    val oversizedApps: List<InstalledAppItem>,
    val totalOversizedCacheBytes: Long,
    val totalCacheBytes: Long,
    val thresholdMb: Int,
    val thresholdBytes: Long
)

/**
 * Strictly offline, Play-compliant app cache watcher built on optional [PACKAGE_USAGE_STATS]
 * and [StorageStatsManager]. Never declares QUERY_ALL_PACKAGES and never attempts to silently
 * clear another app's cache — always routes users to Android's system App Info screen.
 */
object AppCacheWatcher {

    const val DEFAULT_THRESHOLD_MB = 100
    val THRESHOLD_OPTIONS_MB = listOf(50, 100, 250, 500)
    const val MIN_SYSTEM_CACHE_BYTES = 5L * 1024L * 1024L
    private const val BYTES_PER_MB = 1024L * 1024L

    fun thresholdBytesForMb(thresholdMb: Int): Long =
        thresholdMb.coerceAtLeast(1).toLong() * BYTES_PER_MB

    fun evaluate(
        apps: List<InstalledAppItem>,
        thresholdMb: Int = DEFAULT_THRESHOLD_MB
    ): AppCacheWatchReport {
        val safeThresholdMb = thresholdMb.coerceAtLeast(1)
        val thresholdBytes = thresholdBytesForMb(safeThresholdMb)
        val visible = apps.filter { !it.isSystemApp || it.cacheBytes >= MIN_SYSTEM_CACHE_BYTES }
        val oversized = visible
            .filter { it.hasUsageStats && it.cacheBytes >= thresholdBytes }
            .sortedWith(
                compareByDescending<InstalledAppItem> { it.cacheBytes }
                    .thenByDescending { it.sizeBytes }
            )
        val totalOversized = oversized.sumOf { it.cacheBytes.coerceAtLeast(0L) }
        val totalCache = visible.sumOf { if (it.hasUsageStats) it.cacheBytes.coerceAtLeast(0L) else 0L }

        return AppCacheWatchReport(
            evaluatedApps = visible,
            oversizedApps = oversized,
            totalOversizedCacheBytes = totalOversized,
            totalCacheBytes = totalCache,
            thresholdMb = safeThresholdMb,
            thresholdBytes = thresholdBytes
        )
    }

    fun isOversized(app: InstalledAppItem, thresholdMb: Int = DEFAULT_THRESHOLD_MB): Boolean =
        app.hasUsageStats && app.cacheBytes >= thresholdBytesForMb(thresholdMb)

    fun appInfoIntent(packageName: String, addNewTask: Boolean = false): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            if (addNewTask) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

    fun usageAccessIntent(addNewTask: Boolean = false): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            if (addNewTask) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

    fun openAppInfo(
        context: Context,
        packageName: String,
        appLabel: String,
        diagnostics: DiagnosticsLogger? = null
    ): ActionOutcome {
        val needsNewTask = context !is Activity
        return SafeFileActions.openSystemIntent(
            context = context,
            primaryIntent = appInfoIntent(packageName, addNewTask = needsNewTask),
            diagnostics = diagnostics,
            errorMessage = "Unable to open settings for $appLabel"
        )
    }

    fun openUsageAccessSettings(
        context: Context,
        diagnostics: DiagnosticsLogger? = null
    ): ActionOutcome {
        val needsNewTask = context !is Activity
        return SafeFileActions.openSystemIntent(
            context = context,
            primaryIntent = usageAccessIntent(addNewTask = needsNewTask),
            fallbackIntent = appInfoIntent(context.packageName, addNewTask = needsNewTask),
            diagnostics = diagnostics,
            errorMessage = "Unable to open Usage Access settings"
        )
    }

    fun hasUsageAccess(context: Context): Boolean {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    suspend fun loadInstalledApps(
        context: Context,
        diagnostics: DiagnosticsLogger? = null
    ): List<InstalledAppItem> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val usageAllowed = hasUsageAccess(context)
        val storageStatsManager = if (usageAllowed) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else null
        val userHandle = Process.myUserHandle()

        try {
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }

            val seenPackages = HashSet<String>()
            val appInfos = mutableListOf<ApplicationInfo>()
            for (ri in resolved) {
                val ai = ri.activityInfo?.applicationInfo ?: continue
                if (seenPackages.add(ai.packageName)) {
                    appInfos.add(ai)
                }
            }

            // Fallback in environments where launcher query returns empty
            if (appInfos.isEmpty()) {
                val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledApplications(PackageManager.GET_META_DATA)
                }
                for (ai in installed) {
                    if (seenPackages.add(ai.packageName)) {
                        appInfos.add(ai)
                    }
                }
            }

            val result = ArrayList<InstalledAppItem>(appInfos.size)
            for (app in appInfos) {
                coroutineContext.ensureActive()
                val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

                val label = runCatching { pm.getApplicationLabel(app).toString() }
                    .getOrDefault(app.packageName)

                val apkFile = runCatching { File(app.sourceDir) }.getOrNull()
                val apkSize = if (apkFile != null && apkFile.exists()) apkFile.length() else 0L

                var appBytes = apkSize
                var dataBytes = 0L
                var cacheBytes = 0L
                var gotStats = false

                if (usageAllowed && storageStatsManager != null) {
                    runCatching {
                        val uuid = app.storageUuid ?: StorageManager.UUID_DEFAULT
                        val stats = storageStatsManager.queryStatsForPackage(uuid, app.packageName, userHandle)
                        appBytes = stats.appBytes
                        dataBytes = (stats.dataBytes - stats.cacheBytes).coerceAtLeast(0L)
                        cacheBytes = stats.cacheBytes.coerceAtLeast(0L)
                        gotStats = true
                    }.onFailure { err ->
                        diagnostics?.logWarning(
                            DiagnosticsSubsystem.PERMISSIONS,
                            "StorageStats query skipped for ${app.packageName}",
                            err.localizedMessage
                        )
                    }
                }

                val totalBytes = if (gotStats) {
                    appBytes + dataBytes + cacheBytes
                } else {
                    apkSize
                }

                result.add(
                    InstalledAppItem(
                        packageName = app.packageName,
                        appName = label,
                        sizeBytes = totalBytes,
                        isSystemApp = isSystem,
                        appBytes = appBytes,
                        dataBytes = dataBytes,
                        cacheBytes = cacheBytes,
                        hasUsageStats = gotStats
                    )
                )
            }
            result.sortedByDescending { if (it.hasUsageStats) it.cacheBytes else it.sizeBytes }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Failed to inspect installed app caches", e)
            emptyList()
        }
    }
}
