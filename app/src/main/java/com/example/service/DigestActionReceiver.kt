package com.example.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.SafaiApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Non-exported receiver handling safe, non-destructive digest notification actions.
 * Only cancels notifications and snoozes reminder timestamps; never touches user files.
 */
class DigestActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != StorageDigestPolicy.ACTION_SNOOZE_DIGEST) return

        val nm = context.getSystemService(NotificationManager::class.java)
        runCatching {
            nm?.cancel(StorageDigestPolicy.NOTIFICATION_ID_WEEKLY_DIGEST)
            nm?.cancel(StorageDigestPolicy.NOTIFICATION_ID_MONTHLY_REMINDER)
        }

        val app = context.applicationContext as? SafaiApp ?: return
        val now = System.currentTimeMillis()
        val snoozedWeek = StorageDigestPolicy.snoozedWeekIndex(now)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.settingsRepository.update { current ->
                    current.copy(
                        lastDigestWeekIndex = maxOf(current.lastDigestWeekIndex, snoozedWeek),
                        lastReminderMs = maxOf(current.lastReminderMs, now)
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                app.container.diagnosticsLogger.logWarning(
                    com.example.core.DiagnosticsSubsystem.WORKER,
                    "Could not persist digest snooze: ${e.localizedMessage ?: "error"}"
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
