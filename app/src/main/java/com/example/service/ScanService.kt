package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.NotificationChannels
import com.example.R
import com.example.SafaiApp
import com.example.core.StorageAccess
import com.example.data.scan.ScanPhase
import com.example.data.scan.ScanProfile
import com.example.data.scan.ScanProgress
import com.example.data.scan.ScanState
import com.example.data.scan.ScanStateHolder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

class ScanService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var scanJob: Job? = null

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "ACTION_START"
        const val ACTION_CANCEL = "ACTION_CANCEL"
        const val EXTRA_ROOT = "EXTRA_ROOT"
        const val EXTRA_FORCE_FULL = "EXTRA_FORCE_FULL"
        const val EXTRA_SCAN_PROFILE = "EXTRA_SCAN_PROFILE"
        const val EXTRA_SCAN_PRESET_ID = "EXTRA_SCAN_PRESET_ID"

        fun start(
            ctx: android.content.Context,
            root: String? = null,
            forceFull: Boolean = false,
            profile: ScanProfile = ScanProfile.FULL,
            presetId: String? = null
        ) {
            val intent = Intent(ctx, ScanService::class.java).apply {
                action = ACTION_START
                root?.let { putExtra(EXTRA_ROOT, it) }
                putExtra(EXTRA_FORCE_FULL, forceFull)
                putExtra(EXTRA_SCAN_PROFILE, profile.name)
                presetId?.let { putExtra(EXTRA_SCAN_PRESET_ID, it) }
            }
            runCatching {
                androidx.core.content.ContextCompat.startForegroundService(ctx, intent)
            }.onFailure { err ->
                ScanStateHolder.state.value = ScanState.Failed(
                    err.localizedMessage ?: "Unable to start scan service in the background."
                )
            }
        }

        fun cancel(ctx: android.content.Context) {
            if (ScanStateHolder.state.value !is ScanState.Running) {
                ScanStateHolder.state.value = ScanState.Idle
                return
            }
            val intent = Intent(ctx, ScanService::class.java).apply {
                action = ACTION_CANCEL
            }
            runCatching {
                ctx.startService(intent)
            }.onFailure {
                ScanStateHolder.state.value = ScanState.Idle
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as SafaiApp
        val scanUseCase = app.container.scanUseCase
        val settingsRepository = app.container.settingsRepository

        if (intent?.action == ACTION_CANCEL) {
            // Satisfy Android's startForeground contract in case cancellation arrived via startForegroundService.
            runCatching { startForegroundServiceWithNotification() }
            scanJob?.cancel()
            ScanStateHolder.state.value = ScanState.Idle
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val rootOverride = intent?.getStringExtra(EXTRA_ROOT)
        val forceFull = intent?.getBooleanExtra(EXTRA_FORCE_FULL, false) ?: false
        val profileName = intent?.getStringExtra(EXTRA_SCAN_PROFILE)
        val presetId = intent?.getStringExtra(EXTRA_SCAN_PRESET_ID)
        val profile = ScanProfile.entries.firstOrNull { it.name == profileName } ?: ScanProfile.FULL

        val startOk = runCatching { startForegroundServiceWithNotification() }.onFailure { err ->
            ScanStateHolder.state.value = ScanState.Failed(
                err.localizedMessage ?: "Unable to start foreground scan service."
            )
            stopSelf(startId)
        }.isSuccess
        if (!startOk) {
            return START_NOT_STICKY
        }

        scanJob?.cancel()
        scanJob = serviceScope.launch {
            val baseSettings = settingsRepository.flow.first()
            val settings = presetId?.let { id ->
                baseSettings.scanPresets.firstOrNull { it.id == id }?.applyTo(baseSettings)
            } ?: baseSettings
            val mode = StorageAccess.mode(applicationContext)

            val app = applicationContext as SafaiApp
            val diagnostics = app.container.diagnosticsLogger
            try {
                ScanStateHolder.state.value = ScanState.Running(ScanProgress())
                val summary = scanUseCase(settings, mode, rootOverride, forceFull, profile) { progress ->
                    ScanStateHolder.state.value = ScanState.Running(progress)
                    updateNotification(progress)
                }
                if (summary.unreadableFiles > 0) {
                    diagnostics.logWarning(
                        com.example.core.DiagnosticsSubsystem.SCAN,
                        "Completed scan with ${summary.unreadableFiles} unreadable files",
                        "Scanned ${summary.filesScanned} files, ${summary.groupsFound} groups"
                    )
                } else {
                    diagnostics.logInfo(
                        com.example.core.DiagnosticsSubsystem.SCAN,
                        "Scan finished: ${summary.filesScanned} files, ${summary.groupsFound} duplicate groups"
                    )
                }
                ScanStateHolder.state.value = ScanState.Finished(
                    groups = summary.groupsFound,
                    reclaimableBytes = summary.reclaimableBytes,
                    filesScanned = summary.filesScanned,
                    unreadable = summary.unreadableFiles
                )
            } catch (e: CancellationException) {
                diagnostics.logInfo(com.example.core.DiagnosticsSubsystem.SCAN, "Scan cancelled by user")
                ScanStateHolder.state.value = ScanState.Idle
            } catch (e: Exception) {
                val msg = e.message ?: "Scan failed unexpectedly"
                diagnostics.logError(com.example.core.DiagnosticsSubsystem.SCAN, msg, e)
                ScanStateHolder.state.value = ScanState.Failed(msg)
            } finally {
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun startForegroundServiceWithNotification() {
        val initialNotif = buildNotification(ScanProgress())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initialNotif)
        }
    }

    private fun updateNotification(progress: ScanProgress) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification(progress))
        }
    }

    private fun buildNotification(progress: ScanProgress) =
        NotificationCompat.Builder(this, NotificationChannels.SCAN_PROGRESS)
            .setSmallIcon(R.drawable.ic_w_scan)
            .setContentTitle(getString(R.string.shortcut_scan_long))
            .setContentText(
                if (progress.total > 0) {
                    "Scanning… ${progress.processed} / ${progress.total} files"
                } else {
                    "Scanning storage…"
                }
            )
            .setProgress(progress.total, progress.processed, progress.total == 0)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).apply {
                        putExtra("route", "home")
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                0,
                getString(R.string.home_cancel),
                PendingIntent.getService(
                    this,
                    1,
                    Intent(this, ScanService::class.java).apply { action = ACTION_CANCEL },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    override fun onTimeout(startId: Int, fgsType: Int) {
        scanJob?.cancel(CancellationException("Foreground service dataSync time limit reached"))
        ScanStateHolder.state.value = ScanState.Failed("Scan paused because the system scan time limit was reached.")
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf(startId)
        super.onTimeout(startId, fgsType)
    }

    override fun onDestroy() {
        scanJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
