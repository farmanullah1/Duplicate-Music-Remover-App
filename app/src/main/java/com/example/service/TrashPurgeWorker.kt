package com.example.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.SafaiApp
import com.example.core.DiagnosticsSubsystem
import kotlinx.coroutines.flow.first

class TrashPurgeWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SafaiApp ?: return Result.failure()
        return try {
            val settings = app.container.settingsRepository.flow.first()
            val cutoffMs = System.currentTimeMillis() - (settings.trashRetentionDays.toLong() * 86_400_000L)
            val staleIds = app.container.database.recycleBinDao().stale(cutoffMs).map { it.id }
            if (staleIds.isNotEmpty()) {
                val summary = app.container.safeCleanupUseCase.purgeRecycleBin(
                    ids = staleIds,
                    toolSource = "AUTO_PURGE",
                    summaryTitle = "Scheduled Auto-Purge (${staleIds.size} expired item${if (staleIds.size == 1) "" else "s"})"
                )
                if (summary.succeededCount > 0) {
                    app.container.diagnosticsLogger.logInfo(
                        DiagnosticsSubsystem.WORKER,
                        "Auto-purged ${summary.succeededCount} expired Recycle Bin items (${com.example.core.Formatters.formatBytes(summary.permanentlyDeletedBytes)})"
                    )
                }
            }
            Result.success()
        } catch (e: Exception) {
            app.container.diagnosticsLogger.logError(
                DiagnosticsSubsystem.WORKER,
                "Recycle Bin auto-purge failed and will retry",
                e
            )
            Result.retry()
        }
    }
}
