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
            val purged = app.container.recycleBinManager.autoPurge(settings.trashRetentionDays)
            if (purged > 0) {
                app.container.diagnosticsLogger.logInfo(
                    DiagnosticsSubsystem.WORKER,
                    "Auto-purged $purged expired Recycle Bin items"
                )
                runCatching { com.example.widget.WidgetUpdater.updateAll(applicationContext) }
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
