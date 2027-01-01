package com.example.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.settings.AmbientBackgroundStyle
import com.example.data.settings.AppSettings
import com.example.data.settings.CardBorderStyle
import com.example.data.settings.FontStylePreset
import com.example.data.settings.GlassTintLevel
import com.example.data.settings.HeroDoubleTapAction
import com.example.data.settings.HomeHeroStyle
import com.example.data.settings.HomeQuickActionId
import com.example.data.settings.NavBarStyle
import com.example.data.settings.NavLabelMode
import com.example.data.settings.ReportCardTemplate
import com.example.data.settings.SavedThemeProfile
import com.example.data.settings.StudioCustomizationDefaults
import com.example.data.settings.SwipeDirectionMapping
import com.example.data.settings.ThumbnailSizePreset
import com.example.data.settings.UiSoundStyle
import com.example.data.settings.WidgetThemePreset
import com.example.ui.components.GlassDialog
import com.example.ui.components.SafaiCard
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.SafaiSoundFx
import com.example.ui.theme.Spacing
import com.example.ui.theme.liquidAmbientBackdrop
import com.example.ui.theme.rememberSafaiHaptics

@Composable
internal fun SettingsCustomizationStudioCard(
    settings: AppSettings,
    onApplyProfile: (SavedThemeProfile) -> Unit,
    onSaveProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onResetStudio: () -> Unit
) {
    val haptics = rememberSafaiHaptics()
    var showSaveDialog by remember { mutableStateOf(false) }

    SafaiCard(
        tonal = false,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_customization_studio_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = stringResource(R.string.w24_studio_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.w24_studio_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(
                onClick = {
                    haptics.tap()
                    onResetStudio()
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("studio_reset_btn")
            ) {
                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.w24_reset))
            }
        }

        Spacer(Modifier.height(Spacing.xs))

        // Live Miniature Preview reflecting active AppSettings
        Surface(
            shape = RoundedCornerShape((18f * settings.cornerStylePreset.radiusScale).dp),
            color = Color.Transparent,
            border = BorderStroke(
                width = settings.cardBorderStyle.strokeWidthDp.dp.coerceAtLeast(1.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape((18f * settings.cornerStylePreset.radiusScale).dp))
                .liquidAmbientBackdrop()
                .testTag("studio_live_preview")
        ) {
            Column(
                modifier = Modifier.padding(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (settings.customGreetingName.isNotBlank()) "Hi ${settings.customGreetingName.trim()}" else "Safai Preview",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = settings.fontStylePreset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape((12f * settings.cornerStylePreset.radiusScale).dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(settings.homeHeroStyle.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(settings.ambientBackgroundStyle.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape((12f * settings.cornerStylePreset.radiusScale).dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(settings.navBarStyle.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(settings.widgetThemePreset.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = stringResource(R.string.w24_theme_packs_label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            StudioCustomizationDefaults.BUILT_IN_THEME_PACKS.forEach { pack ->
                val isMatch = settings.accentPalette == pack.accentPalette &&
                    settings.fontStylePreset == pack.fontStylePreset &&
                    settings.ambientBackgroundStyle == pack.ambientBackgroundStyle &&
                    settings.navBarStyle == pack.navBarStyle
                val swatch = Color(pack.accentPalette.darkPrimaryHex)
                Surface(
                    onClick = {
                        haptics.confirm()
                        onApplyProfile(pack)
                    },
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = if (isMatch) swatch.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        width = if (isMatch) 2.dp else 1.dp,
                        color = if (isMatch) swatch else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.heightIn(min = 56.dp).testTag("theme_pack_${pack.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(18.dp).clip(CircleShape).background(swatch),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isMatch) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(12.dp))
                            }
                        }
                        Text(
                            text = pack.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.w24_saved_profiles_label, settings.savedThemeProfiles.size),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedButton(
                onClick = {
                    haptics.tap()
                    showSaveDialog = true
                },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp).testTag("studio_save_profile_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.w24_save_current))
            }
        }

        if (settings.savedThemeProfiles.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                settings.savedThemeProfiles.forEach { profile ->
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("saved_profile_${profile.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                haptics.confirm()
                                onApplyProfile(profile)
                            }.padding(start = 12.dp, end = 2.dp)
                        ) {
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    onDeleteProfile(profile.id)
                                },
                                modifier = Modifier.testTag("delete_profile_${profile.id}")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.w24_delete_profile_cd),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        var nameInput by remember { mutableStateOf("") }
        GlassDialog(
            onDismissRequest = { showSaveDialog = false },
            title = stringResource(R.string.w24_save_profile_dialog_title),
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 32) nameInput = it },
                    label = { Text(stringResource(R.string.w24_save_profile_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_profile_name_input")
                )
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    enabled = nameInput.trim().isNotEmpty(),
                    onClick = {
                        onSaveProfile(nameInput.trim())
                        showSaveDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("studio_profile_save_confirm")
                ) {
                    Text(stringResource(R.string.w24_save_btn))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsVisualStyleCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val haptics = rememberSafaiHaptics()
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.w24_visual_section_title),
            subtitle = stringResource(R.string.w24_visual_section_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_visual_studio_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(stringResource(R.string.w24_font_style_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    FontStylePreset.entries.forEach { preset ->
                        val selected = settings.fontStylePreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(fontStylePreset = preset) } },
                            label = { Text(preset.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("font_style_${preset.name.lowercase()}")
                        )
                    }
                }

                Text(stringResource(R.string.w24_backdrop_style_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    AmbientBackgroundStyle.entries.forEach { bg ->
                        val selected = settings.ambientBackgroundStyle == bg
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(ambientBackgroundStyle = bg) } },
                            label = { Text(bg.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("backdrop_style_${bg.name.lowercase()}")
                        )
                    }
                }

                Text(stringResource(R.string.w24_glass_tint_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    GlassTintLevel.entries.forEach { tint ->
                        val selected = settings.glassTintLevel == tint
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(glassTintLevel = tint) } },
                            label = { Text(tint.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("glass_tint_${tint.name.lowercase()}")
                        )
                    }
                }

                Text(stringResource(R.string.w24_border_style_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    CardBorderStyle.entries.forEach { border ->
                        val selected = settings.cardBorderStyle == border
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(cardBorderStyle = border) } },
                            label = { Text(border.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("border_style_${border.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsNavAndHeroCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val haptics = rememberSafaiHaptics()
    val orderedTabs = StudioCustomizationDefaults.normalizeNavTabOrder(settings.navTabOrder)

    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.w24_nav_hero_section_title),
            subtitle = stringResource(R.string.w24_nav_hero_section_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_nav_hero_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(stringResource(R.string.w24_nav_bar_style_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    NavBarStyle.entries.forEach { style ->
                        val selected = settings.navBarStyle == style
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(navBarStyle = style) } },
                            label = { Text(style.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("nav_style_${style.name.lowercase()}")
                        )
                    }
                }

                Text(stringResource(R.string.w24_nav_label_mode_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    NavLabelMode.entries.forEach { mode ->
                        val selected = settings.navLabelMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(navLabelMode = mode) } },
                            label = { Text(mode.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("nav_label_${mode.name.lowercase()}")
                        )
                    }
                }

                Text(stringResource(R.string.w24_nav_tab_order_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                orderedTabs.forEachIndexed { idx, route ->
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = route.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Row {
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        haptics.tap()
                                        val next = orderedTabs.toMutableList()
                                        val tmp = next[idx - 1]
                                        next[idx - 1] = next[idx]
                                        next[idx] = tmp
                                        onUpdateSettings { it.copy(navTabOrder = next) }
                                    },
                                    modifier = Modifier.testTag("tab_move_up_$route")
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move $route left")
                                }
                                IconButton(
                                    enabled = idx < orderedTabs.lastIndex,
                                    onClick = {
                                        haptics.tap()
                                        val next = orderedTabs.toMutableList()
                                        val tmp = next[idx + 1]
                                        next[idx + 1] = next[idx]
                                        next[idx] = tmp
                                        onUpdateSettings { it.copy(navTabOrder = next) }
                                    },
                                    modifier = Modifier.testTag("tab_move_down_$route")
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move $route right")
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(stringResource(R.string.w24_home_hero_style_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    HomeHeroStyle.entries.forEach { hero ->
                        val selected = settings.homeHeroStyle == hero
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(homeHeroStyle = hero) } },
                            label = { Text(hero.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("hero_style_${hero.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = settings.customGreetingName,
                    onValueChange = { raw ->
                        val trimmed = raw.take(StudioCustomizationDefaults.MAX_GREETING_NAME_LEN)
                        onUpdateSettings { it.copy(customGreetingName = trimmed) }
                    },
                    label = { Text(stringResource(R.string.w24_greeting_name_label)) },
                    placeholder = { Text(stringResource(R.string.w24_greeting_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_greeting_input")
                )

                Text(
                    text = stringResource(R.string.w24_quick_actions_label, settings.homeQuickActions.size),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    HomeQuickActionId.entries.forEach { qa ->
                        val selected = qa in settings.homeQuickActions
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptics.tap()
                                val current = settings.homeQuickActions
                                val next = when {
                                    selected && current.size > 1 -> current.filterNot { it == qa }
                                    !selected && current.size < StudioCustomizationDefaults.MAX_QUICK_ACTIONS -> current + qa
                                    !selected -> current.drop(1) + qa
                                    else -> current
                                }
                                onUpdateSettings { it.copy(homeQuickActions = StudioCustomizationDefaults.normalizeQuickActions(next)) }
                            },
                            label = { Text(qa.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("qa_pick_${qa.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsGesturesAndSoundCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val haptics = rememberSafaiHaptics()
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.w24_gestures_section_title),
            subtitle = stringResource(R.string.w24_gestures_section_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_gestures_sound_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(stringResource(R.string.w24_swipe_mapping_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    SwipeDirectionMapping.entries.forEach { map ->
                        val selected = settings.swipeDirectionMapping == map
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(swipeDirectionMapping = map) } },
                            label = { Text(map.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("swipe_map_${map.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.w24_swipe_up_vault_label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.swipeUpVaultEnabled,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(swipeUpVaultEnabled = checked) } },
                        modifier = Modifier.testTag("swipe_up_vault_switch")
                    )
                }

                Text(stringResource(R.string.w24_ui_sound_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    UiSoundStyle.entries.forEach { sound ->
                        val selected = settings.uiSoundStyle == sound
                        FilterChip(
                            selected = selected,
                            onClick = {
                                haptics.tap()
                                onUpdateSettings { it.copy(uiSoundStyle = sound) }
                                if (sound != UiSoundStyle.OFF) SafaiSoundFx.play(sound, accent = true)
                            },
                            label = { Text(sound.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("ui_sound_${sound.name.lowercase()}")
                        )
                    }
                }
                if (settings.uiSoundStyle != UiSoundStyle.OFF) {
                    OutlinedButton(
                        onClick = { SafaiSoundFx.play(settings.uiSoundStyle, accent = true) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("ui_sound_preview_btn")
                    ) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.w24_ui_sound_preview))
                    }
                }

                Text(stringResource(R.string.w24_double_tap_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    HeroDoubleTapAction.entries.forEach { act ->
                        val selected = settings.heroDoubleTapAction == act
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(heroDoubleTapAction = act) } },
                            label = { Text(act.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("double_tap_${act.name.lowercase()}")
                        )
                    }
                }

                Text(stringResource(R.string.w24_thumb_size_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    ThumbnailSizePreset.entries.forEach { thumb ->
                        val selected = settings.thumbnailSizePreset == thumb
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(thumbnailSizePreset = thumb) } },
                            label = { Text(thumb.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("thumb_size_${thumb.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsReportAndWidgetsCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRefreshWidgets: () -> Unit
) {
    val haptics = rememberSafaiHaptics()
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.w24_report_widgets_title),
            subtitle = stringResource(R.string.w24_report_widgets_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_report_widgets_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(stringResource(R.string.w24_report_template_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    ReportCardTemplate.entries.forEach { tpl ->
                        val selected = settings.reportCardTemplate == tpl
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(reportCardTemplate = tpl) } },
                            label = { Text(tpl.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("report_tpl_${tpl.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = settings.reportCardDisplayName,
                    onValueChange = { raw ->
                        val trimmed = raw.take(StudioCustomizationDefaults.MAX_REPORT_NAME_LEN)
                        onUpdateSettings { it.copy(reportCardDisplayName = trimmed) }
                    },
                    label = { Text(stringResource(R.string.w24_report_name_label)) },
                    placeholder = { Text(stringResource(R.string.w24_report_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_report_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.w24_report_show_streaks), style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = settings.reportCardShowStreaks,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(reportCardShowStreaks = c) } }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.w24_report_show_tools), style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = settings.reportCardShowTopTools,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(reportCardShowTopTools = c) } }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(stringResource(R.string.w24_widget_theme_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    WidgetThemePreset.entries.forEach { preset ->
                        val selected = settings.widgetThemePreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); onUpdateSettings { it.copy(widgetThemePreset = preset) } },
                            label = { Text(preset.label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("widget_theme_${preset.name.lowercase()}")
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        haptics.confirm()
                        onRefreshWidgets()
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("studio_refresh_widgets_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.w24_refresh_widgets_btn))
                }
            }
        }
    }
}
