package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.NotificationChannels
import com.example.R
import com.example.SafaiApp
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.core.ProtectedPathMatcher
import com.example.core.StorageAccess
import com.example.domain.model.JunkKind
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.concurrent.TimeUnit

class AutoCleanWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SafaiApp ?: return Result.failure()
        val diagnostics = app.container.diagnosticsLogger
        return try {
            val settingsRepo = app.container.settingsRepository
            val settings = settingsRepo.flow.first()
            if (!settings.autoCleanWeekly && !settings.weeklyDigestEnabled) {
                return Result.success()
            }

            var freedBytes = 0L
            var removedCount = 0
            var failedCount = 0
            val protected = settings.protectedFolders

            if (settings.autoCleanWeekly) {
                val purgedCount = app.container.recycleBinManager.autoPurge(settings.trashRetentionDays)
                removedCount += purgedCount

                if (StorageAccess.mode(applicationContext) == StorageAccess.Mode.FULL) {
                    val enabledKinds = buildSet {
                        if (settings.autoCleanTempLogs) add(JunkKind.TEMP_LOG)
                        if (settings.autoCleanThumbnails) add(JunkKind.THUMBNAILS)
                        if (settings.autoCleanEmptyItems) {
                            add(JunkKind.EMPTY_FOLDER)
                            add(JunkKind.EMPTY_FILE)
                        }
                        if (settings.autoCleanOldApks) add(JunkKind.APK_INSTALLER)
                    }
                    if (enabledKinds.isNotEmpty()) {
                        val apkMinAgeMs = TimeUnit.DAYS.toMillis(settings.autoCleanOldApksDays.coerceAtLeast(1).toLong())
                        val now = System.currentTimeMillis()
                        val categories = app.container.junkScanner.scan(settings) { }
                        for (cat in categories) {
                            if (cat.kind in enabledKinds) {
                                for (item in cat.items) {
                                    if (ProtectedPathMatcher.isProtected(item.path, protected)) continue
                                    if (cat.kind == JunkKind.APK_INSTALLER && (now - item.modifiedMs) < apkMinAgeMs) {
                                        continue
                                    }
                                    runCatching {
                                        val f = File(item.path)
                                        if (f.exists()) {
                                            val size = item.sizeBytes
                                            val deleted = if (item.isDir) f.deleteRecursively() else f.delete()
                                            if (deleted) {
                                                freedBytes += size
                                                removedCount++
                                            } else {
                                                failedCount++
                                            }
                                        }
                                    }.onFailure { err ->
                                        failedCount++
                                        diagnostics.logWarning(
                                            DiagnosticsSubsystem.WORKER,
                                            "Auto-clean skipped ${File(item.path).name}",
                                            err.localizedMessage
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Stale quick folders rule when autoCleanOldApks / stale age rule applies
                    val quickDays = settings.autoCleanQuickFoldersDays
                    if (quickDays in 7..365) {
                        runCatching {
                            val quickItems = app.container.quickFolderScanner.scan().items
                            for (q in quickItems) {
                                if (q.ageDays >= quickDays && !ProtectedPathMatcher.isProtected(q.file.path, protected)) {
                                    val f = File(q.file.path)
                                    if (f.exists() && f.isFile && f.delete()) {
                                        freedBytes += q.file.sizeBytes
                                        removedCount++
                                    }
                                }
                            }
                        }.onFailure { err ->
                            diagnostics.logWarning(
                                DiagnosticsSubsystem.WORKER,
                                "Auto-clean quick folders skipped",
                                err.localizedMessage
                            )
                        }
                    }
                    // Evaluate user-defined Smart Clean rules opted into weekly auto-clean
                    runCatching {
                        val customRules = app.container.smartRulesRepository.enabledAutoCleanRules()
                        for (rule in customRules) {
                            val outcome = app.container.smartRulesRepository.executeRule(rule)
                            freedBytes += outcome.bytesProcessed
                            removedCount += outcome.movedOrDeletedCount
                            failedCount += outcome.failedCount
                        }
                    }.onFailure { err ->
                        diagnostics.logWarning(
                            DiagnosticsSubsystem.WORKER,
                            "Auto-clean custom rules skipped",
                            err.localizedMessage
                        )
                    }
                }

                if (freedBytes > 0L) {
                    val sessionDao = app.container.database.scanSessionDao()
                    val latest = sessionDao.latestSnapshot()
                    if (latest != null) {
                        sessionDao.update(latest.copy(freedBytes = latest.freedBytes + freedBytes))
                    }
                    settingsRepo.recordFreedTowardGoal(freedBytes)
                }

                settingsRepo.update {
                    it.copy(
                        lastAutoCleanAtMs = System.currentTimeMillis(),
                        lastAutoCleanBytes = freedBytes
                    )
                }

                diagnostics.logInfo(
                    DiagnosticsSubsystem.WORKER,
                    "Weekly auto-clean completed: $removedCount removed (${Formatters.formatBytes(freedBytes)})",
                    if (failedCount > 0) "$failedCount items skipped due to access restrictions" else null
                )
                WidgetUpdater.updateAll(applicationContext)
            }

            val updatedSettings = settingsRepo.flow.first()
            val shouldNotify = (updatedSettings.autoCleanWeekly && (removedCount > 0 || freedBytes > 0L)) ||
                updatedSettings.weeklyDigestEnabled
            if (shouldNotify) {
                val stats = app.container.statsRepository.snapshot()
                val intent = Intent(applicationContext, MainActivity::class.java).apply {
                    putExtra("route", if (stats.reclaimableBytes > 0L) "duplicates" else "junk")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    applicationContext,
                    2002,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val nm = applicationContext.getSystemService(NotificationManager::class.java)
                val title = if (updatedSettings.autoCleanWeekly && (removedCount > 0 || freedBytes > 0L)) {
                    "Safai Weekly Auto-Clean & Digest"
                } else {
                    "Safai Weekly Storage Digest"
                }
                val goalPct = if (updatedSettings.storageSavingsGoalBytes > 0L) {
                    ((updatedSettings.weeklyGoalProgressBytes * 100L) / updatedSettings.storageSavingsGoalBytes)
                        .coerceIn(0L, 100L).toInt()
                } else 0
                val summaryText = buildString {
                    if (freedBytes > 0L) {
                        append("Cleaned $removedCount items (${Formatters.formatBytes(freedBytes)} freed)")
                    } else if (removedCount > 0) {
                        append("Purged $removedCount expired Recycle Bin items")
                    } else {
                        append("Storage hygiene check complete")
                    }
                    if (stats.reclaimableBytes > 0L) {
                        append(" · ${Formatters.formatBytes(stats.reclaimableBytes)} duplicates ready")
                    }
                    append(" · Goal $goalPct%")
                    if (updatedSettings.cleanupStreakWeeks > 0) {
                        append(" (${updatedSettings.cleanupStreakWeeks}w streak)")
                    }
                }
                val notif = NotificationCompat.Builder(applicationContext, NotificationChannels.CLEANUP)
                    .setSmallIcon(R.drawable.ic_w_clean)
                    .setContentTitle(title)
                    .setContentText(summaryText)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build()
                nm?.notify(2002, notif)
            }

            Result.success()
        } catch (e: Exception) {
            diagnostics.logError(
                DiagnosticsSubsystem.WORKER,
                "Weekly auto-clean failed and will retry",
                e
            )
            Result.retry()
        }
    }
}
