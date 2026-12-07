package com.example.service

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.NotificationChannels
import com.example.R
import com.example.SafaiApp
import com.example.core.Formatters
import com.example.core.StorageAccess
import kotlinx.coroutines.flow.first

class AutoScanWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? SafaiApp ?: return Result.failure()
            val settings = app.container.settingsRepository.flow.first()
            if (!settings.autoScanWeekly) return Result.success()

            val mode = StorageAccess.mode(applicationContext)
            val summary = app.container.scanUseCase(settings, mode) { _ -> }

            if (summary.groupsFound > 0) {
                val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        applicationContext,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                if (canNotify) {
                    val nm = applicationContext.getSystemService(NotificationManager::class.java)
                    val notif = NotificationCompat.Builder(applicationContext, NotificationChannels.CLEANUP)
                        .setSmallIcon(R.drawable.ic_w_clean)
                        .setContentTitle("Safai Scan Results")
                        .setContentText("Found ${summary.groupsFound} duplicate groups · ${Formatters.formatBytes(summary.reclaimableBytes)} can be freed")
                        .setAutoCancel(true)
                        .build()
                    runCatching { nm?.notify(2001, notif) }
                }
            }

            diagnosticsLog(summary.groupsFound, summary.reclaimableBytes)
            Result.success()
        } catch (e: Exception) {
            (applicationContext as? SafaiApp)?.container?.diagnosticsLogger?.logError(
                com.example.core.DiagnosticsSubsystem.WORKER,
                "Scheduled weekly scan failed",
                e
            )
            Result.failure()
        }
    }

    private fun diagnosticsLog(groups: Int, bytes: Long) {
        (applicationContext as? SafaiApp)?.container?.diagnosticsLogger?.logInfo(
            com.example.core.DiagnosticsSubsystem.WORKER,
            "Weekly auto-scan found $groups duplicate groups (${Formatters.formatBytes(bytes)})"
        )
    }
}
