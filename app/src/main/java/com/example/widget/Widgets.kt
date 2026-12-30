package com.example.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.R
import com.example.SafaiApp
import com.example.core.Formatters
import com.example.data.repository.HomeStats
import com.example.ui.theme.GlassTokens
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object WidgetData {
    suspend fun stats(ctx: Context): HomeStats {
        val app = ctx.applicationContext as? SafaiApp
            ?: return HomeStats(
                totalBytes = 0L,
                freeBytes = 0L,
                categoryTotals = emptyMap(),
                openGroups = 0,
                reclaimableBytes = 0L,
                trashCount = 0,
                trashBytes = 0L,
                lastScanAt = null,
                totalFreedBytes = 0L,
                totalMovedToTrashBytes = 0L
            )
        return app.container.statsRepository.snapshot()
    }

    fun relative(ctx: Context, ms: Long?): String {
        if (ms == null) return ctx.getString(R.string.widget_never_scanned)
        val days = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - ms).toInt()
        return when (days) {
            0 -> ctx.getString(R.string.widget_today)
            1 -> ctx.getString(R.string.widget_yesterday)
            else -> ctx.getString(R.string.widget_days_ago, days)
        }
    }
}

fun openApp(ctx: Context, route: String) = actionStartActivity(
    Intent(ctx, MainActivity::class.java).apply {
        putExtra("route", route)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
)

class StorageWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = WidgetData.stats(context)
        val theme = resolveWidgetColors(context)
        provideContent { Content(context, s, theme) }
    }

    @Composable
    private fun Content(ctx: Context, s: HomeStats, theme: WidgetPaletteColors) {
        val usedFraction = if (s.totalBytes > 0) 1f - (s.freeBytes.toFloat() / s.totalBytes.toFloat()) else 0f
        val wide = LocalSize.current.width >= 250.dp

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(if (theme.isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light))
                .cornerRadius(GlassTokens.CardCornerRadius)
                .padding(14.dp)
                .clickable(openApp(ctx, "home")),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = ctx.getString(R.string.widget_storage_title),
                style = TextStyle(
                    color = theme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = "${(usedFraction * 100).roundToInt()}% " + ctx.getString(R.string.widget_used),
                style = TextStyle(
                    color = theme.onSurface,
                    fontSize = if (wide) 26.sp else 22.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(
                progress = usedFraction,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = theme.primary,
                backgroundColor = theme.track
            )
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = ctx.getString(R.string.widget_free, Formatters.formatBytes(s.freeBytes)),
                style = TextStyle(color = theme.onSurface, fontSize = 12.sp)
            )
            Text(
                text = when {
                    s.lastScanAt == null -> ctx.getString(R.string.widget_tap_to_scan)
                    s.trashCount > 0 -> ctx.getString(
                        R.string.widget_trash_line,
                        s.trashCount,
                        Formatters.formatBytes(s.trashBytes)
                    )
                    else -> ctx.getString(R.string.widget_duplicates_line, s.openGroups, Formatters.formatBytes(s.reclaimableBytes))
                },
                style = TextStyle(color = theme.highlight, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
    }
}

class StorageWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StorageWidget()
}

class QuickActionsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val theme = resolveWidgetColors(context)
        provideContent { Content(context, theme) }
    }

    @Composable
    private fun Content(ctx: Context, theme: WidgetPaletteColors) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(if (theme.isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light))
                .cornerRadius(GlassTokens.CardCornerRadius)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionItem(ctx, ctx.getString(R.string.widget_action_scan), R.drawable.ic_w_scan, "scan", theme, GlanceModifier.defaultWeight())
            ActionItem(ctx, ctx.getString(R.string.widget_action_duplicates), R.drawable.ic_w_copy, "duplicates", theme, GlanceModifier.defaultWeight())
            ActionItem(ctx, ctx.getString(R.string.widget_action_junk), R.drawable.ic_w_clean, "junk", theme, GlanceModifier.defaultWeight())
            ActionItem(ctx, ctx.getString(R.string.widget_action_vault), R.drawable.ic_w_storage, "private_vault", theme, GlanceModifier.defaultWeight())
        }
    }

    @Composable
    private fun ActionItem(
        ctx: Context,
        label: String,
        iconRes: Int,
        route: String,
        theme: WidgetPaletteColors,
        modifier: GlanceModifier
    ) {
        Column(
            modifier = modifier.clickable(openApp(ctx, route)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .size(46.dp)
                    .background(theme.secondaryContainer)
                    .cornerRadius(GlassTokens.RecessedCornerRadius),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(iconRes),
                    contentDescription = label,
                    colorFilter = androidx.glance.ColorFilter.tint(theme.primary),
                    modifier = GlanceModifier.size(22.dp)
                )
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = label,
                style = TextStyle(color = theme.onSurface, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
    }
}

class QuickActionsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickActionsWidget()
}

class CleanedWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 56.dp), DpSize(250.dp, 56.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = WidgetData.stats(context)
        val theme = resolveWidgetColors(context)
        provideContent { Content(context, s, theme) }
    }

    @Composable
    private fun Content(ctx: Context, s: HomeStats, theme: WidgetPaletteColors) {
        val wide = LocalSize.current.width >= 250.dp
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(if (theme.isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light))
                .cornerRadius(GlassTokens.CardCornerRadius)
                .padding(10.dp)
                .clickable(openApp(ctx, "home")),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = ctx.getString(R.string.widget_freed_so_far),
                    style = TextStyle(color = theme.onSurfaceVariant, fontSize = 10.sp)
                )
                Text(
                    text = Formatters.formatBytes(s.totalFreedBytes),
                    style = TextStyle(
                        color = theme.highlight,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                val goalBadge = if (theme.streakWeeks > 0) {
                    ctx.getString(R.string.widget_goal_compact_streak, theme.goalPercent, theme.streakWeeks)
                } else {
                    ctx.getString(R.string.widget_goal_only, theme.goalPercent)
                }
                Text(
                    text = "${WidgetData.relative(ctx, s.lastScanAt)} · $goalBadge",
                    style = TextStyle(color = theme.onSurface, fontSize = 10.sp),
                    maxLines = 1
                )
            }

            if (wide) {
                Box(
                    modifier = GlanceModifier
                        .size(40.dp)
                        .background(theme.surfaceAlt)
                        .cornerRadius(GlassTokens.RecessedCornerRadius)
                        .clickable(openApp(ctx, "scan")),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_w_scan),
                        contentDescription = ctx.getString(R.string.widget_action_scan),
                        colorFilter = androidx.glance.ColorFilter.tint(theme.primary),
                        modifier = GlanceModifier.size(20.dp)
                    )
                }
            }
        }
    }
}

class CleanedWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CleanedWidget()
}

object WidgetUpdater {
    suspend fun updateAll(ctx: Context) {
        runCatching { StorageWidget().updateAll(ctx) }
        runCatching { QuickActionsWidget().updateAll(ctx) }
        runCatching { CleanedWidget().updateAll(ctx) }
        runCatching { SafaiGlanceWidget().updateAll(ctx) }
        runCatching { HealthGaugeWidget().updateAll(ctx) }
        runCatching {
            val stats = WidgetData.stats(ctx)
            com.example.core.DynamicShortcutsManager.update(ctx, stats)
        }
    }
}
