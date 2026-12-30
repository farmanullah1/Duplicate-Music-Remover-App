package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentCallbacks2
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.di.AppContainer
import com.example.di.DefaultAppContainer
import com.example.service.CleanupReminderWorker
import com.example.service.TrashPurgeWorker
import com.example.widget.WidgetRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.Date
import java.util.concurrent.TimeUnit

class SafaiApp : Application(), ImageLoaderFactory, ComponentCallbacks2 {

    lateinit var container: AppContainer
        private set

    private val bootstrapScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()

        // 1. Crash Detection & Self-Debugging Local Logger
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val crashFile = File(filesDir, "crash.log")
                if (crashFile.length() > 200_000) crashFile.writeText("")
                crashFile.appendText("--- ${Date()} thread=${t.name}\n${android.util.Log.getStackTraceString(e)}\n")

                val prefs = getSharedPreferences(PREFS_CRASH, Context.MODE_PRIVATE)
                prefs.edit()
                    .putBoolean(KEY_LAST_RUN_CRASHED, true)
                    .putString(KEY_LAST_CRASH_MSG, e.localizedMessage ?: e.javaClass.simpleName)
                    .putLong(KEY_LAST_CRASH_TIME, System.currentTimeMillis())
                    .apply()
            }
            prev?.uncaughtException(t, e)
        }

        container = DefaultAppContainer(this)
        NotificationChannels.create(this)

        // Defer worker scheduling off critical cold-start thread and skip redundant WorkManager IPC
        bootstrapScope.launch {
            runCatching { container.settingsRepository.flow.first() }
            runCatching {
                val bootPrefs = getSharedPreferences(PREFS_BOOTSTRAP, Context.MODE_PRIVATE)
                if (bootPrefs.getInt(KEY_WORKERS_VERSION, 0) < WORKERS_BOOTSTRAP_VERSION) {
                    scheduleBackgroundWorkers()
                    bootPrefs.edit().putInt(KEY_WORKERS_VERSION, WORKERS_BOOTSTRAP_VERSION).apply()
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
            if (::container.isInitialized) {
                container.metadataReader.clearCaches()
                bootstrapScope.launch(Dispatchers.IO) {
                    container.vaultRepository.purgeTempPreviews()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        onTrimMemory(TRIM_MEMORY_COMPLETE)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(48L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(160)
            .respectCacheHeaders(false)
            .build()
    }

    private fun scheduleBackgroundWorkers() {
        val workManager = WorkManager.getInstance(this)
        val batteryNotLow = androidx.work.Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()

        val trashRequest = PeriodicWorkRequestBuilder<TrashPurgeWorker>(1, TimeUnit.DAYS)
            .setConstraints(batteryNotLow)
            .build()
        workManager.enqueueUniquePeriodicWork("trash_purge", ExistingPeriodicWorkPolicy.UPDATE, trashRequest)

        val widgetRequest = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(30, TimeUnit.MINUTES)
            .setConstraints(batteryNotLow)
            .build()
        workManager.enqueueUniquePeriodicWork("widget_refresh", ExistingPeriodicWorkPolicy.UPDATE, widgetRequest)

        val reminderRequest = PeriodicWorkRequestBuilder<CleanupReminderWorker>(1, TimeUnit.DAYS)
            .setConstraints(batteryNotLow)
            .build()
        workManager.enqueueUniquePeriodicWork("cleanup_reminder", ExistingPeriodicWorkPolicy.UPDATE, reminderRequest)

        val alertRequest = PeriodicWorkRequestBuilder<com.example.service.StorageAlertWorker>(12, TimeUnit.HOURS)
            .setConstraints(batteryNotLow)
            .build()
        workManager.enqueueUniquePeriodicWork("storage_alert", ExistingPeriodicWorkPolicy.UPDATE, alertRequest)

        val autoScanConstraints = androidx.work.Constraints.Builder()
            .setRequiresCharging(true)
            .setRequiresDeviceIdle(true)
            .setRequiresBatteryNotLow(true)
            .build()
        val autoScanRequest = PeriodicWorkRequestBuilder<com.example.service.AutoScanWorker>(7, TimeUnit.DAYS)
            .setConstraints(autoScanConstraints)
            .build()
        workManager.enqueueUniquePeriodicWork("auto_scan", ExistingPeriodicWorkPolicy.UPDATE, autoScanRequest)

        val requiresCharging = runCatching {
            kotlinx.coroutines.runBlocking {
                container.settingsRepository.flow.first().smartCleanRequiresCharging
            }
        }.getOrDefault(true)
        rescheduleAutoClean(this, requiresCharging)
    }

    companion object {
        const val PREFS_CRASH = "safai_crash_prefs"
        const val PREFS_BOOTSTRAP = "safai_bootstrap_prefs"
        const val KEY_WORKERS_VERSION = "workers_version"
        const val WORKERS_BOOTSTRAP_VERSION = 8
        const val KEY_LAST_RUN_CRASHED = "last_run_crashed"
        const val KEY_LAST_CRASH_MSG = "last_crash_msg"
        const val KEY_LAST_CRASH_TIME = "last_crash_time"

        fun rescheduleAutoClean(context: Context, requiresCharging: Boolean) {
            runCatching {
                val constraints = androidx.work.Constraints.Builder()
                    .setRequiresCharging(requiresCharging)
                    .setRequiresDeviceIdle(requiresCharging)
                    .setRequiresBatteryNotLow(true)
                    .build()
                val autoCleanRequest = PeriodicWorkRequestBuilder<com.example.service.AutoCleanWorker>(7, TimeUnit.DAYS)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    "auto_clean",
                    ExistingPeriodicWorkPolicy.UPDATE,
                    autoCleanRequest
                )
            }
        }

        fun checkAndClearCrashMarker(context: Context): Pair<Boolean, String?> {
            val prefs = context.getSharedPreferences(PREFS_CRASH, Context.MODE_PRIVATE)
            val crashed = prefs.getBoolean(KEY_LAST_RUN_CRASHED, false)
            val msg = prefs.getString(KEY_LAST_CRASH_MSG, null)
            if (crashed) {
                prefs.edit().putBoolean(KEY_LAST_RUN_CRASHED, false).apply()
            }
            return (crashed to msg)
        }
    }
}

object NotificationChannels {
    const val SCAN_PROGRESS = "scan_progress"
    const val CLEANUP = "cleanup"

    fun create(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val progressChannel = NotificationChannel(
            SCAN_PROGRESS,
            context.getString(R.string.channel_scan_progress_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_scan_progress_desc)
        }
        val cleanupChannel = NotificationChannel(
            CLEANUP,
            context.getString(R.string.channel_cleanup_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_cleanup_desc)
        }
        nm.createNotificationChannel(progressChannel)
        nm.createNotificationChannel(cleanupChannel)
    }
}
