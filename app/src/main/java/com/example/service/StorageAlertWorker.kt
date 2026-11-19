package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.NotificationChannels
import com.example.R
import com.example.core.Formatters

class StorageAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
            val freeBytes = stat.availableBlocksLong * stat.blockSizeLong
            val totalBytes = stat.blockCountLong * stat.blockSizeLong

            if (totalBytes <= 0) return Result.success()

            val freeRatio = freeBytes.toFloat() / totalBytes.toFloat()
            val freePercent = (freeRatio * 100).toInt()

            // Threshold: < 1.5 GB or < 8% free storage
            if (freeBytes < 1_500_000_000L || freeRatio < 0.08f) {
                val nm = applicationContext.getSystemService(NotificationManager::class.java)

                val intent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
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

                nm?.notify(4001, notif)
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
