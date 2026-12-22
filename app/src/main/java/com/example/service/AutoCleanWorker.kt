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
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.core.ProtectedPathMatcher
import com.example.core.StorageAccess
import com.example.domain.model.JunkKind
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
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
            var stagedBytes = 0L
            var removedCount = 0
            var failedCount = 0
            val protected = settings.protectedFolders
            val safeCleanup = app.container.safeCleanupUseCase

            if (settings.autoCleanWeekly) {
                val cutoffMs = System.currentTimeMillis() - (settings.trashRetentionDays.toLong() * 86_400_000L)
                val staleIds = app.container.database.recycleBinDao().stale(cutoffMs).map { it.id }
                if (staleIds.isNotEmpty()) {
                    val purgeSummary = safeCleanup.purgeRecycleBin(
                        ids = staleIds,
                        toolSource = "AUTO_PURGE",
                        summaryTitle = "Weekly Auto-Purge (${staleIds.size} expired item${if (staleIds.size == 1) "" else "s"})"
                    )
                    freedBytes += purgeSummary.permanentlyDeletedBytes
                    removedCount += purgeSummary.succeededCount
                }

                val hasWritableSaf = StorageAccess.persistedSafGrants(applicationContext).any { it.isWritePermitted }
                if (StorageAccess.mode(applicationContext) == StorageAccess.Mode.FULL || hasWritableSaf) {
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
                        val permCandidates = mutableListOf<CleanupCandidate>()
                        val trashCandidates = mutableListOf<CleanupCandidate>()

                        for (cat in categories) {
                            if (cat.kind !in enabledKinds) continue
                            val mediaCategory = when (cat.kind) {
                                JunkKind.APK_INSTALLER -> MediaCategory.APK
                                JunkKind.THUMBNAILS -> MediaCategory.IMAGE
                                JunkKind.TEMP_LOG -> MediaCategory.DOCUMENT
                                else -> MediaCategory.OTHER
                            }
                            for (item in cat.items) {
                                if (!item.canDelete || ProtectedPathMatcher.isProtected(item.path, protected)) continue
                                if (cat.kind == JunkKind.APK_INSTALLER && (now - item.modifiedMs) < apkMinAgeMs) {
                                    continue
                                }
                                val f = File(item.path)
                                val cand = CleanupCandidate(
                                    file = MediaFile(
                                        path = item.path,
                                        name = f.name.ifBlank { cat.kind.name },
                                        sizeBytes = item.sizeBytes,
                                        modifiedMs = item.modifiedMs,
                                        category = mediaCategory,
                                        mime = null,
                                        extension = item.path.substringAfterLast('.', "").lowercase(),
                                        uri = item.uri
                                    ),
                                    isDirectory = item.isDir,
                                    skipModifiedCheck = true
                                )
                                if (cat.kind == JunkKind.APK_INSTALLER) {
                                    trashCandidates.add(cand)
                                } else {
                                    permCandidates.add(cand)
                                }
                            }
                        }

                        if (permCandidates.isNotEmpty()) {
                            val permRes = safeCleanup.execute(
                                action = CleanupAction.DELETE_PERMANENT,
                                toolSource = "AUTO_CLEAN",
                                summaryTitle = "Weekly Auto-Clean (${permCandidates.size} ephemeral items)",
                                candidates = permCandidates
                            )
                            freedBytes += permRes.permanentlyDeletedBytes
                            removedCount += permRes.succeededCount
                            failedCount += permRes.failedMessages.size
                        }

                        if (trashCandidates.isNotEmpty()) {
                            val trashRes = safeCleanup.execute(
                                action = CleanupAction.MOVE_TO_TRASH,
                                toolSource = "AUTO_CLEAN",
                                summaryTitle = "Weekly Auto-Clean (${trashCandidates.size} old APKs to Trash)",
                                candidates = trashCandidates
                            )
                            stagedBytes += trashRes.movedToTrashBytes
                            removedCount += trashRes.succeededCount
                            failedCount += trashRes.failedMessages.size
                        }
                    }

                    val quickDays = settings.autoCleanQuickFoldersDays
                    if (quickDays in 7..365) {
                        runCatching {
                            val quickItems = app.container.quickFolderScanner.scan().items
                                .filter { it.canDelete && it.ageDays >= quickDays && !ProtectedPathMatcher.isProtected(it.file.path, protected) }
                            if (quickItems.isNotEmpty()) {
                                val quickRes = safeCleanup.execute(
                                    action = CleanupAction.MOVE_TO_TRASH,
                                    toolSource = "AUTO_CLEAN",
                                    summaryTitle = "Weekly Auto-Clean · Stale Folders (${quickItems.size})",
                                    candidates = quickItems.map { CleanupCandidate(file = it.file) }
                                )
                                stagedBytes += quickRes.movedToTrashBytes
                                removedCount += quickRes.succeededCount
                                failedCount += quickRes.failedMessages.size
                            }
                        }.onFailure { err ->
                            if (err is CancellationException) throw err
                            diagnostics.logWarning(
                                DiagnosticsSubsystem.WORKER,
                                "Auto-clean quick folders skipped",
                                err.localizedMessage
                            )
                        }
                    }

                    // Evaluate user-defined Smart Clean rules opted into weekly auto-clean
                    runCatching {
                        if (settings.autoCleanRequireRuleApproval) {
                            val digest = app.container.smartRulesRepository.buildAutoCleanDigest(persist = true)
                            if (digest.hasMatches) {
                                RulePreviewAlerts.postPreviewNotification(applicationContext, digest)
                            } else {
                                RulePreviewAlerts.cancelPreviewNotification(applicationContext)
                            }
                        } else {
                            val customRules = app.container.smartRulesRepository.enabledAutoCleanRules()
                            for (rule in customRules) {
                                val outcome = app.container.smartRulesRepository.executeRule(rule)
                                if (rule.actionType == com.example.data.rules.RuleActionType.DELETE_PERMANENT.name) {
                                    freedBytes += outcome.bytesProcessed
                                } else {
                                    stagedBytes += outcome.bytesProcessed
                                }
                                removedCount += outcome.movedOrDeletedCount
                                failedCount += outcome.failedCount
                            }
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        diagnostics.logWarning(
                            DiagnosticsSubsystem.WORKER,
                            "Auto-clean custom rules skipped",
                            err.localizedMessage
                        )
                    }
                }

                settingsRepo.update {
                    it.copy(
                        lastAutoCleanAtMs = System.currentTimeMillis(),
                        lastAutoCleanBytes = freedBytes + stagedBytes
                    )
                }

                diagnostics.logInfo(
                    DiagnosticsSubsystem.WORKER,
                    "Weekly auto-clean completed: $removedCount items (${Formatters.formatBytes(freedBytes)} freed, ${Formatters.formatBytes(stagedBytes)} staged to Trash)",
                    if (failedCount > 0) "$failedCount items skipped due to access restrictions" else null
                )
                runCatching {
                    WidgetUpdater.updateAll(applicationContext)
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    diagnostics.logWarning(
                        DiagnosticsSubsystem.WORKER,
                        "Widget refresh after auto-clean skipped",
                        err.localizedMessage
                    )
                }
            }

            val updatedSettings = settingsRepo.flow.first()
            val shouldNotify = (updatedSettings.autoCleanWeekly && (removedCount > 0 || freedBytes > 0L || stagedBytes > 0L)) ||
                updatedSettings.weeklyDigestEnabled
            if (shouldNotify) {
                val stats = app.container.statsRepository.snapshot()
                val intent = Intent(applicationContext, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_ROUTE, if (stats.reclaimableBytes > 0L) "duplicates" else "junk")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    applicationContext,
                    2002,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val nm = applicationContext.getSystemService(NotificationManager::class.java)
                val title = if (updatedSettings.autoCleanWeekly && (removedCount > 0 || freedBytes > 0L || stagedBytes > 0L)) {
                    "Safai Weekly Auto-Clean & Digest"
                } else {
                    "Safai Weekly Storage Digest"
                }
                val goalPct = if (updatedSettings.storageSavingsGoalBytes > 0L) {
                    ((updatedSettings.weeklyGoalProgressBytes * 100L) / updatedSettings.storageSavingsGoalBytes)
                        .coerceIn(0L, 100L).toInt()
                } else 0
                val summaryText = buildString {
                    if (freedBytes > 0L && stagedBytes > 0L) {
                        append("Freed ${Formatters.formatBytes(freedBytes)} · Moved ${Formatters.formatBytes(stagedBytes)} to Trash")
                    } else if (freedBytes > 0L) {
                        append("Cleaned $removedCount items (${Formatters.formatBytes(freedBytes)} freed)")
                    } else if (stagedBytes > 0L) {
                        append("Moved $removedCount items (${Formatters.formatBytes(stagedBytes)}) to Recycle Bin")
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
                val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        applicationContext,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                if (canNotify) {
                    runCatching { nm?.notify(2002, notif) }
                }
            }

            Result.success()
        } catch (ce: CancellationException) {
            throw ce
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
