package com.example.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.action.clickable
import androidx.glance.background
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
import com.example.SafaiApp
import com.example.core.Formatters
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.ThemeMode
import com.example.data.settings.isNightScheduleActive
import com.example.ui.theme.DarkBg
import com.example.ui.theme.DarkCanvas
import com.example.ui.theme.DarkSurface2
import com.example.ui.theme.DarkSurface3
import com.example.ui.theme.DarkText
import com.example.ui.theme.DarkTextDim
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold700
import com.example.ui.theme.LightBg
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LightSurface2
import com.example.ui.theme.LightText
import com.example.ui.theme.LightTextDim
import com.example.ui.theme.WarmPaperSurface
import com.example.ui.theme.WarmPaperSurface2
import com.example.ui.theme.WarmPaperText
import com.example.ui.theme.WarmPaperTextDim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Calendar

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
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val powerSave = pm?.isPowerSaveMode == true
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val nightActive = isNightScheduleActive(hour, settings.nightStartHour, settings.nightEndHour)

    val dark = when {
        settings.autoDarkOnBatterySaver && powerSave -> true
        else -> when (settings.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.SCHEDULE -> nightActive
        }
    }

    val pal = settings.accentPalette
    val primaryColor = Color(if (dark) pal.darkPrimaryHex else pal.lightPrimaryHex)
    val onPrimaryColor = when {
        dark && pal == AccentPalette.MONOCHROME -> Color(0xFF0B0F14)
        dark && (pal == AccentPalette.TEAL || pal == AccentPalette.AMBER) -> Color(0xFF05201D)
        dark -> Color(0xFF0F172A)
        else -> Color.White
    }

    val goalTarget = settings.storageSavingsGoalBytes.coerceAtLeast(1L)
    val goalPct = ((settings.weeklyGoalProgressBytes * 100L) / goalTarget).coerceIn(0L, 100L).toInt()
    val goalLabel = "${Formatters.formatBytes(settings.weeklyGoalProgressBytes)} / ${Formatters.formatBytes(goalTarget)}"

    return if (dark) {
        val bg = if (settings.amoledBlack) DarkBg else DarkCanvas
        val chipBg = if (settings.amoledBlack) Color(0xFF141D29) else DarkSurface2
        WidgetPaletteColors(
            isDark = true,
            primary = ColorProvider(primaryColor),
            onPrimary = ColorProvider(onPrimaryColor),
            secondaryContainer = ColorProvider(DarkSurface3),
            onSecondaryContainer = ColorProvider(DarkText),
            surface = ColorProvider(bg),
            surfaceAlt = ColorProvider(chipBg),
            onSurface = ColorProvider(DarkText),
            onSurfaceVariant = ColorProvider(DarkTextDim),
            highlight = ColorProvider(Gold400),
            track = ColorProvider(Color(0xFF263241)),
            goalPercent = goalPct,
            goalProgressLabel = goalLabel,
            streakWeeks = settings.cleanupStreakWeeks
        )
    } else {
        val warm = settings.lightSurfaceStyle == LightSurfaceStyle.WARM_PAPER
        val surf = if (warm) WarmPaperSurface else LightSurface
        val surf2 = if (warm) WarmPaperSurface2 else LightSurface2
        val text = if (warm) WarmPaperText else LightText
        val textDim = if (warm) WarmPaperTextDim else LightTextDim
        WidgetPaletteColors(
            isDark = false,
            primary = ColorProvider(primaryColor),
            onPrimary = ColorProvider(Color.White),
            secondaryContainer = ColorProvider(surf2),
            onSecondaryContainer = ColorProvider(text),
            surface = ColorProvider(surf),
            surfaceAlt = ColorProvider(if (warm) surf2 else LightBg),
            onSurface = ColorProvider(text),
            onSurfaceVariant = ColorProvider(textDim),
            highlight = ColorProvider(Gold700),
            track = ColorProvider(surf2),
            goalPercent = goalPct,
            goalProgressLabel = goalLabel,
            streakWeeks = settings.cleanupStreakWeeks
        )
    }
}

class SafaiGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val theme = resolveWidgetColors(context)
        val volume = withContext(Dispatchers.IO) {
            com.example.core.StorageVolumeStats.readExternalOrFallback(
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
                    .cornerRadius(20.dp)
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
                            text = "Safai Storage",
                            style = TextStyle(
                                color = theme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = "$usedPercent% used",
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
                                text = Formatters.formatBytes(freeBytes) + " Free",
                                style = TextStyle(
                                    color = theme.onSurface,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "Goal ${theme.goalPercent}% · ${theme.goalProgressLabel}" +
                                    if (theme.streakWeeks > 0) " · ${theme.streakWeeks}w" else "",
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
                                .cornerRadius(12.dp)
                                .clickable(actionStartActivity(scanIntent))
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Scan",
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
                                .cornerRadius(12.dp)
                                .clickable(actionStartActivity(junkIntent))
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Clean Junk",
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
