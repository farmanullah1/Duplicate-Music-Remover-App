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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Storage Permission Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when (mode) {
                        StorageAccess.Mode.FULL -> "All Files Access (deep disk & junk cleaning enabled)"
                        StorageAccess.Mode.MEDIA_ONLY -> "Media Only Access (system dialog required for deletes)"
                        StorageAccess.Mode.NONE -> "No storage permissions granted"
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
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Grant All")
                }
            }
        }
    }
}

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
            title = "Privacy & Data Control Center",
            subtitle = if (settings.cloudAiEnabled) {
                "Core offline · Cloud AI opted in · Backup isolated"
            } else {
                "100% Offline mode · Vault & DB excluded from backups"
            },
            expanded = expanded,
            onToggle = onToggleExpanded,
            tag = "privacy_center_toggle",
            badgeText = if (settings.cloudAiEnabled) "Cloud AI On" else "Offline",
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
                            text = "Optional Cloud AI Advisor",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (settings.cloudAiEnabled && settings.cloudAiConsentGrantedAtMs > 0L) {
                                "Enabled on ${Formatters.formatDate(settings.cloudAiConsentGrantedAtMs)}. Only runs when you tap an AI button."
                            } else {
                                "Off by default. Core scanning, duplicate matching, and cleaning stay 100% offline."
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
                    text = "• Backup isolation: Private Vault, Recycle Bin, PIN hashes, Room database, and diagnostics logs are excluded from Android cloud backups.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "• Vault keys stay on-device in Hardware Keystore. Export .safai-vault backups before uninstalling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = "Scoped Folder Grants (${safGrants.size})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Android 11+ restricts direct access to Android/data and Android/obb. Optionally grant persistent access to specific folders or SD cards.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                safGrants.forEach { grant ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = grant.displayPath,
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onRevokeSafGrant(grant.uriString) }) {
                            Text("Revoke", color = Danger)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    OutlinedButton(
                        onClick = onLaunchSafPicker,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("privacy_grant_saf_btn")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Grant Folder")
                    }
                    OutlinedButton(
                        onClick = onOpenDiagnostics,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("privacy_open_diagnostics_btn")
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Logs ($diagnosticsCount)")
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
            subtitle = "Min ${settings.minFileSizeKb} KB · ${settings.excludedFolders.size} excluded",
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
                SettingSwitchRow("Delta-sync fast rescan (skip unchanged folders)", settings.deltaSyncEnabled) {
                    onUpdateSettings { s -> s.copy(deltaSyncEnabled = it) }
                }
                SettingSwitchRow("Similar re-encoded video detection (keyframe dHash)", settings.videoSimilarityEnabled) {
                    onUpdateSettings { s -> s.copy(videoSimilarityEnabled = it) }
                }

                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = "Minimum file size: ${settings.minFileSizeKb} KB",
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
                    title = "Scan keeps stopping?",
                    subtitle = "Allow Safai to run in the background (ignore battery optimization)",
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
                    text = "Excluded Folders (${settings.excludedFolders.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                settings.excludedFolders.forEach { folder ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(folder, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onRemoveExcludedFolder(folder) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Button(
                    onClick = onOpenAddExcludedFolder,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Add Excluded Folder")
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
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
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
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
