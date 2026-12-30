package com.example.core

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.repository.HomeStats

/**
 * Publishes live contextual Android launcher shortcuts (long-press app icon)
 * with current duplicate, reclaimable, and Recycle Bin counts.
 * Fails silently when the launcher or OS rate-limits dynamic updates so
 * static shortcuts in res/xml/shortcuts.xml always remain available.
 */
object DynamicShortcutsManager {

    const val ID_SMART_CLEAN = "dyn_smart_clean"
    const val ID_DUPLICATES = "dyn_duplicates"
    const val ID_RECYCLE_BIN = "dyn_recycle_bin"
    const val ID_SCAN = "dyn_scan"

    fun buildLabels(context: Context, stats: HomeStats?): Map<String, Pair<String, String>> {
        val dupSets = stats?.openGroups ?: 0
        val reclaimable = stats?.reclaimableBytes ?: 0L
        val trashCount = stats?.trashCount ?: 0

        val smartShort = context.getString(R.string.shortcut_smart_clean)
        val smartLong = if (reclaimable > 0L) {
            context.getString(R.string.shortcut_dyn_smart_clean_long, Formatters.formatBytes(reclaimable))
        } else {
            context.getString(R.string.shortcut_smart_clean_long)
        }

        val dupShort = if (dupSets > 0) {
            context.getString(R.string.shortcut_dyn_dups_short, Formatters.formatCount(dupSets))
        } else {
            context.getString(R.string.widget_action_duplicates)
        }
        val dupLong = if (dupSets > 0) {
            context.getString(R.string.shortcut_dyn_dups_long, Formatters.formatCount(dupSets))
        } else {
            context.getString(R.string.shortcut_dyn_dups_empty)
        }

        val binShort = if (trashCount > 0) {
            context.getString(R.string.shortcut_dyn_bin_short, Formatters.formatCount(trashCount))
        } else {
            context.getString(R.string.shortcut_dyn_bin_empty_short)
        }
        val binLong = if (trashCount > 0) {
            context.getString(R.string.shortcut_dyn_bin_long, Formatters.formatCount(trashCount))
        } else {
            context.getString(R.string.shortcut_dyn_bin_empty_long)
        }

        val scanShort = context.getString(R.string.shortcut_scan)
        val scanLong = context.getString(R.string.shortcut_scan_long)

        return linkedMapOf(
            ID_SMART_CLEAN to (smartShort to smartLong),
            ID_DUPLICATES to (dupShort to dupLong),
            ID_RECYCLE_BIN to (binShort to binLong),
            ID_SCAN to (scanShort to scanLong)
        )
    }

    fun update(context: Context, stats: HomeStats?) {
        runCatching {
            val labels = buildLabels(context, stats)
            val maxCount = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtLeast(1)
            val routes = mapOf(
                ID_SMART_CLEAN to ("smart_clean" to R.drawable.ic_shortcut_clean),
                ID_DUPLICATES to ("duplicates" to R.drawable.ic_shortcut_copy),
                ID_RECYCLE_BIN to ("recycle_bin" to R.drawable.ic_shortcut_clean),
                ID_SCAN to ("scan" to R.drawable.ic_shortcut_scan)
            )
            val shortcuts = labels.entries.take(maxCount.coerceAtMost(4)).mapIndexed { idx, (id, pair) ->
                val (route, iconRes) = routes.getValue(id)
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra("route", route)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                ShortcutInfoCompat.Builder(context, id)
                    .setShortLabel(pair.first)
                    .setLongLabel(pair.second)
                    .setIcon(IconCompat.createWithResource(context, iconRes))
                    .setIntent(intent)
                    .setRank(idx)
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        }
    }
}
