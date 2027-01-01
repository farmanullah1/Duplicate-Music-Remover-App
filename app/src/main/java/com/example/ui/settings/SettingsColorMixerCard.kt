package com.example.ui.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.settings.AppSettings
import com.example.data.settings.ColorThemeOverride
import com.example.data.settings.ContrastMath
import com.example.data.settings.HyperCustomizationDefaults
import com.example.data.settings.SemanticStatusColors
import com.example.ui.components.SafaiCard
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics
import java.util.Locale

private enum class ColorTargetScope { SHARED, LIGHT, DARK }
private enum class ColorSlot { PRIMARY, SECONDARY, SURFACE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsColorMixerCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val haptics = rememberSafaiHaptics()
    val isDark = LocalIsDarkTheme.current
    var scope by remember { mutableStateOf(ColorTargetScope.SHARED) }
    var slot by remember { mutableStateOf(ColorSlot.PRIMARY) }

    val activeHex = remember(settings, scope, slot) {
        val over = when (scope) {
            ColorTargetScope.LIGHT -> settings.lightThemeOverride
            ColorTargetScope.DARK -> settings.darkThemeOverride
            ColorTargetScope.SHARED -> ColorThemeOverride(primaryHex = settings.customAccentHex)
        }
        when (slot) {
            ColorSlot.PRIMARY -> over.primaryHex ?: settings.accentPalette.darkPrimaryHex
            ColorSlot.SECONDARY -> over.secondaryHex ?: settings.accentPalette.darkSecondaryHex
            ColorSlot.SURFACE -> over.surfaceTintHex ?: if (isDark) 0xFF1F2430L else 0xFFF3F4F6L
        }
    }

    var hexInput by remember(activeHex, scope, slot) {
        mutableStateOf(ContrastMath.formatHex(activeHex))
    }

    fun applyHex(nextHex: Long) {
        onUpdateSettings { s ->
            when (scope) {
                ColorTargetScope.SHARED -> when (slot) {
                    ColorSlot.PRIMARY -> s.copy(customAccentHex = nextHex, dynamicColor = false)
                    ColorSlot.SECONDARY -> s.copy(
                        lightThemeOverride = s.lightThemeOverride.copy(secondaryHex = nextHex),
                        darkThemeOverride = s.darkThemeOverride.copy(secondaryHex = nextHex),
                        dynamicColor = false
                    )
                    ColorSlot.SURFACE -> s.copy(
                        lightThemeOverride = s.lightThemeOverride.copy(surfaceTintHex = nextHex),
                        darkThemeOverride = s.darkThemeOverride.copy(surfaceTintHex = nextHex),
                        dynamicColor = false
                    )
                }
                ColorTargetScope.LIGHT -> {
                    val cur = s.lightThemeOverride
                    s.copy(
                        lightThemeOverride = when (slot) {
                            ColorSlot.PRIMARY -> cur.copy(primaryHex = nextHex)
                            ColorSlot.SECONDARY -> cur.copy(secondaryHex = nextHex)
                            ColorSlot.SURFACE -> cur.copy(surfaceTintHex = nextHex)
                        },
                        dynamicColor = false
                    )
                }
                ColorTargetScope.DARK -> {
                    val cur = s.darkThemeOverride
                    s.copy(
                        darkThemeOverride = when (slot) {
                            ColorSlot.PRIMARY -> cur.copy(primaryHex = nextHex)
                            ColorSlot.SECONDARY -> cur.copy(secondaryHex = nextHex)
                            ColorSlot.SURFACE -> cur.copy(surfaceTintHex = nextHex)
                        },
                        dynamicColor = false
                    )
                }
            }
        }
    }

