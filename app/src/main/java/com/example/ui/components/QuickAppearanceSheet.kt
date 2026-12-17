package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import com.example.ui.theme.GlassTokens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.FontScalePreset
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.ThemeMode
import com.example.ui.theme.LightText
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAppearanceSheet(
    settings: AppSettings,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectLightSurfaceStyle: (LightSurfaceStyle) -> Unit = {},
    onUpdateNightHours: (Int, Int) -> Unit = { _, _ -> },
    onSelectPalette: (AccentPalette) -> Unit,
    onToggleAmoled: (Boolean) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onToggleBatterySaverDark: (Boolean) -> Unit = {},
    onSelectFontScale: (FontScalePreset) -> Unit = {},
    onToggleHighContrast: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val haptics = rememberSafaiHaptics()

    GlassBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.appearance_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // 1. Theme Mode Tiles (4 options)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = stringResource(R.string.appearance_display_mode),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                DualThemePreviewCard(settings = settings)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    ThemeModeTile(
                        label = "System",
                        icon = Icons.Rounded.BrightnessAuto,
                        selected = settings.themeMode == ThemeMode.SYSTEM,
                        onClick = {
                            haptics.tap()
                            onSelectThemeMode(ThemeMode.SYSTEM)
                        },
                        modifier = Modifier.weight(1f).testTag("theme_mode_system")
                    )
                    ThemeModeTile(
                        label = "Light",
                        icon = Icons.Rounded.LightMode,
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = {
                            haptics.tap()
                            onSelectThemeMode(ThemeMode.LIGHT)
                        },
                        modifier = Modifier.weight(1f).testTag("theme_mode_light")
                    )
                    ThemeModeTile(
                        label = "Dark",
                        icon = Icons.Rounded.DarkMode,
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = {
                            haptics.tap()
                            onSelectThemeMode(ThemeMode.DARK)
                        },
                        modifier = Modifier.weight(1f).testTag("theme_mode_dark")
                    )
                    ThemeModeTile(
                        label = "Night",
                        icon = Icons.Rounded.NightsStay,
                        selected = settings.themeMode == ThemeMode.SCHEDULE,
                        onClick = {
                            haptics.tap()
                            onSelectThemeMode(ThemeMode.SCHEDULE)
                        },
                        modifier = Modifier.weight(1f).testTag("theme_mode_schedule")
                    )
                }

                if (settings.themeMode == ThemeMode.SCHEDULE) {
                    NightScheduleHoursPicker(
                        startHour = settings.nightStartHour,
                        endHour = settings.nightEndHour,
                        scheduleEnabled = true,
                        onUpdateHours = onUpdateNightHours
                    )
                }

                LightSurfaceStyleSelector(
                    selected = settings.lightSurfaceStyle,
                    onSelect = onSelectLightSurfaceStyle
                )
            }

            // 2. Curated Accent Swatches
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = stringResource(
                        if (settings.dynamicColor) R.string.appearance_accent_dynamic
                        else R.string.appearance_accent_curated
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    AccentPalette.entries.forEach { palette ->
                        val swatchColor = Color(if (isDark) palette.darkPrimaryHex else palette.lightPrimaryHex)
                        val selected = settings.accentPalette == palette && !settings.dynamicColor
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                                .clickable {
                                    if (settings.dynamicColor) onToggleDynamicColor(false)
                                    onSelectPalette(palette)
                                }
                                .testTag("palette_${palette.name.lowercase()}"),
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                            color = if (selected) swatchColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) swatchColor else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = Spacing.sm, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        val isLightSwatch = (swatchColor.red * 0.299f + swatchColor.green * 0.587f + swatchColor.blue * 0.114f) > 0.55f
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = stringResource(R.string.action_selected),
                                            tint = if (isLightSwatch) LightText else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = palette.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3. Text Size Comfort Presets
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = stringResource(R.string.appearance_text_size_comfort),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    FontScalePreset.entries.forEach { preset ->
                        val selected = settings.fontScalePreset == preset
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                                .clickable { onSelectFontScale(preset) }
                                .testTag("font_scale_${preset.name.lowercase()}"),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 4. Toggles (AMOLED, Battery-Saver Auto Dark, High Contrast, Dynamic Color)
            Surface(
                shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
                    SheetToggleRow(
                        title = stringResource(R.string.appearance_amoled_title),
                        subtitle = stringResource(R.string.appearance_amoled_sub),
                        checked = settings.amoledBlack,
                        onCheckedChange = onToggleAmoled
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SheetToggleRow(
                        title = stringResource(R.string.appearance_auto_dark_title),
                        subtitle = stringResource(R.string.appearance_auto_dark_sub),
                        checked = settings.autoDarkOnBatterySaver,
                        onCheckedChange = onToggleBatterySaverDark
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SheetToggleRow(
                        title = stringResource(R.string.appearance_high_contrast_title),
                        subtitle = stringResource(R.string.appearance_high_contrast_sub),
                        checked = settings.highContrastMode,
                        onCheckedChange = onToggleHighContrast
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SheetToggleRow(
                            title = stringResource(R.string.appearance_dynamic_color_title),
                            subtitle = stringResource(R.string.appearance_dynamic_color_sub),
                            checked = settings.dynamicColor,
                            onCheckedChange = onToggleDynamicColor
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SheetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun ThemeModeTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(vertical = Spacing.sm, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
