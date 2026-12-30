package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.settings.AppSettings
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.ThemeMode
import com.example.data.settings.isNightScheduleActive
import com.example.ui.theme.*
import java.util.Calendar
import java.util.Locale

@Composable
fun DualThemePreviewCard(
    settings: AppSettings,
    modifier: Modifier = Modifier
) {
    val lightScheme = buildLightScheme(
        palette = settings.accentPalette,
        highContrast = settings.highContrastMode,
        lightSurfaceStyle = settings.lightSurfaceStyle
    )
    val darkScheme = buildDarkScheme(
        palette = settings.accentPalette,
        amoledBlack = settings.amoledBlack,
        highContrast = settings.highContrastMode
    )
    val currentlyDark = LocalIsDarkTheme.current
    val fontFactor = settings.fontScalePreset.scale

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dual_theme_preview_card"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            text = stringResource(R.string.appearance_preview_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            MiniThemeSurfaceTile(
                title = if (settings.lightSurfaceStyle == LightSurfaceStyle.WARM_PAPER) "Warm Paper" else "Crisp Light",
                isActive = !currentlyDark,
                scheme = lightScheme,
                highContrast = settings.highContrastMode,
                fontFactor = fontFactor,
                modifier = Modifier.weight(1f)
            )
            MiniThemeSurfaceTile(
                title = if (settings.amoledBlack) "AMOLED Dark" else "Slate Dark",
                isActive = currentlyDark,
                scheme = darkScheme,
                highContrast = settings.highContrastMode,
                fontFactor = fontFactor,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MiniThemeSurfaceTile(
    title: String,
    isActive: Boolean,
    scheme: ColorScheme,
    highContrast: Boolean,
    fontFactor: Float,
    modifier: Modifier = Modifier
) {
    val borderWidth = if (isActive) 2.dp else if (highContrast) 1.5.dp else 1.dp
    val borderColor = if (isActive) scheme.primary else scheme.outlineVariant

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
        color = scheme.background,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = (11f * fontFactor).sp,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isActive) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(scheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.action_active),
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                color = scheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, scheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "1.4 GB",
                            style = MonoMetricStyle.copy(
                                fontSize = (12f * fontFactor).sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.w22_safe_to_clean_39784),
                            fontSize = (9f * fontFactor).sp,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = scheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.w22_go_5f075),
                            fontSize = (10f * fontFactor).sp,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onPrimaryContainer,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LightSurfaceStyleSelector(
    selected: LightSurfaceStyle,
    onSelect: (LightSurfaceStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberSafaiHaptics()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            text = stringResource(R.string.appearance_light_mode_canvas),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            LightSurfaceStyle.entries.forEach { style ->
                val isSelected = selected == style
                val swatchBg = if (style == LightSurfaceStyle.WARM_PAPER) WarmPaperBg else LightSurface
                val swatchText = if (style == LightSurfaceStyle.WARM_PAPER) WarmPaperText else LightText
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .clickable {
                            haptics.tap()
                            onSelect(style)
                        }
                        .testTag(
                            if (style == LightSurfaceStyle.WARM_PAPER) "light_surface_warm_paper"
                            else "light_surface_crisp"
                        ),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(swatchBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(swatchText.copy(alpha = 0.7f))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (style == LightSurfaceStyle.WARM_PAPER) "Soft low-glare" else "Bright clarity",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NightScheduleHoursPicker(
    startHour: Int,
    endHour: Int,
    scheduleEnabled: Boolean,
    onUpdateHours: (startHour: Int, endHour: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberSafaiHaptics()
    val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val activeNow = isNightScheduleActive(currentHour, startHour, endHour)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("night_schedule_picker"),
        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.appearance_night_schedule),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SafetyBadgeChip(
                    text = if (!scheduleEnabled) "Saved" else if (activeNow) "Dark active now" else "Daylight active",
                    icon = if (activeNow) Icons.Rounded.NightsStay else Icons.Rounded.LightMode,
                    tint = if (activeNow) MaterialTheme.colorScheme.primary else Success
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                HourStepperBox(
                    label = "Dark starts",
                    hour = startHour,
                    onDecrement = {
                        haptics.snap()
                        onUpdateHours((startHour + 23) % 24, endHour)
                    },
                    onIncrement = {
                        haptics.snap()
                        onUpdateHours((startHour + 1) % 24, endHour)
                    },
                    modifier = Modifier.weight(1f),
                    tagPrefix = "night_start"
                )
                HourStepperBox(
                    label = "Light resumes",
                    hour = endHour,
                    onDecrement = {
                        haptics.snap()
                        onUpdateHours(startHour, (endHour + 23) % 24)
                    },
                    onIncrement = {
                        haptics.snap()
                        onUpdateHours(startHour, (endHour + 1) % 24)
                    },
                    modifier = Modifier.weight(1f),
                    tagPrefix = "night_end"
                )
            }

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                val presets = listOf(
                    Triple("8 PM – 7 AM", 20, 7),
                    Triple("9 PM – 6 AM", 21, 6),
                    Triple("7 PM – 7 AM", 19, 7)
                )
                presets.forEach { (label, s, e) ->
                    val selected = startHour == s && endHour == e
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.tap()
                            onUpdateHours(s, e)
                        },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HourStepperBox(
    label: String,
    hour: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier.size(48.dp).testTag("${tagPrefix}_minus")
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label")
                }
                Text(
                    text = String.format(Locale.getDefault(), "%02d:00", hour),
                    style = MonoMetricStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier.size(48.dp).testTag("${tagPrefix}_plus")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase $label")
                }
            }
        }
    }
}