    SafaiCard(
        tonal = true,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("settings_color_mixer_card")
    ) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.hc_color_mixer_title),
            subtitle = stringResource(R.string.hc_color_mixer_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "color_mixer_header"
        )

        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))

            // Mode scope selector: Shared / Light / Dark
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ColorTargetScope.entries.forEach { target ->
                    val selected = scope == target
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); scope = target },
                        label = {
                            Text(
                                when (target) {
                                    ColorTargetScope.SHARED -> stringResource(R.string.hc_scope_shared)
                                    ColorTargetScope.LIGHT -> stringResource(R.string.hc_scope_light)
                                    ColorTargetScope.DARK -> stringResource(R.string.hc_scope_dark)
                                }
                            )
                        },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("color_scope_${target.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(Spacing.xs))

            // Color slot selector: Primary / Secondary / Surface Tint
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ColorSlot.entries.forEach { s ->
                    val selected = slot == s
                    FilterChip(
                        selected = selected,
                        onClick = { haptics.tap(); slot = s },
                        label = {
                            Text(
                                when (s) {
                                    ColorSlot.PRIMARY -> stringResource(R.string.hc_slot_primary)
                                    ColorSlot.SECONDARY -> stringResource(R.string.hc_slot_secondary)
                                    ColorSlot.SURFACE -> stringResource(R.string.hc_slot_surface)
                                }
                            )
                        },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("color_slot_${s.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(Spacing.sm))

            // Swatches row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HyperCustomizationDefaults.COLOR_SWATCHES.forEach { swatch ->
                    val isPicked = (swatch and 0x00FFFFFFL) == (activeHex and 0x00FFFFFFL)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(swatch))
                            .border(
                                width = if (isPicked) 3.dp else 1.dp,
                                color = if (isPicked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable {
                                haptics.tap()
                                hexInput = ContrastMath.formatHex(swatch)
                                applyHex(swatch)
                            }
                    )
                }
            }

            Spacer(Modifier.height(Spacing.sm))

            // Hex input + Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(activeHex))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw.take(7)
                        ContrastMath.parseHexColor(raw)?.let { applyHex(it) }
                    },
                    label = { Text(stringResource(R.string.hc_hex_label)) },
                    singleLine = true,
                    textStyle = MonoMetricStyle,
                    modifier = Modifier.weight(1f).testTag("color_mixer_hex_input")
                )
                TextButton(
                    onClick = {
                        haptics.tap()
                        onUpdateSettings { s ->
                            s.copy(
                                customAccentHex = null,
                                lightThemeOverride = ColorThemeOverride(),
                                darkThemeOverride = ColorThemeOverride(),
                                semanticStatusColors = SemanticStatusColors()
                            )
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("color_mixer_reset_btn")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.w24_reset))
                }
            }

            Spacer(Modifier.height(Spacing.xs))

            // HSL Sliders
            val hsl = remember(activeHex) { ContrastMath.argbToHsl(activeHex) }
            LabeledSlider(
                label = stringResource(R.string.hc_hsl_hue),
                valueText = "${hsl[0].toInt()}°",
                value = hsl[0],
                range = 0f..360f,
                onValueChange = { h -> applyHex(ContrastMath.hslToArgb(h, hsl[1], hsl[2])) }
            )
            LabeledSlider(
                label = stringResource(R.string.hc_hsl_sat),
                valueText = "${(hsl[1] * 100).toInt()}%",
                value = hsl[1],
                range = 0.05f..1f,
                onValueChange = { sat -> applyHex(ContrastMath.hslToArgb(hsl[0], sat, hsl[2])) }
            )
            LabeledSlider(
                label = stringResource(R.string.hc_hsl_light),
                valueText = "${(hsl[2] * 100).toInt()}%",
                value = hsl[2],
                range = 0.08f..0.92f,
                onValueChange = { l -> applyHex(ContrastMath.hslToArgb(hsl[0], hsl[1], l)) }
            )

            // WCAG Contrast Checker & Auto-Fix
            val checkBg = when (scope) {
                ColorTargetScope.LIGHT -> 0xFFFFFFFFL
                ColorTargetScope.DARK -> 0xFF0E1117L
                ColorTargetScope.SHARED -> if (isDark) 0xFF0E1117L else 0xFFFFFFFFL
            }
            val ratio = ContrastMath.contrastRatio(activeHex, checkBg)
            val grade = ContrastMath.grade(ratio)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("contrast_checker_banner")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.hc_contrast_label, String.format(Locale.US, "%.2f", ratio), grade.label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (grade.passesBody) stringResource(R.string.hc_contrast_pass)
                            else stringResource(R.string.hc_contrast_warn),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!grade.passesBody) {
                        Button(
                            onClick = {
                                haptics.tap()
                                val fixed = ContrastMath.autoFixForeground(activeHex, checkBg)
                                hexInput = ContrastMath.formatHex(fixed)
                                applyHex(fixed)
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("contrast_autofix_btn")
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.hc_autofix_btn))
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.sm))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(Spacing.sm))

            // Semantic Status Color Overrides (Keep / Trash / Warning)
            Text(
                text = stringResource(R.string.hc_semantic_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            SemanticSwatchRow(
                label = stringResource(R.string.hc_status_keep),
                selectedHex = settings.semanticStatusColors.keepHex,
                swatches = listOf(0xFF34D399L, 0xFF22C55EL, 0xFF14B8A6L, 0xFF38BDF8L),
                onPick = { hex ->
                    onUpdateSettings { s -> s.copy(semanticStatusColors = s.semanticStatusColors.copy(keepHex = hex)) }
                }
            )
            SemanticSwatchRow(
                label = stringResource(R.string.hc_status_trash),
                selectedHex = settings.semanticStatusColors.trashHex,
                swatches = listOf(0xFFFB7185L, 0xFFEF4444L, 0xFFF97316L, 0xFFD946EFL),
                onPick = { hex ->
                    onUpdateSettings { s -> s.copy(semanticStatusColors = s.semanticStatusColors.copy(trashHex = hex)) }
                }
            )
            SemanticSwatchRow(
                label = stringResource(R.string.hc_status_warning),
                selectedHex = settings.semanticStatusColors.warningHex,
                swatches = listOf(0xFFFBBF24L, 0xFFF59E0BL, 0xFFEAB308L, 0xFFFB923CL),
                onPick = { hex ->
                    onUpdateSettings { s -> s.copy(semanticStatusColors = s.semanticStatusColors.copy(warningHex = hex)) }
                }
            )
        }
    }
}

