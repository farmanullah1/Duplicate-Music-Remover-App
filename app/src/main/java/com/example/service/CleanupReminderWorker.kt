package com.example.service

import android.Manifest
import android.app.Notification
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
import com.example.data.settings.AppSettings
import com.example.data.settings.CustomizationDefaults
import kotlinx.coroutines.CancellationException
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
            if (CustomizationDefaults.isNotificationSuppressedByQuietHours(settings)) {
                return Result.success()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return Result.success()
            }

            val stats = statsRepo.snapshot()
            val now = System.currentTimeMillis()
            val nm = applicationContext.getSystemService(NotificationManager::class.java)

            // 1. Weekly Storage Digest & Streak Notification with non-destructive quick actions
            val currentWeekIndex = StorageDigestPolicy.weekIndex(now)
            if (StorageDigestPolicy.shouldSendWeeklyDigest(settings, now)) {
                val weekReclaimed = if (settings.weeklyGoalWeekIndex == currentWeekIndex) {
                    settings.weeklyGoalProgressBytes
                } else {
                    0L
                }
                val body = StorageDigestPolicy.formatWeeklyBody(
                    context = applicationContext,
                    settings = settings,
                    weekReclaimedBytes = weekReclaimed,
                    reclaimableBytes = stats.reclaimableBytes
                )
                val digestNotif = StorageDigestPolicy.buildWeeklyDigestNotification(applicationContext, body)
                val posted = if (nm != null) {
                    runCatching {
                        nm.notify(StorageDigestPolicy.NOTIFICATION_ID_WEEKLY_DIGEST, digestNotif)
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
                if (posted) {
                    settingsRepo.update { it.copy(lastDigestWeekIndex = currentWeekIndex) }
                }
            }

            // 2. 30-day Stale Scan Reminder with non-destructive quick actions
            val lastScan = stats.lastScanAt ?: 0L
            if (StorageDigestPolicy.shouldSendMonthlyReminder(settings, lastScan, now)) {
                val text = if (stats.reclaimableBytes > 0) {
                    applicationContext.getString(
                        R.string.digest_monthly_reclaimable,
                        Formatters.formatBytes(stats.reclaimableBytes)
                    )
                } else {
                    applicationContext.getString(R.string.digest_monthly_scan)
                }
                val notif = StorageDigestPolicy.buildMonthlyReminderNotification(applicationContext, text)
                val posted = if (nm != null) {
                    runCatching {
                        nm.notify(StorageDigestPolicy.NOTIFICATION_ID_MONTHLY_REMINDER, notif)
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
                if (posted) {
                    settingsRepo.update { it.copy(lastReminderMs = now) }
                }
            }

            // 3. Offline Encrypted Vault Backup Reminder (strictly VISIBILITY_SECRET, never reveals counts)
            if (settings.alertVaultBackupEnabled && settings.vaultBackupReminderDays > 0) {
                val vaultCount = app.container.database.vaultDao().count().first()
                if (VaultBackupReminderPolicy.shouldNotify(settings, vaultCount, now)) {
                    val disguised = settings.vaultDisguiseEnabled && !settings.vaultPinHash.isNullOrBlank()
                    val notif = VaultBackupReminderPolicy.buildNotification(applicationContext, disguised)
                    val posted = if (nm != null) {
                        runCatching {
                            nm.notify(VaultBackupReminderPolicy.NOTIFICATION_ID_VAULT_BACKUP, notif)
                            true
                        }.getOrDefault(false)
                    } else {
                        false
                    }
                    if (posted) {
                        settingsRepo.update { it.copy(lastVaultBackupReminderNotifiedAtMs = now) }
                    }
                }
            }

            Result.success()
        } catch (ce: CancellationException) {
            throw ce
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

internal object StorageDigestPolicy {
    const val NOTIFICATION_ID_MONTHLY_REMINDER = 3001
    const val NOTIFICATION_ID_WEEKLY_DIGEST = 3002
    const val ACTION_SNOOZE_DIGEST = "com.example.action.SNOOZE_DIGEST"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val WEEK_MS = 7L * 24L * 3600L * 1000L
    const val THIRTY_DAYS_MS = 30L * 86_400_000L

    fun weekIndex(nowMs: Long): Long = nowMs / WEEK_MS

    fun snoozedWeekIndex(nowMs: Long): Long = weekIndex(nowMs) + 1L

    fun shouldSendWeeklyDigest(settings: AppSettings, nowMs: Long): Boolean {
        if (!settings.weeklyDigestEnabled) return false
        val currentWeek = weekIndex(nowMs)
        return settings.lastDigestWeekIndex <= 0L || currentWeek > settings.lastDigestWeekIndex
    }

    fun shouldSendMonthlyReminder(settings: AppSettings, lastScanMs: Long, nowMs: Long): Boolean {
        if (!settings.cleanupReminder) return false
        return (nowMs - lastScanMs > THIRTY_DAYS_MS) && (nowMs - settings.lastReminderMs > THIRTY_DAYS_MS)
    }

    fun formatWeeklyBody(
        context: Context,
        settings: AppSettings,
        weekReclaimedBytes: Long,
        reclaimableBytes: Long
    ): String {
        val streakLine = if (settings.cleanupStreakWeeks > 0) {
            context.getString(
                R.string.digest_streak_active,
                settings.cleanupStreakWeeks,
                maxOf(settings.bestStreakWeeks, settings.cleanupStreakWeeks)
            )
        } else {
            context.getString(R.string.digest_streak_start)
        }
        return buildString {
            if (weekReclaimedBytes > 0L) {
                append(context.getString(R.string.digest_reclaimed_prefix, Formatters.formatBytes(weekReclaimedBytes)))
            }
            if (reclaimableBytes > 0L) {
                append(context.getString(R.string.digest_ready_smart_clean, Formatters.formatBytes(reclaimableBytes)))
            } else {
                append(context.getString(R.string.digest_quick_check))
            }
            append(streakLine)
        }
    }

    private fun routePendingIntent(context: Context, requestCode: Int, route: String): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, route)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun snoozePendingIntent(context: Context, requestCode: Int, notificationId: Int): PendingIntent {
        val intent = Intent(context, DigestActionReceiver::class.java).apply {
            action = ACTION_SNOOZE_DIGEST
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildWeeklyDigestNotification(context: Context, body: String): Notification {
        val contentIntent = routePendingIntent(context, NOTIFICATION_ID_WEEKLY_DIGEST, "smart_clean")
        val photoAuditIntent = routePendingIntent(context, NOTIFICATION_ID_WEEKLY_DIGEST + 10, "photo_audit")
        val snoozeIntent = snoozePendingIntent(context, NOTIFICATION_ID_WEEKLY_DIGEST + 20, NOTIFICATION_ID_WEEKLY_DIGEST)

        return NotificationCompat.Builder(context, NotificationChannels.CLEANUP)
            .setSmallIcon(R.drawable.ic_w_clean)
            .setContentTitle(context.getString(R.string.digest_notif_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .addAction(0, context.getString(R.string.digest_action_smart_clean), contentIntent)
            .addAction(0, context.getString(R.string.digest_action_photo_audit), photoAuditIntent)
            .addAction(0, context.getString(R.string.digest_action_snooze_7d), snoozeIntent)
            .setAutoCancel(true)
            .build()
    }

    fun buildMonthlyReminderNotification(context: Context, body: String): Notification {
        val contentIntent = routePendingIntent(context, NOTIFICATION_ID_MONTHLY_REMINDER, "smart_clean")
        val photoAuditIntent = routePendingIntent(context, NOTIFICATION_ID_MONTHLY_REMINDER + 10, "photo_audit")
        val snoozeIntent = snoozePendingIntent(context, NOTIFICATION_ID_MONTHLY_REMINDER + 20, NOTIFICATION_ID_MONTHLY_REMINDER)

        return NotificationCompat.Builder(context, NotificationChannels.CLEANUP)
            .setSmallIcon(R.drawable.ic_w_clean)
            .setContentTitle(context.getString(R.string.digest_monthly_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .addAction(0, context.getString(R.string.digest_action_smart_clean), contentIntent)
            .addAction(0, context.getString(R.string.digest_action_photo_audit), photoAuditIntent)
            .addAction(0, context.getString(R.string.digest_action_snooze_7d), snoozeIntent)
            .setAutoCancel(true)
            .build()
    }
}

internal object VaultBackupReminderPolicy {
    const val NOTIFICATION_ID_VAULT_BACKUP = 3003
    private const val DAY_MS = 86_400_000L

    fun shouldNotify(
        settings: AppSettings,
        vaultItemCount: Int,
        nowMs: Long
    ): Boolean {
        if (vaultItemCount <= 0) return false
        if (!settings.isVaultBackupOverdue(nowMs)) return false
        val cadenceMs = settings.vaultBackupReminderDays.toLong() * DAY_MS
        if (cadenceMs <= 0L) return false
        val lastNotified = settings.lastVaultBackupReminderNotifiedAtMs
        return lastNotified <= 0L || (nowMs - lastNotified) >= cadenceMs
    }

    fun resolveCopy(context: Context, isDisguised: Boolean): Pair<String, String> =
        if (isDisguised) {
            context.getString(R.string.vault_backup_notif_discreet_title) to
                context.getString(R.string.vault_backup_notif_discreet_body)
        } else {
            context.getString(R.string.vault_backup_notif_title) to
                context.getString(R.string.vault_backup_notif_body)
        }

    fun buildNotification(context: Context, isDisguised: Boolean): Notification {
        val (title, body) = resolveCopy(context, isDisguised)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, "private_vault")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_VAULT_BACKUP,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, NotificationChannels.CLEANUP)
            .setSmallIcon(R.drawable.ic_w_clean)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .build()
    }
}
