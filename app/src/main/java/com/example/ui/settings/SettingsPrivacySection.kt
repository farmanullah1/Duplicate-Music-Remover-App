package com.example.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.Formatters
import com.example.core.PersistedSafGrant
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.settings.AppSettings
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

@Composable
internal fun PermissionsModeCard(
    context: Context,
    diagnostics: DiagnosticsLogger,
    onShowSnackbar: (String) -> Unit
) {
    val mode = StorageAccess.mode(context)
    SafaiCard(tonal = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_storage_perm_mode),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when (mode) {
                        StorageAccess.Mode.FULL -> stringResource(R.string.settings_perm_full)
                        StorageAccess.Mode.MEDIA_ONLY -> stringResource(R.string.settings_perm_media)
                        StorageAccess.Mode.NONE -> stringResource(R.string.settings_perm_none)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (mode != StorageAccess.Mode.FULL && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Button(
                    onClick = {
                        val res = SafeFileActions.openSystemIntent(
                            context = context,
                            primaryIntent = StorageAccess.allFilesIntent(context),
                            fallbackIntent = StorageAccess.appDetailsIntent(context),
                            diagnostics = diagnostics,
                            errorMessage = "Could not open storage permission settings"
                        )
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.settings_grant_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrivacyCenterCard(
    settings: AppSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    safGrants: List<PersistedSafGrant>,
    diagnosticsCount: Int,
    onToggleCloudAi: (Boolean) -> Unit,
    onRevokeSafGrant: (String) -> Unit,
    onLaunchSafPicker: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    SafaiCard(
        tonal = true,
        modifier = Modifier
            .animateContentSize()
            .testTag("privacy_center_card")
    ) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.settings_privacy_title),
            subtitle = if (settings.cloudAiEnabled) {
                stringResource(R.string.settings_privacy_sub_ai)
            } else {
                stringResource(R.string.settings_privacy_sub_offline)
            },
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "privacy_center_toggle",
            badgeText = if (settings.cloudAiEnabled) stringResource(R.string.settings_privacy_badge_ai) else stringResource(R.string.settings_privacy_badge_offline),
            badgeTint = if (settings.cloudAiEnabled) Warning else Success
        )
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
                        Text(
                            text = stringResource(R.string.settings_privacy_cloud_advisor),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (settings.cloudAiEnabled && settings.cloudAiConsentGrantedAtMs > 0L) {
                                "Enabled on ${Formatters.formatDate(settings.cloudAiConsentGrantedAtMs)}. Only runs when you tap an AI button."
                            } else {
                                stringResource(R.string.settings_privacy_ai_off_desc)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.cloudAiEnabled,
                        onCheckedChange = onToggleCloudAi,
                        modifier = Modifier.testTag("privacy_cloud_ai_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = stringResource(R.string.settings_privacy_backup_iso),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.settings_privacy_keystore),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = stringResource(R.string.settings_privacy_saf_title, safGrants.size),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.settings_privacy_saf_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                safGrants.forEach { grant ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = grant.displayPath,
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onRevokeSafGrant(grant.uriString) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.settings_privacy_revoke), color = Danger, maxLines = 1)
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    OutlinedButton(
                        onClick = onLaunchSafPicker,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("privacy_grant_saf_btn")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_privacy_grant_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenDiagnostics,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("privacy_open_diagnostics_btn")
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_privacy_logs_btn, diagnosticsCount), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScanningSettingsCard(
    context: Context,
    settings: AppSettings,
    expanded: Boolean,
    diagnostics: DiagnosticsLogger,
    onToggleExpanded: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRemoveExcludedFolder: (String) -> Unit,
    onOpenAddExcludedFolder: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
        CollapsibleSectionHeader(
            title = stringResource(R.string.settings_section_scanning),
            subtitle = stringResource(R.string.settings_scan_subtitle, settings.minFileSizeKb, settings.excludedFolders.size),
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "settings_scanning_toggle"
        )
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = Spacing.sm)) {
                SettingSwitchRow(stringResource(R.string.settings_scan_audio), settings.scanAudio) {
                    onUpdateSettings { s -> s.copy(scanAudio = it) }
                }
                SettingSwitchRow(stringResource(R.string.settings_scan_images), settings.scanImages) {
                    onUpdateSettings { s -> s.copy(scanImages = it) }
                }
                SettingSwitchRow(stringResource(R.string.settings_scan_videos), settings.scanVideos) {
                    onUpdateSettings { s -> s.copy(scanVideos = it) }
                }
                SettingSwitchRow(stringResource(R.string.settings_scan_docs), settings.scanDocuments) {
                    onUpdateSettings { s -> s.copy(scanDocuments = it) }
                }
                SettingSwitchRow(stringResource(R.string.settings_scan_archives), settings.scanArchivesApks) {
                    onUpdateSettings { s -> s.copy(scanArchivesApks = it) }
                }
                SettingSwitchRow(stringResource(R.string.settings_skip_hidden), settings.skipHiddenFolders) {
                    onUpdateSettings { s -> s.copy(skipHiddenFolders = it) }
                }
                SettingSwitchRow(stringResource(R.string.settings_scan_delta), settings.deltaSyncEnabled) {
                    onUpdateSettings { s -> s.copy(deltaSyncEnabled = it) }
                }
                SettingSwitchRow(stringResource(R.string.settings_scan_video_sim), settings.videoSimilarityEnabled) {
                    onUpdateSettings { s -> s.copy(videoSimilarityEnabled = it) }
                }

                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.settings_scan_min_size, settings.minFileSizeKb),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = settings.minFileSizeKb.toFloat(),
                    onValueChange = { onUpdateSettings { s -> s.copy(minFileSizeKb = it.toInt()) } },
                    valueRange = 0f..1024f,
                    steps = 8
                )

                Spacer(Modifier.height(Spacing.xs))
                SettingActionRow(
                    title = stringResource(R.string.settings_scan_stopping_title),
                    subtitle = stringResource(R.string.settings_scan_stopping_sub),
                    onClick = {
                        val res = SafeFileActions.openSystemIntent(
                            context = context,
                            primaryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                            fallbackIntent = StorageAccess.appDetailsIntent(context),
                            diagnostics = diagnostics,
                            errorMessage = "Could not open battery optimization settings"
                        )
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    }
                )

                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.settings_scan_excluded_title, settings.excludedFolders.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                settings.excludedFolders.forEach { folder ->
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
                            onClick = { onRemoveExcludedFolder(folder) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.settings_scan_remove_cd), tint = Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Button(
                    onClick = onOpenAddExcludedFolder,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.settings_scan_add_excluded), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SettingActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun CollapsibleSectionHeader(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    tag: String,
    badgeText: String? = null,
    badgeTint: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            if (badgeText != null) {
                SafetyBadgeChip(text = badgeText, tint = badgeTint)
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

enum class PrivacyCheckId {
    OFFLINE_MODE,
    RECYCLE_RETENTION,
    VAULT_AUTO_LOCK,
    PROTECTED_FOLDERS,
    CONFIRM_BATCH_DELETE
}

data class PrivacyCheckItem(
    val id: PrivacyCheckId,
    val passed: Boolean
)

data class PrivacyHealthChecklist(
    val items: List<PrivacyCheckItem>,
    val scorePercent: Int,
    val passedCount: Int,
    val totalCount: Int
)

fun evaluatePrivacyHealth(settings: AppSettings): PrivacyHealthChecklist {
    val items = listOf(
        PrivacyCheckItem(PrivacyCheckId.OFFLINE_MODE, !settings.cloudAiEnabled),
        PrivacyCheckItem(PrivacyCheckId.RECYCLE_RETENTION, settings.trashRetentionDays >= 14),
        PrivacyCheckItem(PrivacyCheckId.VAULT_AUTO_LOCK, settings.vaultAutoLockSeconds in 1..300),
        PrivacyCheckItem(PrivacyCheckId.PROTECTED_FOLDERS, settings.protectedFolders.isNotEmpty()),
        PrivacyCheckItem(PrivacyCheckId.CONFIRM_BATCH_DELETE, settings.confirmBatchDeletes)
    )
    val passed = items.count { it.passed }
    val total = items.size
    return PrivacyHealthChecklist(
        items = items,
        scorePercent = if (total == 0) 0 else (passed * 100) / total,
        passedCount = passed,
        totalCount = total
    )
}

fun applyPrivacyHealthFix(settings: AppSettings, checkId: PrivacyCheckId): AppSettings =
    when (checkId) {
        PrivacyCheckId.OFFLINE_MODE -> settings.copy(cloudAiEnabled = false, cloudAiConsentGrantedAtMs = 0L)
        PrivacyCheckId.RECYCLE_RETENTION -> settings.copy(trashRetentionDays = settings.trashRetentionDays.coerceAtLeast(30))
        PrivacyCheckId.VAULT_AUTO_LOCK -> settings.copy(vaultAutoLockSeconds = 120)
        PrivacyCheckId.PROTECTED_FOLDERS -> settings // opens folder picker dialog in UI
        PrivacyCheckId.CONFIRM_BATCH_DELETE -> settings.copy(confirmBatchDeletes = true)
    }

@Composable
internal fun PrivacyHealthChecklistCard(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    onFixCheck: ((PrivacyCheckId) -> Unit)? = null
) {
    val checklist = evaluatePrivacyHealth(settings)
    val accentTint = when {
        checklist.scorePercent >= 80 -> Success
        checklist.scorePercent >= 40 -> Warning
        else -> Danger
    }

    SafaiCard(
        tonal = true,
        modifier = modifier.testTag("privacy_health_checklist_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.privacy_health_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.privacy_health_score, checklist.passedCount, checklist.totalCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SafetyBadgeChip(
                    text = "${checklist.scorePercent}%",
                    tint = accentTint
                )
            }

            LinearProgressIndicator(
                progress = { (checklist.scorePercent / 100f).coerceIn(0f, 1f) },
                color = accentTint,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                    .testTag("privacy_health_progress")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            checklist.items.forEach { item ->
                val (labelRes, descRes) = when (item.id) {
                    PrivacyCheckId.OFFLINE_MODE ->
                        R.string.privacy_check_offline_title to if (item.passed) R.string.privacy_check_offline_ok else R.string.privacy_check_offline_tip
                    PrivacyCheckId.RECYCLE_RETENTION ->
                        R.string.privacy_check_retention_title to if (item.passed) R.string.privacy_check_retention_ok else R.string.privacy_check_retention_tip
                    PrivacyCheckId.VAULT_AUTO_LOCK ->
                        R.string.privacy_check_autolock_title to if (item.passed) R.string.privacy_check_autolock_ok else R.string.privacy_check_autolock_tip
                    PrivacyCheckId.PROTECTED_FOLDERS ->
                        R.string.privacy_check_protected_title to if (item.passed) R.string.privacy_check_protected_ok else R.string.privacy_check_protected_tip
                    PrivacyCheckId.CONFIRM_BATCH_DELETE ->
                        R.string.privacy_check_confirm_title to if (item.passed) R.string.privacy_check_confirm_ok else R.string.privacy_check_confirm_tip
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Icon(
                        imageVector = if (item.passed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (item.passed) Success else Warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(descRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!item.passed && onFixCheck != null) {
                        TextButton(
                            onClick = { onFixCheck(item.id) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("privacy_fix_${item.id.name.lowercase()}")
                        ) {
                            Text(
                                text = stringResource(
                                    if (item.id == PrivacyCheckId.PROTECTED_FOLDERS) {
                                        R.string.privacy_check_add_btn
                                    } else {
                                        R.string.privacy_check_fix_btn
                                    }
                                ),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

