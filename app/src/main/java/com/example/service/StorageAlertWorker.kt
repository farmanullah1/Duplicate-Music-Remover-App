package com.example.service

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.NotificationChannels
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageVolumeStats
import com.example.data.settings.CustomizationDefaults
import kotlinx.coroutines.flow.first

class StorageAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val volume = StorageVolumeStats.readExternalOrFallback(applicationContext.filesDir)
            val freeBytes = volume.freeBytes
            val totalBytes = volume.totalBytes

            if (totalBytes <= 0) return Result.success()

            val container = (applicationContext as? com.example.SafaiApp)?.container
            val settings = container?.settingsRepository?.flow?.first()
            val freeRatio = freeBytes.toFloat() / totalBytes.toFloat()
            val freePercent = (freeRatio * 100).toInt()
            val thresholdPercent = settings?.lowSpaceAlertThresholdPercent?.coerceIn(3, 35) ?: 10
            val thresholdRatio = thresholdPercent / 100f

            val nm = applicationContext.getSystemService(NotificationManager::class.java)

            val quietNow = settings != null && CustomizationDefaults.isNotificationSuppressedByQuietHours(settings)
            val canNotify = !quietNow && (
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        applicationContext,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                )

            val lowSpaceEnabled = settings?.alertLowSpaceEnabled != false
            if (lowSpaceEnabled && (freeBytes < 1_000_000_000L || freeRatio < thresholdRatio)) {
                if (canNotify) {
                    val intent = Intent(applicationContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(MainActivity.EXTRA_ROUTE, "smart_clean")
                    }
                    val pendingIntent = PendingIntent.getActivity(
                        applicationContext,
                        4001,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val notif = NotificationCompat.Builder(applicationContext, NotificationChannels.CLEANUP)
                        .setSmallIcon(R.drawable.ic_w_clean)
                        .setContentTitle("Storage Running Low ($freePercent% Free)")
                        .setContentText("Only ${Formatters.formatBytes(freeBytes)} remaining. Tap to run Safai Smart Clean.")
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setContentIntent(pendingIntent)
                        .setAutoCancel(true)
                        .build()

                    runCatching { nm?.notify(4001, notif) }
                }
            }

            // Detect folder bloat spikes against previous scan snapshot
            if (settings?.alertBloatSpikeEnabled != false && settings?.bloatAnomalyAlertsEnabled != false && container != null) {
                val thresholdBytes = (settings?.bloatSpikeThresholdMb ?: 500).toLong() * 1024L * 1024L
                val spikes = container.computeStorageDiffUseCase.detectLatestBloatSpikes(
                    minDeltaBytes = thresholdBytes,
                    minGrowthRatio = 0.25f
                )
                val topSpike = spikes.firstOrNull()
                if (topSpike != null) {
                    val prefs = applicationContext.getSharedPreferences("safai_alerts", Context.MODE_PRIVATE)
                    val lastNotifiedSignature = "${topSpike.folderPath}:${topSpike.deltaBytes}"
                    if (prefs.getString("last_bloat_spike", null) != lastNotifiedSignature && canNotify) {
                        prefs.edit().putString("last_bloat_spike", lastNotifiedSignature).apply()
                        val intent = Intent(applicationContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(MainActivity.EXTRA_ROUTE, "storage")
                        }
                        val pendingIntent = PendingIntent.getActivity(
                            applicationContext,
                            4002,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        val notif = NotificationCompat.Builder(applicationContext, NotificationChannels.CLEANUP)
                            .setSmallIcon(R.drawable.ic_w_clean)
                            .setContentTitle("Unusual Folder Growth: ${topSpike.displayName}")
                            .setContentText("Grew +${Formatters.formatBytes(topSpike.deltaBytes)} (+${topSpike.growthPercent}%). Tap to inspect in Storage.")
                            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                            .setContentIntent(pendingIntent)
                            .setAutoCancel(true)
                            .build()
                        runCatching { nm?.notify(4002, notif) }
                    }
                }
            }

            Result.success()
        } catch (e: Exception) {
            (applicationContext as? com.example.SafaiApp)?.container?.diagnosticsLogger?.logWarning(
                com.example.core.DiagnosticsSubsystem.WORKER,
                "Storage alert check could not read StatFs",
                e.localizedMessage
            )
            Result.success()
        }
    }
}
