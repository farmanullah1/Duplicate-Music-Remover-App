package com.example.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.SafaiApp
import com.example.core.Formatters
import com.example.core.StorageVolumeStats
import kotlinx.coroutines.CancellationException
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
        val freeBytes = StorageVolumeStats.availableBytes(this, defaultFreeBytes = 0L)

        val reclaimableBytes = runCatching {
            (application as? SafaiApp)?.container?.statsRepository?.snapshot()?.reclaimableBytes ?: 0L
        }.onFailure { if (it is CancellationException) throw it }.getOrDefault(0L)

        tile.state = if (reclaimableBytes > 0L) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.qs_tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (reclaimableBytes > 0L) {
                getString(R.string.qs_tile_subtitle_reclaimable, Formatters.formatBytes(reclaimableBytes))
            } else {
                getString(R.string.qs_tile_subtitle_free, Formatters.formatBytes(freeBytes))
            }
        }
        tile.contentDescription = getString(R.string.qs_tile_content_desc)
        tile.updateTile()
    }
}
