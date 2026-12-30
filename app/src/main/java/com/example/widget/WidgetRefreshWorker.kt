package com.example.widget

import android.content.Context
import android.os.PowerManager
import androidx.glance.appwidget.GlanceAppWidgetManager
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
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isPowerSaveMode == true) {
                return Result.success()
            }

            val manager = GlanceAppWidgetManager(applicationContext)
            val totalPinned = manager.getGlanceIds(StorageWidget::class.java).size +
                manager.getGlanceIds(QuickActionsWidget::class.java).size +
                manager.getGlanceIds(CleanedWidget::class.java).size +
                manager.getGlanceIds(SafaiGlanceWidget::class.java).size +
                manager.getGlanceIds(HealthGaugeWidget::class.java).size

            if (totalPinned == 0) {
                return Result.success()
            }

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
