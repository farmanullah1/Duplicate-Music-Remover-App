package com.example.ui.settings

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.SafeFileActions
import com.example.data.db.ScanSessionEntity
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.FontScalePreset
import com.example.data.settings.ThemeMode
import com.example.service.SafaiQuickCleanTileService
import com.example.ui.components.DualThemePreviewCard
import com.example.ui.components.LightSurfaceStyleSelector
import com.example.ui.components.NightScheduleHoursPicker
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAppearanceCard(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRestoreTips: () -> Unit,
    onReplaySafetyTour: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    SafaiCard(tonal = true) {
        Text(
            text = stringResource(R.string.settings_section_appearance),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(Spacing.sm))

        DualThemePreviewCard(settings = settings)
        Spacer(Modifier.height(Spacing.sm))

        Text("Theme Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            ThemeMode.entries.forEach { mode ->
                val label = when (mode) {
                    ThemeMode.SCHEDULE -> "Night"
                    else -> mode.name.lowercase().replaceFirstChar { it.uppercase() }
                }
                val selected = settings.themeMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 40.dp)
                )
            }
        }
        NightScheduleHoursPicker(
            startHour = settings.nightStartHour,
            endHour = settings.nightEndHour,
            scheduleEnabled = settings.themeMode == ThemeMode.SCHEDULE,
            onUpdateHours = { start, end ->
                onUpdateSettings { it.copy(nightStartHour = start, nightEndHour = end) }
            }
        )
        Spacer(Modifier.height(Spacing.xs))
        LightSurfaceStyleSelector(
            selected = settings.lightSurfaceStyle,
            onSelect = { style -> onUpdateSettings { it.copy(lightSurfaceStyle = style) } }
        )

        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = if (settings.dynamicColor) "Accent Palette (Dynamic Color Active)" else "Curated Accent Palette",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(Spacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            AccentPalette.entries.forEach { pal ->
                val swatchColor = Color(if (isDark) pal.darkPrimaryHex else pal.lightPrimaryHex)
                val selected = settings.accentPalette == pal && !settings.dynamicColor
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .clickable {
                            onUpdateSettings { it.copy(accentPalette = pal, dynamicColor = false) }
                        },
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = if (selected) swatchColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) swatchColor else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(swatchColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                val checkTint = if (swatchColor.luminance() > 0.5f) {
                                    Color(0xFF0F172A)
                                } else {
                                    Color.White
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = checkTint,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = pal.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.xs))
        Text("Text Size Comfort", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            FontScalePreset.entries.forEach { preset ->
                val selected = settings.fontScalePreset == preset
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateSettings { it.copy(fontScalePreset = preset) } },
                    label = { Text(preset.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 40.dp)
                )
            }
        }

        Spacer(Modifier.height(Spacing.xs))
        SettingSwitchRow("AMOLED pure black background", settings.amoledBlack) {
            onUpdateSettings { s -> s.copy(amoledBlack = it) }
        }
        SettingSwitchRow("Auto-Dark on Battery Saver", settings.autoDarkOnBatterySaver) {
            onUpdateSettings { s -> s.copy(autoDarkOnBatterySaver = it) }
        }
        SettingSwitchRow("High-contrast card borders & text", settings.highContrastMode) {
            onUpdateSettings { s -> s.copy(highContrastMode = it) }
        }
        SettingSwitchRow("Material You dynamic color", settings.dynamicColor) {
            onUpdateSettings { s -> s.copy(dynamicColor = it) }
        }
        SettingSwitchRow("Haptic feedback", settings.haptics) {
            onUpdateSettings { s -> s.copy(haptics = it) }
        }
        SettingSwitchRow("Reduce motion (instant animations)", settings.reduceMotion) {
            onUpdateSettings { s -> s.copy(reduceMotion = it) }
        }

        if (settings.dismissedTips.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            SettingActionRow(
                title = "Show guided tips again",
                subtitle = "${settings.dismissedTips.size} dismissed tip(s) will reappear",
                onClick = onRestoreTips
            )
        }

        Spacer(Modifier.height(Spacing.xs))
        SettingActionRow(
            title = "Replay Interactive Safety Tour",
            subtitle = "Review Protected Folders, 30-day Recycle Bin Undo, Simulator & Shredder",
            onClick = onReplaySafetyTour
        )
    }
}

