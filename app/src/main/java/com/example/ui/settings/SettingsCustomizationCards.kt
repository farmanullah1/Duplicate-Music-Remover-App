package com.example.ui.settings

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.data.settings.AppSettings
import com.example.data.settings.CornerStylePreset
import com.example.data.settings.CustomizationDefaults
import com.example.data.settings.GlassSurfacePreset
import com.example.data.settings.HapticStrength
import com.example.data.settings.ListDensityPreset
import com.example.data.settings.SettingsBackupParseResult
import com.example.ui.components.GlassDialog
import com.example.ui.components.SafaiCard
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceGlassDensityControls(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = stringResource(R.string.custom_glass_style_label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            GlassSurfacePreset.entries.forEach { preset ->
                val selected = settings.glassSurfacePreset == preset
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateSettings { it.copy(glassSurfacePreset = preset) } },
                    label = { Text(preset.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("glass_style_${preset.name.lowercase()}")
                )
            }
        }

        Text(
            text = stringResource(R.string.custom_corner_style_label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            CornerStylePreset.entries.forEach { preset ->
                val selected = settings.cornerStylePreset == preset
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateSettings { it.copy(cornerStylePreset = preset) } },
                    label = { Text(preset.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("corner_style_${preset.name.lowercase()}")
                )
            }
        }

        Text(
            text = stringResource(R.string.custom_list_density_label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            ListDensityPreset.entries.forEach { preset ->
                val selected = settings.listDensityPreset == preset
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateSettings { it.copy(listDensityPreset = preset) } },
                    label = { Text(preset.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("list_density_${preset.name.lowercase()}")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsLayoutCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onResetLayout: () -> Unit
) {
    val orderedCards = CustomizationDefaults.normalizeHomeCardOrder(settings.homeCardOrder)
    val hiddenCards = settings.hiddenHomeCards
    val visibleCount = orderedCards.count { it !in hiddenCards }

    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.custom_layout_section_title),
            subtitle = stringResource(R.string.custom_layout_section_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_layout_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(
                    text = stringResource(R.string.custom_start_tab_label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    val normalizedStart = CustomizationDefaults.normalizeStartTabRoute(settings.startTabRoute)
                    CustomizationDefaults.START_TAB_OPTIONS.forEach { (routeKey, label) ->
                        val selected = normalizedStart == routeKey
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateSettings { it.copy(startTabRoute = routeKey) } },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("start_tab_$routeKey")
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xxs))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(Spacing.xxs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.custom_home_cards_label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onResetLayout,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("home_cards_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.custom_home_cards_reset),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                orderedCards.forEachIndexed { index, cardId ->
                    val label = homeCardLabel(cardId)
                    val isVisible = cardId !in hiddenCards
                    val canMoveUp = index > 0
                    val canMoveDown = index < orderedCards.lastIndex
                    val canHide = !isVisible || visibleCount > 1

                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = Spacing.sm, end = Spacing.xxs, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isVisible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (canMoveUp) {
                                        val mutable = orderedCards.toMutableList()
                                        val tmp = mutable[index - 1]
                                        mutable[index - 1] = mutable[index]
                                        mutable[index] = tmp
                                        onUpdateSettings { it.copy(homeCardOrder = mutable) }
                                    }
                                },
                                enabled = canMoveUp,
                                modifier = Modifier.testTag("home_card_up_$cardId")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = stringResource(R.string.custom_move_up_cd, label),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (canMoveDown) {
                                        val mutable = orderedCards.toMutableList()
                                        val tmp = mutable[index + 1]
                                        mutable[index + 1] = mutable[index]
                                        mutable[index] = tmp
                                        onUpdateSettings { it.copy(homeCardOrder = mutable) }
                                    }
                                },
                                enabled = canMoveDown,
                                modifier = Modifier.testTag("home_card_down_$cardId")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = stringResource(R.string.custom_move_down_cd, label),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            val visCd = stringResource(R.string.custom_card_visibility_cd, label)
                            Switch(
                                checked = isVisible,
                                enabled = canHide,
                                onCheckedChange = { show ->
                                    onUpdateSettings { current ->
                                        val nextHidden = current.hiddenHomeCards.toMutableSet()
                                        if (show) {
                                            nextHidden.remove(cardId)
                                        } else {
                                            val curOrder = CustomizationDefaults.normalizeHomeCardOrder(current.homeCardOrder)
                                            val currentlyVisible = curOrder.count { it !in nextHidden }
                                            if (currentlyVisible > 1) {
                                                nextHidden.add(cardId)
                                            }
                                        }
                                        current.copy(hiddenHomeCards = nextHidden)
                                    }
                                },
                                modifier = Modifier
                                    .semantics { contentDescription = visCd }
                                    .testTag("home_card_toggle_$cardId")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun homeCardLabel(cardId: String): String = when (cardId) {
    CustomizationDefaults.CARD_ALERTS -> stringResource(R.string.custom_home_card_alerts)
    CustomizationDefaults.CARD_HERO -> stringResource(R.string.custom_home_card_hero)
    CustomizationDefaults.CARD_QUICK_TOOLS -> stringResource(R.string.custom_home_card_quick_tools)
    CustomizationDefaults.CARD_CATEGORIES -> stringResource(R.string.custom_home_card_categories)
    CustomizationDefaults.CARD_INSIGHTS -> stringResource(R.string.custom_home_card_insights)
    else -> cardId
}

@Composable
internal fun SettingsQuietHoursAndAlertsCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.custom_alerts_section_title),
            subtitle = stringResource(R.string.custom_alerts_section_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_quiet_hours_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                SettingSwitchRow(
                    title = stringResource(R.string.custom_quiet_hours_toggle),
                    checked = settings.quietHoursEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(quietHoursEnabled = enabled) }
                    }
                )
                AnimatedVisibility(visible = settings.quietHoursEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(
                            text = stringResource(
                                R.string.custom_quiet_window_label,
                                settings.quietStartHour,
                                settings.quietEndHour
                            ),
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                        QuietHourStepperRow(
                            label = stringResource(R.string.custom_quiet_start_label, settings.quietStartHour),
                            onDecrement = {
                                val next = (settings.quietStartHour + 23) % 24
                                onUpdateSettings { it.copy(quietStartHour = next) }
                            },
                            onIncrement = {
                                val next = (settings.quietStartHour + 1) % 24
                                onUpdateSettings { it.copy(quietStartHour = next) }
                            },
                            testTagPrefix = "quiet_start"
                        )
                        QuietHourStepperRow(
                            label = stringResource(R.string.custom_quiet_end_label, settings.quietEndHour),
                            onDecrement = {
                                val next = (settings.quietEndHour + 23) % 24
                                onUpdateSettings { it.copy(quietEndHour = next) }
                            },
                            onIncrement = {
                                val next = (settings.quietEndHour + 1) % 24
                                onUpdateSettings { it.copy(quietEndHour = next) }
                            },
                            testTagPrefix = "quiet_end"
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xxs))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(Spacing.xxs))

                SettingSwitchRow(
                    title = stringResource(R.string.custom_alert_low_space),
                    checked = settings.alertLowSpaceEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(alertLowSpaceEnabled = enabled) }
                    }
                )
                SettingSwitchRow(
                    title = stringResource(R.string.custom_alert_bloat_spike),
                    checked = settings.alertBloatSpikeEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(alertBloatSpikeEnabled = enabled) }
                    }
                )
                SettingSwitchRow(
                    title = stringResource(R.string.custom_alert_weekly_digest),
                    checked = settings.weeklyDigestEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(weeklyDigestEnabled = enabled) }
                    }
                )
                SettingSwitchRow(
                    title = stringResource(R.string.custom_alert_vault_backup),
                    checked = settings.alertVaultBackupEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(alertVaultBackupEnabled = enabled) }
                    }
                )
            }
        }
    }
}

