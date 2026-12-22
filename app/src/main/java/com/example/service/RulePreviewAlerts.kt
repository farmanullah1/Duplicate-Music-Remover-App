package com.example.service

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.NotificationChannels
import com.example.R
import com.example.SafaiApp
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.data.rules.ApprovedSafeRulesResult
import com.example.data.rules.RulePreviewDigest
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException

object RulePreviewAlerts {
    const val NOTIFICATION_ID_PREVIEW = 2003
    const val NOTIFICATION_ID_APPROVED = 2004
    const val ACTION_APPROVE_SAFE_RULES = "com.aistudio.duplicatemusic.remover.action.APPROVE_SAFE_RULES"
    const val EXTRA_DIGEST_ID = "digest_id"

    fun canPostNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    fun cancelPreviewNotification(context: Context) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID_PREVIEW)
        }
    }

    fun formatPreviewBody(context: Context, digest: RulePreviewDigest): String = when {
        digest.safeFileCount > 0 && digest.permanentFileCount > 0 -> context.getString(
            R.string.rules_notif_preview_body_mixed,
            digest.safeFileCount,
            Formatters.formatBytes(digest.safeBytes),
            digest.permanentFileCount,
            Formatters.formatBytes(digest.permanentBytes)
        )
        digest.safeFileCount > 0 -> context.getString(
            R.string.rules_notif_preview_body_safe,
            digest.safeRuleCount.coerceAtLeast(1),
            digest.safeFileCount,
            Formatters.formatBytes(digest.safeBytes)
        )
        else -> context.getString(
            R.string.rules_notif_preview_body_perm_only,
            digest.permanentFileCount,
            Formatters.formatBytes(digest.permanentBytes)
        )
    }

    fun postPreviewNotification(context: Context, digest: RulePreviewDigest): Boolean {
        if (!digest.hasMatches || !canPostNotifications(context)) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false

        val reviewIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_ROUTE, "smart_rules")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val reviewPi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_PREVIEW,
            reviewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = formatPreviewBody(context, digest)
        val builder = NotificationCompat.Builder(context, NotificationChannels.CLEANUP)
            .setSmallIcon(R.drawable.ic_w_clean)
            .setContentTitle(context.getString(R.string.rules_notif_preview_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(reviewPi)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.rules_notif_action_review), reviewPi)

        // Only expose direct notification approval when Recycle Bin rules matched.
        // Permanent-delete rules are never executed from a notification action.
        if (digest.safeFileCount > 0 && digest.digestId > 0L) {
            val approveIntent = Intent(context, RuleApprovalReceiver::class.java).apply {
                action = ACTION_APPROVE_SAFE_RULES
                putExtra(EXTRA_DIGEST_ID, digest.digestId)
            }
            val approvePi = PendingIntent.getBroadcast(
                context,
                NOTIFICATION_ID_APPROVED,
                approveIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, context.getString(R.string.rules_notif_action_approve_safe), approvePi)
        }

        return runCatching {
            nm.notify(NOTIFICATION_ID_PREVIEW, builder.build())
            true
        }.getOrDefault(false)
    }

    fun postApprovedNotification(context: Context, result: ApprovedSafeRulesResult) {
        if (!canPostNotifications(context)) return
        if (result.movedCount <= 0 && result.remainingPermanentRuleCount <= 0) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val body = buildString {
            if (result.movedCount > 0) {
                append(
                    context.getString(
                        R.string.rules_notif_approved_body,
                        result.movedCount,
                        Formatters.formatBytes(result.bytesMoved)
                    )
                )
            }
            if (result.remainingPermanentRuleCount > 0) {
                if (isNotEmpty()) append(' ')
                append(context.getString(R.string.rules_notif_approved_perm_note))
            }
        }
        val reviewIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_ROUTE, if (result.remainingPermanentRuleCount > 0) "smart_rules" else "recycle_bin")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_APPROVED + 1,
            reviewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, NotificationChannels.CLEANUP)
            .setSmallIcon(R.drawable.ic_w_clean)
            .setContentTitle(context.getString(R.string.rules_notif_approved_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID_APPROVED, notif) }
    }
}

class RuleApprovalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != RulePreviewAlerts.ACTION_APPROVE_SAFE_RULES) return
        val digestId = intent.getLongExtra(RulePreviewAlerts.EXTRA_DIGEST_ID, 0L)
        RulePreviewAlerts.cancelPreviewNotification(context)
        if (digestId <= 0L) return

        val request = OneTimeWorkRequestBuilder<SafeRuleApprovalWorker>()
            .setInputData(workDataOf(RulePreviewAlerts.EXTRA_DIGEST_ID to digestId))
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "safai_approve_safe_rules_$digestId",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}

class SafeRuleApprovalWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? SafaiApp ?: return Result.failure()
        val digestId = inputData.getLong(RulePreviewAlerts.EXTRA_DIGEST_ID, 0L)
        if (digestId <= 0L) return Result.success()
        return try {
            RulePreviewAlerts.cancelPreviewNotification(applicationContext)
            val result = app.container.smartRulesRepository.executeApprovedSafeRules(digestId)
            RulePreviewAlerts.postApprovedNotification(applicationContext, result)
            runCatching {
                WidgetUpdater.updateAll(applicationContext)
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            app.container.diagnosticsLogger.logError(
                DiagnosticsSubsystem.WORKER,
                "Approved safe rule execution failed",
                e
            )
            Result.failure()
        }
    }
}
