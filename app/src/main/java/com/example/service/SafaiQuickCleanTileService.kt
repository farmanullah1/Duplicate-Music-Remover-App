package com.example.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.SafaiApp
import com.example.core.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android Quick Settings shade tile that previews reclaimable/free storage and launches
 * Safai's Smart Clean workflow in one tap.
 */
class SafaiQuickCleanTileService : TileService() {

    private var tileScope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        tileScope?.cancel()
        tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).apply {
            launch {
                updateTileStatus()
            }
        }
    }

    override fun onStopListening() {
        tileScope?.cancel()
        tileScope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            putExtra("route", "smart_clean")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val action = Runnable {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    1042,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                launchTileLegacy(launchIntent)
            }
        }

        if (isLocked && isSecure) {
            unlockAndRun(action)
        } else {
            action.run()
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchTileLegacy(launchIntent: Intent) {
        startActivityAndCollapse(launchIntent)
    }

    private suspend fun updateTileStatus() {
        val tile = qsTile ?: return
        val freeBytes = runCatching {
            StatFs(Environment.getExternalStorageDirectory().path).availableBytes
        }.getOrDefault(0L)

        val reclaimableBytes = runCatching {
            (application as? SafaiApp)?.container?.statsRepository?.snapshot()?.reclaimableBytes ?: 0L
        }.getOrDefault(0L)

        tile.state = if (reclaimableBytes > 0L) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Smart Clean"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (reclaimableBytes > 0L) {
                "${Formatters.formatBytes(reclaimableBytes)} junk"
            } else {
                "${Formatters.formatBytes(freeBytes)} free"
            }
        }
        tile.contentDescription = "Open Safai Smart Clean"
        tile.updateTile()
    }
}