@Composable
internal fun SettingsSurfaceSlidersCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val haptics = rememberSafaiHaptics()
    SafaiCard(
        tonal = true,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("settings_surface_sliders_card")
    ) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.hc_sliders_title),
            subtitle = stringResource(R.string.hc_sliders_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "surface_sliders_header"
        )
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            LabeledSlider(
                label = stringResource(R.string.hc_slider_opacity),
                valueText = "${(settings.glassOpacityScale * 100).toInt()}%",
                value = settings.glassOpacityScale,
                range = HyperCustomizationDefaults.MIN_OPACITY_SCALE..HyperCustomizationDefaults.MAX_OPACITY_SCALE,
                onValueChange = { v -> onUpdateSettings { it.copy(glassOpacityScale = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.hc_slider_blur),
                valueText = "${(settings.glassBlurScale * 100).toInt()}%",
                value = settings.glassBlurScale,
                range = HyperCustomizationDefaults.MIN_BLUR_SCALE..HyperCustomizationDefaults.MAX_BLUR_SCALE,
                onValueChange = { v -> onUpdateSettings { it.copy(glassBlurScale = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.hc_slider_corners),
                valueText = "${settings.cornerRadiusOverrideDp.toInt()} dp",
                value = settings.cornerRadiusOverrideDp,
                range = HyperCustomizationDefaults.MIN_CORNER_RADIUS_DP..HyperCustomizationDefaults.MAX_CORNER_RADIUS_DP,
                onValueChange = { v -> onUpdateSettings { it.copy(cornerRadiusOverrideDp = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.hc_slider_spacing),
                valueText = String.format(Locale.US, "%.2f×", settings.spacingScaleOverride),
                value = settings.spacingScaleOverride,
                range = HyperCustomizationDefaults.MIN_SPACING_SCALE..HyperCustomizationDefaults.MAX_SPACING_SCALE,
                onValueChange = { v -> onUpdateSettings { it.copy(spacingScaleOverride = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.hc_slider_elevation),
                valueText = String.format(Locale.US, "%.1f×", settings.elevationScale),
                value = settings.elevationScale,
                range = HyperCustomizationDefaults.MIN_ELEVATION_SCALE..HyperCustomizationDefaults.MAX_ELEVATION_SCALE,
                onValueChange = { v -> onUpdateSettings { it.copy(elevationScale = v) } }
            )
            LabeledSlider(
                label = stringResource(R.string.hc_slider_motion),
                valueText = if (settings.animationSpeedScale <= 0.05f) "Off" else String.format(Locale.US, "%.1f×", settings.animationSpeedScale),
                value = settings.animationSpeedScale,
                range = HyperCustomizationDefaults.MIN_ANIMATION_SPEED..HyperCustomizationDefaults.MAX_ANIMATION_SPEED,
                onValueChange = { v -> onUpdateSettings { it.copy(animationSpeedScale = v) } }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = {
                        haptics.tap()
                        onUpdateSettings {
                            it.copy(
                                glassOpacityScale = 0.80f,
                                glassBlurScale = 1.0f,
                                cornerRadiusOverrideDp = 26f,
                                spacingScaleOverride = 1.0f,
                                elevationScale = 1.0f,
                                animationSpeedScale = 1.0f
                            )
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.hc_reset_sliders))
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = valueText,
                style = MonoMetricStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        )
    }
}

@Composable
private fun SemanticSwatchRow(
    label: String,
    selectedHex: Long?,
    swatches: List<Long>,
    onPick: (Long?) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(68.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            swatches.forEach { hex ->
                val active = selectedHex == hex
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onPick(if (active) null else hex) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (active) 2.5.dp else 1.dp,
                                color = if (active) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                    )
                }
            }
        }
    }
}
