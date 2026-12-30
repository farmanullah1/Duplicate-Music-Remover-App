package com.example.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.data.settings.AppSettings
import com.example.data.settings.DuplicateRulePreset
import com.example.data.settings.SettingsRepository
import com.example.ui.components.GlassProgressIndicator
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Gold400
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CleaningSettingsCard(
    settings: AppSettings,
    exclusionCount: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectPreset: (DuplicateRulePreset) -> Unit,
    onAddProtectedFolder: (String) -> Unit,
    onRemoveProtectedFolder: (String) -> Unit,
    onOpenBrowseProtected: () -> Unit,
    onOpenExclusions: () -> Unit,
    onRemovePriorityFolder: (String) -> Unit,
    onOpenAddPriorityFolder: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.settings_section_cleaning),
            subtitle = "${settings.duplicateRulePreset.label} · ${settings.protectedFolders.size} protected · ${settings.trashRetentionDays}d bin",
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_cleaning_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = Spacing.sm)) {
                Text(stringResource(R.string.w22_default_duplicate_rule_prese_97610), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    DuplicateRulePreset.entries.forEach { preset ->
                        val selected = settings.duplicateRulePreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPreset(preset) },
                            label = { Text(preset.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Text(
                    text = settings.duplicateRulePreset.summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = "Protected Folder Allowlist (${settings.protectedFolders.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.w22_files_inside_protected_folde_3a167),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    listOf("DCIM/Camera", "Music", "Documents").forEach { quick ->
                        val active = settings.protectedFolders.any { it.equals(quick, ignoreCase = true) || it.endsWith("/$quick") }
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active) onRemoveProtectedFolder(quick)
                                else onAddProtectedFolder(quick)
                            },
                            label = { Text(quick.substringAfterLast('/'), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(active),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                settings.protectedFolders.forEach { folder ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = folder,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onRemoveProtectedFolder(folder) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove protected folder", tint = Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                OutlinedButton(
                    onClick = onOpenBrowseProtected,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_protected_folder_btn")
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.w22_browse_protected_folder_11d93), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Spacer(Modifier.height(Spacing.sm))
                Text(stringResource(R.string.w22_recycle_bin_retention_period_f59c1), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    listOf(7, 14, 30, 60).forEach { days ->
                        val selected = settings.trashRetentionDays == days
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateSettings { it.copy(trashRetentionDays = days) } },
                            label = { Text("$days days", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xs))
                Text(stringResource(R.string.w22_low_space_alert_threshold_0ac93), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    listOf(5, 10, 15, 20).forEach { pct ->
                        val selected = settings.lowSpaceAlertThresholdPercent == pct
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateSettings { it.copy(lowSpaceAlertThresholdPercent = pct) } },
                            label = { Text("$pct% free", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xs))
                SettingSwitchRow("Confirm batch deletions", settings.confirmBatchDeletes) {
                    onUpdateSettings { s -> s.copy(confirmBatchDeletes = it) }
                }
                SettingSwitchRow("Weekly auto-scan (charging & idle only)", settings.autoScanWeekly) {
                    onUpdateSettings { s -> s.copy(autoScanWeekly = it) }
                }
                SettingSwitchRow("Monthly cleanup reminder", settings.cleanupReminder) {
                    onUpdateSettings { s -> s.copy(cleanupReminder = it) }
                }
                SettingSwitchRow("Folder bloat spike alerts", settings.bloatAnomalyAlertsEnabled) {
                    onUpdateSettings { s -> s.copy(bloatAnomalyAlertsEnabled = it) }
                }
                if (settings.bloatAnomalyAlertsEnabled) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(stringResource(R.string.w22_bloat_spike_alert_threshold_e4eb0), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        listOf(250 to "250 MB", 500 to "500 MB", 1024 to "1 GB").forEach { (mb, label) ->
                            val selected = settings.bloatSpikeThresholdMb == mb
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateSettings { it.copy(bloatSpikeThresholdMb = mb) } },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = safaiFilterChipColors(),
                                border = safaiFilterChipBorder(selected),
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.xs))
                SettingActionRow(
                    title = "Ignored duplicate pairs",
                    subtitle = if (exclusionCount == 0) "No pairs currently ignored" else "$exclusionCount pairs ignored from scanning",
                    onClick = onOpenExclusions
                )

                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = "Priority Keep Folders (${settings.priorityFolders.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                settings.priorityFolders.forEach { folder ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = folder,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onRemovePriorityFolder(folder) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Button(
                    onClick = onOpenAddPriorityFolder,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.w22_add_priority_folder_e7e98), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutoCleanRulesCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRunAutoCleanNow: () -> Unit
) {
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = "Smart Auto-Clean Rules",
            subtitle = if (settings.autoCleanWeekly) "Weekly schedule active" else "Paused · tap to configure",
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_autoclean_toggle",
            badgeText = if (settings.autoCleanWeekly) "Active" else "Off",
            badgeTint = if (settings.autoCleanWeekly) Success else MaterialTheme.colorScheme.onSurfaceVariant
        )
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = Spacing.sm)) {
                SettingSwitchRow("Enable weekly Smart Auto-Clean (charging & idle)", settings.autoCleanWeekly) {
                    onUpdateSettings { s -> s.copy(autoCleanWeekly = it) }
                }
                SettingSwitchRow(
                    title = stringResource(R.string.settings_rules_preview_title),
                    checked = settings.autoCleanRequireRuleApproval
                ) {
                    onUpdateSettings { s -> s.copy(autoCleanRequireRuleApproval = it) }
                }
                Text(
                    text = stringResource(R.string.settings_rules_preview_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.xs)
                )
                SettingSwitchRow("Temp logs & residual crash files", settings.autoCleanTempLogs) {
                    onUpdateSettings { s -> s.copy(autoCleanTempLogs = it) }
                }
                SettingSwitchRow("Cached image thumbnails", settings.autoCleanThumbnails) {
                    onUpdateSettings { s -> s.copy(autoCleanThumbnails = it) }
                }
                SettingSwitchRow("Zero-byte files & empty folders", settings.autoCleanEmptyItems) {
                    onUpdateSettings { s -> s.copy(autoCleanEmptyItems = it) }
                }
                SettingSwitchRow("Superseded APK installers (Trash)", settings.autoCleanOldApks) {
                    onUpdateSettings { s -> s.copy(autoCleanOldApks = it) }
                }
                SettingSwitchRow("Weekly cleanup digest notification", settings.weeklyDigestEnabled) {
                    onUpdateSettings { s -> s.copy(weeklyDigestEnabled = it) }
                }

                if (settings.autoCleanOldApks) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(stringResource(R.string.w22_apk_installer_age_threshold_c1601), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        listOf(14, 30, 60).forEach { days ->
                            val selected = settings.autoCleanOldApksDays == days
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateSettings { it.copy(autoCleanOldApksDays = days) } },
                                label = { Text("${days}d+", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = safaiFilterChipColors(),
                                border = safaiFilterChipBorder(selected),
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.xs))
                Text(stringResource(R.string.w22_quick_folders_stale_threshol_535b1), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    listOf(30, 60, 90).forEach { days ->
                        val selected = settings.autoCleanQuickFoldersDays == days
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateSettings { it.copy(autoCleanQuickFoldersDays = days) } },
                            label = { Text("${days}d+", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xs))
                OutlinedButton(
                    onClick = onRunAutoCleanNow,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("run_autoclean_now_btn")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.w22_run_auto_clean_now_78a84), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (settings.lastAutoCleanAtMs > 0L) {
                    Spacer(Modifier.height(Spacing.xs))
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "Last run: ${Formatters.formatDate(settings.lastAutoCleanAtMs)} · Freed ${Formatters.formatBytes(settings.lastAutoCleanBytes)}",
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().padding(Spacing.sm)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SavingsGoalSettingsCard(
    settings: AppSettings,
    onSelectGoalBytes: (Long) -> Unit
) {
    val goalBytes = settings.storageSavingsGoalBytes.coerceAtLeast(1L)
    val progressFraction = (settings.weeklyGoalProgressBytes.toFloat() / goalBytes.toFloat()).coerceIn(0f, 1f)
    SafaiCard(tonal = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.w22_weekly_savings_goal_25fc1),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatBytes(settings.weeklyGoalProgressBytes)} / ${Formatters.formatBytes(goalBytes)} this week",
                    style = MonoMetricStyle,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SafetyBadgeChip(
                text = "${settings.cleanupStreakWeeks}w streak",
                icon = Icons.Rounded.LocalFireDepartment,
                tint = if (settings.cleanupStreakWeeks > 0) Gold400 else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        GlassProgressIndicator(progress = progressFraction)
        Spacer(Modifier.height(Spacing.xs))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            listOf(
                1_000_000_000L to "1 GB",
                2_000_000_000L to "2 GB",
                5_000_000_000L to "5 GB",
                10_000_000_000L to "10 GB"
            ).forEach { (bytes, label) ->
                val selected = settings.storageSavingsGoalBytes == bytes
                FilterChip(
                    selected = selected,
                    onClick = { onSelectGoalBytes(bytes) },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(selected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VaultDisguiseCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onConfigurePins: () -> Unit,
    onDisableDisguise: () -> Unit,
    onSelectBackupCadence: (Int) -> Unit = {},
    onSelectVaultAutoLockSeconds: (Int) -> Unit = {}
) {
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = "Private Vault Disguise PIN",
            subtitle = if (settings.vaultDisguiseEnabled) "Disguised Calculator Keypad enabled" else "Standard Biometric lock active",
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_vault_disguise_toggle",
            badgeText = if (settings.vaultDisguiseEnabled) "Disguised" else "Off",
            badgeTint = if (settings.vaultDisguiseEnabled) Success else MaterialTheme.colorScheme.onSurfaceVariant
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text(
                    text = stringResource(R.string.w22_replace_the_vault_lock_scree_b80c6),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Button(
                        onClick = onConfigurePins,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("configure_vault_pin_btn")
                    ) {
                        Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (settings.vaultDisguiseEnabled) "Update PINs" else "Set Disguise PIN",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (settings.vaultDisguiseEnabled) {
                        OutlinedButton(
                            onClick = onDisableDisguise,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("disable_vault_pin_btn")
                        ) {
                            Text(stringResource(R.string.w22_disable_bcfac), color = Danger, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(Spacing.xxs))
                val statusLabel = if (settings.lastVaultBackupAtMs > 0L) {
                    stringResource(R.string.vault_backup_last_date, Formatters.formatDate(settings.lastVaultBackupAtMs))
                } else {
                    stringResource(R.string.vault_backup_never_short)
                }
                val nowMs = System.currentTimeMillis()
                val backupHealthRes = when {
                    settings.isVaultBackupOverdue(nowMs) -> R.string.vault_backup_status_overdue
                    settings.hasNewVaultItemsSinceBackup -> R.string.vault_backup_status_new_items
                    else -> R.string.vault_backup_status_healthy
                }
                val backupHealthColor = when {
                    settings.isVaultBackupOverdue(nowMs) -> Danger
                    settings.hasNewVaultItemsSinceBackup -> MaterialTheme.colorScheme.tertiary
                    else -> Success
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.vault_backup_cadence_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = backupHealthColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.testTag("vault_backup_health_badge")
                    ) {
                        Text(
                            text = stringResource(backupHealthRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = backupHealthColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.vault_backup_cadence_sub, statusLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    SettingsRepository.VAULT_BACKUP_CADENCE_OPTIONS.forEach { days ->
                        val selected = settings.vaultBackupReminderDays == days
                        val label = if (days == 0) {
                            stringResource(R.string.vault_backup_cadence_off)
                        } else {
                            stringResource(R.string.vault_backup_cadence_days, days)
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectBackupCadence(days) },
                            label = { Text(label, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("vault_backup_cadence_$days")
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(Spacing.xxs))
                SettingsVaultAutoLockSection(
                    selectedSeconds = settings.vaultAutoLockSeconds,
                    onSelectSeconds = onSelectVaultAutoLockSeconds
                )
            }
        }
    }
}
