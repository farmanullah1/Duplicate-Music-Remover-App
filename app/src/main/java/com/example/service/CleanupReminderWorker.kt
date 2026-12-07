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
import com.example.SafaiApp
import com.example.core.Formatters
import kotlinx.coroutines.flow.first

class CleanupReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? SafaiApp ?: return Result.failure()
            val settingsRepo = app.container.settingsRepository
            val statsRepo = app.container.statsRepository

            val settings = settingsRepo.flow.first()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return Result.success()
            }

            val stats = statsRepo.snapshot()
            val now = System.currentTimeMillis()
            val nm = applicationContext.getSystemService(NotificationManager::class.java)

            // 1. Weekly Storage Digest & Streak Notification
            val currentWeekIndex = now / (7L * 24L * 3600L * 1000L)
            if (settings.weeklyDigestEnabled && settings.lastDigestWeekIndex != currentWeekIndex) {
                val weekReclaimed = if (settings.weeklyGoalWeekIndex == currentWeekIndex) {
                    settings.weeklyGoalProgressBytes
                } else {
                    0L
                }
                val streakLine = if (settings.cleanupStreakWeeks > 0) {
                    "${settings.cleanupStreakWeeks}-week streak active (best ${maxOf(settings.bestStreakWeeks, settings.cleanupStreakWeeks)}w)"
                } else {
                    "Start a weekly cleanup streak today"
                }
                val body = buildString {
                    if (weekReclaimed > 0L) {
                        append("Reclaimed ${Formatters.formatBytes(weekReclaimed)} this week · ")
                    }
                    if (stats.reclaimableBytes > 0L) {
                        append("${Formatters.formatBytes(stats.reclaimableBytes)} ready in Smart Clean. ")
                    } else {
                        append("Tap to run a quick Smart Clean check. ")
                    }
                    append(streakLine)
                }

                val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("route", "smart_clean")
                }
                val pendingIntent = PendingIntent.getActivity(
                    applicationContext,
                    3002,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val digestNotif = NotificationCompat.Builder(applicationContext, NotificationChannels.CLEANUP)
                    .setSmallIcon(R.drawable.ic_w_clean)
                    .setContentTitle("Safai Weekly Storage Digest")
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                    .build()

                runCatching { nm?.notify(3002, digestNotif) }
                settingsRepo.update { it.copy(lastDigestWeekIndex = currentWeekIndex) }
            }

            // 2. 30-day Stale Scan Reminder
            if (settings.cleanupReminder) {
                val lastScan = stats.lastScanAt ?: 0L
                val lastReminder = settings.lastReminderMs
                val thirtyDaysMs = 30L * 86_400_000L
                if ((now - lastScan > thirtyDaysMs) && (now - lastReminder > thirtyDaysMs)) {
                    val text = if (stats.reclaimableBytes > 0) {
                        "It's been a while — Safai can free about ${Formatters.formatBytes(stats.reclaimableBytes)}"
                    } else {
                        "Run a scan to see what you can free"
                    }

                    val notif = NotificationCompat.Builder(applicationContext, NotificationChannels.CLEANUP)
                        .setSmallIcon(R.drawable.ic_w_clean)
                        .setContentTitle("Safai Monthly Reminder")
                        .setContentText(text)
                        .setAutoCancel(true)
                        .build()

                    runCatching { nm?.notify(3001, notif) }
                    settingsRepo.update { it.copy(lastReminderMs = now) }
                }
            }

            Result.success()
        } catch (e: Exception) {
            (applicationContext as? SafaiApp)?.container?.diagnosticsLogger?.logError(
                com.example.core.DiagnosticsSubsystem.WORKER,
                "Cleanup reminder worker failed",
                e
            )
            Result.failure()
        }
    }
}
