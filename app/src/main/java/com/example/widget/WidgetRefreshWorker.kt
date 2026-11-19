package com.example.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.SafaiApp
import com.example.core.DiagnosticsSubsystem

class WidgetRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            WidgetUpdater.updateAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            (applicationContext as? SafaiApp)?.container?.diagnosticsLogger?.logWarning(
                DiagnosticsSubsystem.WORKER,
                "Home widget refresh failed",
                e.localizedMessage
            )
            Result.retry()
        }
    }
}