@Composable
private fun QuietHourStepperRow(
    label: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier.testTag("${testTagPrefix}_dec")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "$label -"
                )
            }
            IconButton(
                onClick = onIncrement,
                modifier = Modifier.testTag("${testTagPrefix}_inc")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "$label +"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsVaultAutoLockSection(
    selectedSeconds: Int,
    onSelectSeconds: (Int) -> Unit
) {
    val normalized = CustomizationDefaults.normalizeVaultAutoLockSeconds(selectedSeconds)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = stringResource(R.string.custom_vault_autolock_label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            CustomizationDefaults.VAULT_AUTO_LOCK_OPTIONS.forEach { seconds ->
                val selected = normalized == seconds
                val label = when (seconds) {
                    0 -> stringResource(R.string.custom_vault_autolock_immediate)
                    30 -> stringResource(R.string.custom_vault_autolock_30s)
                    120 -> stringResource(R.string.custom_vault_autolock_2m)
                    300 -> stringResource(R.string.custom_vault_autolock_5m)
                    else -> stringResource(R.string.custom_vault_autolock_never)
                }
                FilterChip(
                    selected = selected,
                    onClick = { onSelectSeconds(seconds) },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("vault_autolock_$seconds")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsUnitsHapticsBackupCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onExportJsonBackup: () -> Unit,
    onImportJsonBackup: () -> Unit
) {
    val view = LocalView.current

    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.custom_prefs_backup_title),
            subtitle = stringResource(R.string.custom_prefs_backup_sub),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_units_backup_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(
                    text = stringResource(R.string.custom_byte_units_label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    FilterChip(
                        selected = !settings.useBinaryByteUnits,
                        onClick = { onUpdateSettings { it.copy(useBinaryByteUnits = false) } },
                        label = {
                            Text(
                                text = stringResource(R.string.custom_byte_units_decimal),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(!settings.useBinaryByteUnits),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("byte_units_decimal")
                    )
                    FilterChip(
                        selected = settings.useBinaryByteUnits,
                        onClick = { onUpdateSettings { it.copy(useBinaryByteUnits = true) } },
                        label = {
                            Text(
                                text = stringResource(R.string.custom_byte_units_binary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(settings.useBinaryByteUnits),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("byte_units_binary")
                    )
                }
                Text(
                    text = stringResource(
                        R.string.custom_byte_units_sample,
                        Formatters.formatBytes(1_000_000_000L, settings.useBinaryByteUnits)
                    ),
                    style = MonoMetricStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = stringResource(R.string.custom_haptics_strength_label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    HapticStrength.entries.forEach { strength ->
                        val selected = settings.hapticStrength == strength
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        hapticStrength = strength,
                                        haptics = strength != HapticStrength.OFF
                                    )
                                }
                                when (strength) {
                                    HapticStrength.OFF -> Unit
                                    HapticStrength.LIGHT -> view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    HapticStrength.MEDIUM -> view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    HapticStrength.STRONG -> view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                }
                            },
                            label = { Text(strength.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("haptic_strength_${strength.name.lowercase()}")
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xxs))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(Spacing.xxs))

                Text(
                    text = stringResource(R.string.custom_backup_security_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Button(
                        onClick = onExportJsonBackup,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("export_settings_json_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.custom_backup_export_btn),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onImportJsonBackup,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("import_settings_json_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Upload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.custom_backup_import_btn),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ImportBackupConfirmDialog(
    pending: SettingsBackupParseResult.Valid,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.custom_backup_import_title),
        text = {
            Text(
                text = stringResource(
                    R.string.custom_backup_import_body,
                    pending.settingsKeyCount,
                    pending.bundle.smartRules.size
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_import_backup_btn")
            ) {
                Text(stringResource(R.string.custom_backup_import_confirm), maxLines = 1)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel), maxLines = 1)
            }
        }
    )
}