@Composable
internal fun SettingsHistoryCard(
    history: List<ScanSessionEntity>,
    onExportCsv: () -> Unit
) {
    SafaiCard(tonal = true) {
        Text(
            text = stringResource(R.string.settings_section_history),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(Spacing.sm))

        if (history.isEmpty()) {
            Text(
                text = "No scan sessions recorded yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "Recent Space Freed (Bytes per session)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.xs))

            val maxFreed = history.maxOfOrNull { it.freedBytes }.takeIf { it != null && it > 0 } ?: 1L
            val barColor = MaterialTheme.colorScheme.primary
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .padding(vertical = 4.dp)
            ) {
                val barWidth = (size.width / history.size.coerceAtLeast(1).coerceAtMost(10)) * 0.6f
                val gap = (size.width / history.size.coerceAtLeast(1).coerceAtMost(10)) * 0.4f

                history.take(10).reversed().forEachIndexed { index, session ->
                    val barHeight = (session.freedBytes.toFloat() / maxFreed.toFloat()) * size.height
                    val left = index * (barWidth + gap)
                    val top = size.height - barHeight.coerceAtLeast(4f)
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight.coerceAtLeast(4f)),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))
        PrimaryButton(
            text = stringResource(R.string.settings_export_csv),
            onClick = onExportCsv,
            icon = Icons.Rounded.Download,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun HowMatchingWorksCard(
    expanded: Boolean,
    onToggle: () -> Unit
) {
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = "How Matching Works",
            subtitle = "Exact bytes · visual similarity · audio tags",
            expanded = expanded,
            onToggle = onToggle,
            tag = "settings_matching_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(
                    text = "• Exact matches: Verified byte-for-byte so identical copies are 100% safe to clean.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "• Similar photos: Visual similarity catches resized, burst, and slightly cropped shots.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "• Audio tracks: Groups matching songs using embedded tags and duration across formats.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "• Copy names: Flags accidental re-downloads like '(1)' or '- Copy'.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun QuickSettingsTileCard(
    context: Context,
    onShowSnackbar: (String) -> Unit
) {
    SafaiCard(tonal = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Quick Settings Shade Tile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Launch Smart Clean and view reclaimable junk directly from your notification shade.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val sbm = context.getSystemService(StatusBarManager::class.java)
                        if (sbm != null) {
                            sbm.requestAddTileService(
                                ComponentName(context, SafaiQuickCleanTileService::class.java),
                                context.getString(R.string.qs_tile_label),
                                AndroidIcon.createWithResource(context, R.drawable.ic_shortcut_clean),
                                context.mainExecutor
                            ) { resultCode ->
                                when (resultCode) {
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                                        onShowSnackbar("Added Smart Clean tile to Quick Settings")
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                                        onShowSnackbar("Smart Clean tile is already in Quick Settings")
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED ->
                                        onShowSnackbar("Tile was not added")
                                    else ->
                                        onShowSnackbar("Could not add Quick Settings tile ($resultCode)")
                                }
                            }
                        } else {
                            onShowSnackbar("Status bar service unavailable on this device")
                        }
                    } else {
                        onShowSnackbar("Swipe down twice -> tap Edit (pencil) -> drag \"Smart Clean\" into Quick Settings")
                    }
                },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("settings_add_qs_tile_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Tile", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun DiagnosticsSummaryCard(
    entryCount: Int,
    onOpenDiagnostics: () -> Unit
) {
    SafaiCard(tonal = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Diagnostics & Health",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$entryCount recent event(s) logged locally",
                    style = MonoMetricStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onOpenDiagnostics,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("open_diagnostics_btn")
            ) {
                Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("View Log", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAboutCard(
    context: Context,
    diagnostics: DiagnosticsLogger,
    hasCrashLog: Boolean,
    shareCrashLogIntent: () -> Intent?,
    onClearCrashLog: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    SafaiCard(tonal = true) {
        Text(
            text = stringResource(R.string.settings_section_about),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "Safai v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("settings_app_version")
        )
        Text(
            text = stringResource(R.string.settings_about_tagline),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "100% offline duplicate detection, 30-day Recycle Bin recovery, and zero data tracking.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (hasCrashLog) {
            Spacer(Modifier.height(Spacing.sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                OutlinedButton(
                    onClick = {
                        val shareIntent = shareCrashLogIntent()
                        if (shareIntent != null) {
                            val res = SafeFileActions.openSystemIntent(
                                context = context,
                                primaryIntent = Intent.createChooser(shareIntent, "Share crash log"),
                                diagnostics = diagnostics,
                                errorMessage = "No app available to share crash log"
                            )
                            if (!res.success && res.message != null) onShowSnackbar(res.message)
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share Crash Log", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(
                    onClick = onClearCrashLog,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Clear", color = Danger, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
