package com.example.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.R
import com.example.SafaiApp
import com.example.core.Formatters
import com.example.core.StorageVolumeStats
import com.example.data.settings.AppSettings
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold700
import com.example.ui.theme.buildDarkScheme
import com.example.ui.theme.buildLightScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class WidgetPaletteColors(
    val isDark: Boolean,
    val primary: ColorProvider,
    val onPrimary: ColorProvider,
    val secondaryContainer: ColorProvider,
    val onSecondaryContainer: ColorProvider,
    val surface: ColorProvider,
    val surfaceAlt: ColorProvider,
    val onSurface: ColorProvider,
    val onSurfaceVariant: ColorProvider,
    val highlight: ColorProvider,
    val track: ColorProvider,
    val goalPercent: Int,
    val goalProgressLabel: String,
    val streakWeeks: Int
)

suspend fun resolveWidgetColors(context: Context): WidgetPaletteColors {
    val settings = runCatching {
        (context.applicationContext as SafaiApp).container.settingsRepository.flow.first()
    }.getOrDefault(AppSettings())

    val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val systemDark = nightMask == Configuration.UI_MODE_NIGHT_YES

    val pal = settings.accentPalette
    val lightScheme = buildLightScheme(
        palette = pal,
        highContrast = settings.highContrastMode,
        lightSurfaceStyle = settings.lightSurfaceStyle
    )
    val darkScheme = buildDarkScheme(
        palette = pal,
        amoledBlack = settings.amoledBlack,
        highContrast = settings.highContrastMode
    )

    val goalTarget = settings.storageSavingsGoalBytes.coerceAtLeast(1L)
    val goalPct = ((settings.weeklyGoalProgressBytes * 100L) / goalTarget).coerceIn(0L, 100L).toInt()
    val goalLabel = "${Formatters.formatBytes(settings.weeklyGoalProgressBytes)} / ${Formatters.formatBytes(goalTarget)}"

    return WidgetPaletteColors(
        isDark = systemDark,
        primary = DayNightColorProvider(day = lightScheme.primary, night = darkScheme.primary),
        onPrimary = DayNightColorProvider(day = lightScheme.onPrimary, night = darkScheme.onPrimary),
        secondaryContainer = DayNightColorProvider(day = lightScheme.secondaryContainer, night = darkScheme.secondaryContainer),
        onSecondaryContainer = DayNightColorProvider(day = lightScheme.onSecondaryContainer, night = darkScheme.onSecondaryContainer),
        surface = DayNightColorProvider(day = lightScheme.surface, night = darkScheme.background),
        surfaceAlt = DayNightColorProvider(day = lightScheme.surfaceContainerHigh, night = darkScheme.surfaceContainerHigh),
        onSurface = DayNightColorProvider(day = lightScheme.onSurface, night = darkScheme.onSurface),
        onSurfaceVariant = DayNightColorProvider(day = lightScheme.onSurfaceVariant, night = darkScheme.onSurfaceVariant),
        highlight = DayNightColorProvider(day = Gold700, night = Gold400),
        track = DayNightColorProvider(day = lightScheme.surfaceContainerHighest, night = darkScheme.surfaceContainerHighest),
        goalPercent = goalPct,
        goalProgressLabel = goalLabel,
        streakWeeks = settings.cleanupStreakWeeks
    )
}

class SafaiGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val theme = resolveWidgetColors(context)
        val volume = withContext(Dispatchers.IO) {
            StorageVolumeStats.readExternalOrFallback(
                fallbackDir = context.filesDir,
                defaultTotalBytes = 64_000_000_000L,
                defaultFreeBytes = 16_000_000_000L
            )
        }
        provideContent {
            val totalBytes = volume.totalBytes
            val freeBytes = volume.freeBytes
            val usedBytes = volume.usedBytes
            val usedPercent = if (totalBytes > 0) ((usedBytes.toFloat() / totalBytes) * 100f).toInt() else 0

            val scanIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("route", "scan")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val junkIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("route", "junk")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(theme.surface)
                    .cornerRadius(GlassTokens.CardCornerRadius)
                    .padding(14.dp)
            ) {
                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Text(
                            text = context.getString(R.string.widget_safai_storage),
                            style = TextStyle(
                                color = theme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = context.getString(R.string.widget_percent_used, usedPercent),
                            style = TextStyle(
                                color = theme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    Spacer(modifier = GlanceModifier.height(6.dp))

                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = context.getString(R.string.widget_free_upper, Formatters.formatBytes(freeBytes)),
                                style = TextStyle(
                                    color = theme.onSurface,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = if (theme.streakWeeks > 0) {
                                    context.getString(R.string.widget_goal_streak, theme.goalPercent, theme.goalProgressLabel, theme.streakWeeks)
                                } else {
                                    context.getString(R.string.widget_goal_progress, theme.goalPercent, theme.goalProgressLabel)
                                },
                                style = TextStyle(
                                    color = theme.highlight,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(10.dp))

                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .background(theme.primary)
                                .cornerRadius(24.dp)
                                .clickable(actionStartActivity(scanIntent))
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = context.getString(R.string.widget_action_scan),
                                style = TextStyle(
                                    color = theme.onPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }

                        Spacer(modifier = GlanceModifier.width(8.dp))

                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .background(theme.secondaryContainer)
                                .cornerRadius(24.dp)
                                .clickable(actionStartActivity(junkIntent))
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = context.getString(R.string.widget_action_clean_junk),
                                style = TextStyle(
                                    color = theme.onSecondaryContainer,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

class SafaiWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SafaiGlanceWidget()
}
