package com.example.ui.settings

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.data.settings.AccentPalette
import com.example.data.settings.DuplicateRulePreset
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.ThemeMode
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.service.SafaiQuickCleanTileService
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@Composable
fun SettingsScreen(
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            SettingsViewModel(
                context = c.context,
                settingsRepository = c.settingsRepository,
                scanSessionDao = c.database.scanSessionDao(),
                scannedFileDao = c.database.scannedFileDao(),
                fileRepository = c.fileRepository,
                exclusionDao = c.database.exclusionDao(),
                diagnostics = c.diagnosticsLogger
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val exclusions by viewModel.exclusions.collectAsStateWithLifecycle()
    val exclusionCount by viewModel.exclusionCount.collectAsStateWithLifecycle()
    val diagnosticsEntries by viewModel.diagnosticsEntries.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    var showFolderDialog by remember { mutableStateOf<String?>(null) } // "excluded", "priority", or "protected"
    var showExclusionsDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showVaultPinSetupDialog by remember { mutableStateOf(false) }
    var showSafetyTourModal by remember { mutableStateOf(false) }
    var diagSeverityFilter by remember { mutableStateOf<com.example.core.DiagnosticsSeverity?>(null) }
    var hasCrashLog by remember { mutableStateOf(viewModel.hasCrashLog()) }

    var scanningExpanded by rememberSaveable { mutableStateOf(false) }
    var cleaningExpanded by rememberSaveable { mutableStateOf(true) }
    var autoCleanExpanded by rememberSaveable { mutableStateOf(false) }
    var vaultSecurityExpanded by rememberSaveable { mutableStateOf(false) }
    var matchingExpanded by rememberSaveable { mutableStateOf(false) }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsv(uri) { success ->
                onShowSnackbar(if (success) "Report exported successfully" else "Failed to export report")
            }
        }
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.settings_title),
        error = errorState,
        onRetryError = { viewModel.clearError() },
        onDismissError = { viewModel.clearError() },
        modifier = modifier
    ) { contentModifier ->
        val permissionsCard: @Composable () -> Unit = {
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
                                val res = com.example.core.SafeFileActions.openSystemIntent(
                                    context = context,
                                    primaryIntent = StorageAccess.allFilesIntent(context),
                                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                                    diagnostics = appContainer.diagnosticsLogger,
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

        val scanningCard: @Composable () -> Unit = {
            SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
                CollapsibleSectionHeader(
                    title = stringResource(R.string.settings_section_scanning),
                    subtitle = "Min ${settings.minFileSizeKb} KB · ${settings.excludedFolders.size} excluded",
                    expanded = scanningExpanded,
                    onToggle = { scanningExpanded = !scanningExpanded },
                    tag = "settings_scanning_toggle"
                )
                AnimatedVisibility(visible = scanningExpanded) {
                    Column(modifier = Modifier.padding(top = Spacing.sm)) {
                        SettingSwitchRow(stringResource(R.string.settings_scan_audio), settings.scanAudio) {
                            viewModel.updateSettings { s -> s.copy(scanAudio = it) }
                        }
                        SettingSwitchRow(stringResource(R.string.settings_scan_images), settings.scanImages) {
                            viewModel.updateSettings { s -> s.copy(scanImages = it) }
                        }
                        SettingSwitchRow(stringResource(R.string.settings_scan_videos), settings.scanVideos) {
                            viewModel.updateSettings { s -> s.copy(scanVideos = it) }
                        }
                        SettingSwitchRow(stringResource(R.string.settings_scan_docs), settings.scanDocuments) {
                            viewModel.updateSettings { s -> s.copy(scanDocuments = it) }
                        }
                        SettingSwitchRow(stringResource(R.string.settings_scan_archives), settings.scanArchivesApks) {
                            viewModel.updateSettings { s -> s.copy(scanArchivesApks = it) }
                        }
                        SettingSwitchRow(stringResource(R.string.settings_skip_hidden), settings.skipHiddenFolders) {
                            viewModel.updateSettings { s -> s.copy(skipHiddenFolders = it) }
                        }
                        SettingSwitchRow("Delta-sync fast rescan (skip unchanged folders)", settings.deltaSyncEnabled) {
                            viewModel.updateSettings { s -> s.copy(deltaSyncEnabled = it) }
                        }
                        SettingSwitchRow("Similar re-encoded video detection (keyframe dHash)", settings.videoSimilarityEnabled) {
                            viewModel.updateSettings { s -> s.copy(videoSimilarityEnabled = it) }
                        }

                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = "Minimum file size: ${settings.minFileSizeKb} KB",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = settings.minFileSizeKb.toFloat(),
                            onValueChange = { viewModel.updateSettings { s -> s.copy(minFileSizeKb = it.toInt()) } },
                            valueRange = 0f..1024f,
                            steps = 8
                        )

                        Spacer(Modifier.height(Spacing.xs))
                        SettingActionRow(
                            title = "Scan keeps stopping?",
                            subtitle = "Allow Safai to run in the background (ignore battery optimization)",
                            onClick = {
                                val res = com.example.core.SafeFileActions.openSystemIntent(
                                    context = context,
                                    primaryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                                    diagnostics = appContainer.diagnosticsLogger,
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
                                IconButton(onClick = { viewModel.removeExcludedFolder(folder) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Button(
                            onClick = { showFolderDialog = "excluded" },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Add Excluded Folder")
                        }
                    }
                }
            }
        }

        val cleaningCard: @Composable () -> Unit = {
            SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
                CollapsibleSectionHeader(
                    title = stringResource(R.string.settings_section_cleaning),
                    subtitle = "${settings.duplicateRulePreset.label} · ${settings.protectedFolders.size} protected · ${settings.trashRetentionDays}d bin",
                    expanded = cleaningExpanded,
                    onToggle = { cleaningExpanded = !cleaningExpanded },
                    tag = "settings_cleaning_toggle"
                )
                AnimatedVisibility(visible = cleaningExpanded) {
                    Column(modifier = Modifier.padding(top = Spacing.sm)) {
                        Text("Default Duplicate Rule Preset", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            DuplicateRulePreset.entries.take(2).forEach { preset ->
                                val selected = settings.duplicateRulePreset == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setDuplicateRulePreset(preset) },
                                    label = { Text(preset.label) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            DuplicateRulePreset.entries.drop(2).forEach { preset ->
                                val selected = settings.duplicateRulePreset == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setDuplicateRulePreset(preset) },
                                    label = { Text(preset.label) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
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
                            text = "Files inside protected folders are never selected for deletion by rule presets or Smart Clean.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            listOf("DCIM/Camera", "Music", "Documents").forEach { quick ->
                                val active = settings.protectedFolders.any { it.equals(quick, ignoreCase = true) || it.endsWith("/$quick") }
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        if (active) viewModel.removeProtectedFolder(quick)
                                        else viewModel.addProtectedFolder(quick)
                                    },
                                    label = { Text(quick.substringAfterLast('/')) },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(active),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }
                        settings.protectedFolders.forEach { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(folder, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.removeProtectedFolder(folder) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove protected folder", tint = Danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { showFolderDialog = "protected" },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("add_protected_folder_btn")
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Browse Protected Folder")
                        }

                        Spacer(Modifier.height(Spacing.sm))
                        Text("Recycle Bin Retention Period", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            listOf(7, 14, 30, 60).forEach { days ->
                                val selected = settings.trashRetentionDays == days
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.updateSettings { it.copy(trashRetentionDays = days) } },
                                    label = { Text("$days days") },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(Spacing.xs))
                        Text("Low-Space Alert Threshold", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            listOf(5, 10, 15, 20).forEach { pct ->
                                val selected = settings.lowSpaceAlertThresholdPercent == pct
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.updateSettings { it.copy(lowSpaceAlertThresholdPercent = pct) } },
                                    label = { Text("$pct% free") },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(Modifier.height(Spacing.xs))
                        SettingSwitchRow("Confirm batch deletions", settings.confirmBatchDeletes) {
                            viewModel.updateSettings { s -> s.copy(confirmBatchDeletes = it) }
                        }
                        SettingSwitchRow("Weekly auto-scan (charging & idle only)", settings.autoScanWeekly) {
                            viewModel.updateSettings { s -> s.copy(autoScanWeekly = it) }
                        }
                        SettingSwitchRow("Monthly cleanup reminder", settings.cleanupReminder) {
                            viewModel.updateSettings { s -> s.copy(cleanupReminder = it) }
                        }
                        SettingSwitchRow("Folder bloat spike alerts", settings.bloatAnomalyAlertsEnabled) {
                            viewModel.updateSettings { s -> s.copy(bloatAnomalyAlertsEnabled = it) }
                        }
                        if (settings.bloatAnomalyAlertsEnabled) {
                            Spacer(Modifier.height(Spacing.xs))
                            Text("Bloat Spike Alert Threshold", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                listOf(250 to "250 MB", 500 to "500 MB", 1024 to "1 GB").forEach { (mb, label) ->
                                    val selected = settings.bloatSpikeThresholdMb == mb
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.updateSettings { it.copy(bloatSpikeThresholdMb = mb) } },
                                        label = { Text(label) },
                                        colors = safaiFilterChipColors(),
                                        border = safaiFilterChipBorder(selected),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(Spacing.xs))
                        SettingActionRow(
                            title = "Ignored duplicate pairs",
                            subtitle = if (exclusionCount == 0) "No pairs currently ignored" else "$exclusionCount pairs ignored from scanning",
                            onClick = { showExclusionsDialog = true }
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
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(folder, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.removePriorityFolder(folder) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Button(
                            onClick = { showFolderDialog = "priority" },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Add Priority Folder")
                        }
                    }
                }
            }
        }

        val autoCleanCard: @Composable () -> Unit = {
            SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
                CollapsibleSectionHeader(
                    title = "Smart Auto-Clean Rules",
                    subtitle = if (settings.autoCleanWeekly) "Weekly schedule active" else "Paused · tap to configure",
                    expanded = autoCleanExpanded,
                    onToggle = { autoCleanExpanded = !autoCleanExpanded },
                    tag = "settings_autoclean_toggle",
                    badgeText = if (settings.autoCleanWeekly) "Active" else "Off",
                    badgeTint = if (settings.autoCleanWeekly) Success else MaterialTheme.colorScheme.onSurfaceVariant
                )
                AnimatedVisibility(visible = autoCleanExpanded) {
                    Column(modifier = Modifier.padding(top = Spacing.sm)) {
                        SettingSwitchRow("Enable weekly Smart Auto-Clean (charging & idle)", settings.autoCleanWeekly) {
                            viewModel.updateSettings { s -> s.copy(autoCleanWeekly = it) }
                        }
                        SettingSwitchRow("Temp logs & residual crash files", settings.autoCleanTempLogs) {
                            viewModel.updateSettings { s -> s.copy(autoCleanTempLogs = it) }
                        }
                        SettingSwitchRow("Cached image thumbnails", settings.autoCleanThumbnails) {
                            viewModel.updateSettings { s -> s.copy(autoCleanThumbnails = it) }
                        }
                        SettingSwitchRow("Zero-byte files & empty folders", settings.autoCleanEmptyItems) {
                            viewModel.updateSettings { s -> s.copy(autoCleanEmptyItems = it) }
                        }
                        SettingSwitchRow("Superseded APK installers (Trash)", settings.autoCleanOldApks) {
                            viewModel.updateSettings { s -> s.copy(autoCleanOldApks = it) }
                        }
                        SettingSwitchRow("Weekly cleanup digest notification", settings.weeklyDigestEnabled) {
                            viewModel.updateSettings { s -> s.copy(weeklyDigestEnabled = it) }
                        }

                        if (settings.autoCleanOldApks) {
                            Spacer(Modifier.height(Spacing.xs))
                            Text("APK installer age threshold", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                listOf(14, 30, 60).forEach { days ->
                                    val selected = settings.autoCleanOldApksDays == days
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.updateSettings { it.copy(autoCleanOldApksDays = days) } },
                                        label = { Text("${days}d+") },
                                        colors = safaiFilterChipColors(),
                                        border = safaiFilterChipBorder(selected),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(Spacing.xs))
                        Text("Quick Folders stale threshold", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            listOf(30, 60, 90).forEach { days ->
                                val selected = settings.autoCleanQuickFoldersDays == days
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.updateSettings { it.copy(autoCleanQuickFoldersDays = days) } },
                                    label = { Text("${days}d+") },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(selected),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(Spacing.xs))
                        OutlinedButton(
                            onClick = {
                                viewModel.runAutoCleanNow()
                                onShowSnackbar("Background Auto-Clean queued")
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("run_autoclean_now_btn")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run Auto-Clean Now")
                        }

                        if (settings.lastAutoCleanAtMs > 0L) {
                            Spacer(Modifier.height(Spacing.xs))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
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

        val savingsGoalCard: @Composable () -> Unit = {
            val goalBytes = settings.storageSavingsGoalBytes.coerceAtLeast(1L)
            val progressFraction = (settings.weeklyGoalProgressBytes.toFloat() / goalBytes.toFloat()).coerceIn(0f, 1f)
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Weekly Savings Goal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${Formatters.formatBytes(settings.weeklyGoalProgressBytes)} / ${Formatters.formatBytes(goalBytes)} this week",
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    SafetyBadgeChip(
                        text = "${settings.cleanupStreakWeeks}w streak",
                        icon = Icons.Rounded.LocalFireDepartment,
                        tint = if (settings.cleanupStreakWeeks > 0) Gold400 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(Spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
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
                            onClick = { viewModel.setSavingsGoalBytes(bytes) },
                            label = { Text(label) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        val vaultDisguiseCard: @Composable () -> Unit = {
            SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
                CollapsibleSectionHeader(
                    title = "Private Vault Disguise PIN",
                    subtitle = if (settings.vaultDisguiseEnabled) "Disguised Calculator Keypad enabled" else "Standard Biometric lock active",
                    expanded = vaultSecurityExpanded,
                    onToggle = { vaultSecurityExpanded = !vaultSecurityExpanded },
                    tag = "settings_vault_disguise_toggle",
                    badgeText = if (settings.vaultDisguiseEnabled) "Disguised" else "Off",
                    badgeTint = if (settings.vaultDisguiseEnabled) Success else MaterialTheme.colorScheme.onSurfaceVariant
                )
                AnimatedVisibility(visible = vaultSecurityExpanded) {
                    Column(
                        modifier = Modifier.padding(top = Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = "Replace the Vault lock screen with a working Calculator keypad. Type your Real PIN and press '=' to unlock your vault, or type an optional Decoy PIN to open an empty decoy view.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Button(
                                onClick = { showVaultPinSetupDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("configure_vault_pin_btn")
                            ) {
                                Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (settings.vaultDisguiseEnabled) "Update PINs" else "Set Disguise PIN")
                            }
                            if (settings.vaultDisguiseEnabled) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.disableVaultDisguise()
                                        onShowSnackbar("Calculator disguise disabled")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("disable_vault_pin_btn")
                                ) {
                                    Text("Disable", color = Danger)
                                }
                            }
                        }
                    }
                }
            }
        }

        val appearanceCard: @Composable () -> Unit = {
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.SCHEDULE -> "Night"
                            else -> mode.name.lowercase().replaceFirstChar { it.uppercase() }
                        }
                        val selected = settings.themeMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                            label = { Text(label) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
                NightScheduleHoursPicker(
                    startHour = settings.nightStartHour,
                    endHour = settings.nightEndHour,
                    scheduleEnabled = settings.themeMode == ThemeMode.SCHEDULE,
                    onUpdateHours = { start, end ->
                        viewModel.updateSettings { it.copy(nightStartHour = start, nightEndHour = end) }
                    }
                )
                Spacer(Modifier.height(Spacing.xs))
                LightSurfaceStyleSelector(
                    selected = settings.lightSurfaceStyle,
                    onSelect = { style -> viewModel.updateSettings { it.copy(lightSurfaceStyle = style) } }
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
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.updateSettings {
                                        it.copy(accentPalette = pal, dynamicColor = false)
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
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
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.xs))
                Text("Text Size Comfort", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    com.example.data.settings.FontScalePreset.entries.forEach { preset ->
                        val selected = settings.fontScalePreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.updateSettings { it.copy(fontScalePreset = preset) } },
                            label = { Text(preset.label) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xs))
                SettingSwitchRow("AMOLED pure black background", settings.amoledBlack) {
                    viewModel.updateSettings { s -> s.copy(amoledBlack = it) }
                }
                SettingSwitchRow("Auto-Dark on Battery Saver", settings.autoDarkOnBatterySaver) {
                    viewModel.updateSettings { s -> s.copy(autoDarkOnBatterySaver = it) }
                }
                SettingSwitchRow("High-contrast card borders & text", settings.highContrastMode) {
                    viewModel.updateSettings { s -> s.copy(highContrastMode = it) }
                }
                SettingSwitchRow("Material You dynamic color", settings.dynamicColor) {
                    viewModel.updateSettings { s -> s.copy(dynamicColor = it) }
                }
                SettingSwitchRow("Haptic feedback", settings.haptics) {
                    viewModel.updateSettings { s -> s.copy(haptics = it) }
                }
                SettingSwitchRow("Reduce motion (instant animations)", settings.reduceMotion) {
                    viewModel.updateSettings { s -> s.copy(reduceMotion = it) }
                }

                if (settings.dismissedTips.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.xs))
                    SettingActionRow(
                        title = "Show guided tips again",
                        subtitle = "${settings.dismissedTips.size} dismissed tip(s) will reappear",
                        onClick = {
                            viewModel.updateSettings { s -> s.copy(dismissedTips = emptySet()) }
                            onShowSnackbar("Guided tips restored")
                        }
                    )
                }

                Spacer(Modifier.height(Spacing.xs))
                SettingActionRow(
                    title = "Replay Interactive Safety Tour",
                    subtitle = "Review Protected Folders, 30-day Recycle Bin Undo, Simulator & Shredder",
                    onClick = { showSafetyTourModal = true }
                )
            }
        }

        val historyCard: @Composable () -> Unit = {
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
                    onClick = { csvLauncher.launch("safai_duplicates_report_${System.currentTimeMillis()}.csv") },
                    icon = Icons.Rounded.Download,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        val matchingCard: @Composable () -> Unit = {
            SafaiCard(tonal = true, modifier = Modifier.animateContentSize()) {
                CollapsibleSectionHeader(
                    title = "How Matching Works",
                    subtitle = "Exact bytes · visual similarity · audio tags",
                    expanded = matchingExpanded,
                    onToggle = { matchingExpanded = !matchingExpanded },
                    tag = "settings_matching_toggle"
                )
                AnimatedVisibility(visible = matchingExpanded) {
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

        val quickTileCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = Spacing.sm)
                    ) {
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
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("settings_add_qs_tile_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Tile")
                    }
                }
            }
        }

        val diagnosticsCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Diagnostics & Health",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${diagnosticsEntries.size} recent event(s) logged locally",
                            style = MonoMetricStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showDiagnosticsDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("open_diagnostics_btn")
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View Log")
                    }
                }
            }
        }

        val aboutCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Text(
                    text = stringResource(R.string.settings_section_about),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = "Safai v4.0",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val shareIntent = viewModel.shareCrashLogIntent()
                                if (shareIntent != null) {
                                    val res = com.example.core.SafeFileActions.openSystemIntent(
                                        context = context,
                                        primaryIntent = Intent.createChooser(shareIntent, "Share crash log"),
                                        diagnostics = appContainer.diagnosticsLogger,
                                        errorMessage = "No app available to share crash log"
                                    )
                                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share Crash Log")
                        }
                        TextButton(
                            onClick = {
                                viewModel.clearCrashLog()
                                hasCrashLog = false
                                onShowSnackbar("Crash log cleared")
                            }
                        ) {
                            Text("Clear", color = Danger)
                        }
                    }
                }
            }
        }

        TwoPaneSplitLayout(
            modifier = contentModifier.padding(horizontal = Spacing.md),
            primaryWeight = 0.48f,
            secondaryWeight = 0.52f,
            primaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(end = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.lg)
                ) {
                    item { permissionsCard() }
                    item { scanningCard() }
                    item { cleaningCard() }
                    item { autoCleanCard() }
                    item { savingsGoalCard() }
                }
            },
            secondaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.lg)
                ) {
                    item { vaultDisguiseCard() }
                    item { quickTileCard() }
                    item { appearanceCard() }
                    item { historyCard() }
                    item { matchingCard() }
                    item { diagnosticsCard() }
                    item { aboutCard() }
                }
            },
            compactContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.lg)
                ) {
                    item { permissionsCard() }
                    item { scanningCard() }
                    item { cleaningCard() }
                    item { autoCleanCard() }
                    item { savingsGoalCard() }
                    item { vaultDisguiseCard() }
                    item { quickTileCard() }
                    item { appearanceCard() }
                    item { historyCard() }
                    item { matchingCard() }
                    item { diagnosticsCard() }
                    item { aboutCard() }
                }
            }
        )
    }

    // Folder selection dialog
    if (showFolderDialog != null) {
        val root = Environment.getExternalStorageDirectory()
        var currentDir by remember { mutableStateOf(root) }
        val subDirs: List<File> = currentDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: emptyList()

        AlertDialog(
            onDismissRequest = { showFolderDialog = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Select Folder") },
            text = {
                Column(modifier = Modifier.heightIn(max = 300.dp)) {
                    Text(currentDir.absolutePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(Spacing.xs))
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        if (currentDir.parentFile != null && currentDir != root) {
                            item {
                                TextButton(onClick = { currentDir = currentDir.parentFile!! }) {
                                    Text(".. (Up one level)")
                                }
                            }
                        }
                        items(subDirs) { d ->
                            TextButton(
                                onClick = { currentDir = d },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = CatArchive)
                                    Text(d.name, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val path = currentDir.absolutePath
                        if (showFolderDialog == "excluded") viewModel.addExcludedFolder(path)
                        else if (showFolderDialog == "priority") viewModel.addPriorityFolder(path)
                        else if (showFolderDialog == "protected") viewModel.addProtectedFolder(path)
                        showFolderDialog = null
                    }
                ) {
                    Text("Select This Folder")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFolderDialog = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Ignored Pairs Dialog
    if (showExclusionsDialog) {
        AlertDialog(
            onDismissRequest = { showExclusionsDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ignored Pairs (${exclusions.size})")
                    if (exclusions.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                viewModel.clearAllExclusions()
                                onShowSnackbar("All ignored pairs cleared")
                            }
                        ) {
                            Text("Clear all", color = Danger)
                        }
                    }
                }
            },
            text = {
                if (exclusions.isEmpty()) {
                    Text("You haven't ignored any pairs.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(exclusions) { exclusion ->
                            var nameA by remember { mutableStateOf<String?>(null) }
                            var nameB by remember { mutableStateOf<String?>(null) }
                            LaunchedEffect(exclusion) {
                                nameA = viewModel.getFileNameForHash(exclusion.hashA) ?: "(file removed)"
                                nameB = viewModel.getFileNameForHash(exclusion.hashB) ?: "(file removed)"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(nameA ?: "Loading…", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text("↔ " + (nameB ?: "Loading…"), style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.removeExclusion(exclusion) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Danger, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExclusionsDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Diagnostics Log Dialog
    if (showDiagnosticsDialog) {
        val visibleDiagEntries = remember(diagnosticsEntries, diagSeverityFilter) {
            diagnosticsEntries.reversed().filter { entry ->
                diagSeverityFilter == null || entry.severity == diagSeverityFilter
            }
        }
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Diagnostics (${visibleDiagEntries.size})")
                    if (diagnosticsEntries.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                viewModel.clearDiagnostics()
                                onShowSnackbar("Diagnostics log cleared")
                            }
                        ) {
                            Text("Clear", color = Danger)
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        listOf(
                            null to "All",
                            com.example.core.DiagnosticsSeverity.ERROR to "Errors",
                            com.example.core.DiagnosticsSeverity.WARNING to "Warnings"
                        ).forEach { (sev, label) ->
                            val selected = diagSeverityFilter == sev
                            FilterChip(
                                selected = selected,
                                onClick = { diagSeverityFilter = sev },
                                label = { Text(label) },
                                colors = safaiFilterChipColors(),
                                border = safaiFilterChipBorder(selected),
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                    if (visibleDiagEntries.isEmpty()) {
                        Text(
                            text = if (diagnosticsEntries.isEmpty()) {
                                "No errors or warnings recorded. Safai is running cleanly."
                            } else {
                                "No entries match this filter."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            items(visibleDiagEntries) { entry ->
                                val sevColor = when (entry.severity) {
                                    com.example.core.DiagnosticsSeverity.ERROR -> Danger
                                    com.example.core.DiagnosticsSeverity.WARNING -> Warning
                                    com.example.core.DiagnosticsSeverity.INFO -> MaterialTheme.colorScheme.primary
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(Spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${entry.severity.name} · ${entry.subsystem.name}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = sevColor
                                            )
                                            Text(
                                                text = Formatters.formatDate(entry.timestampMs),
                                                style = MonoMetricStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = entry.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (!entry.detail.isNullOrBlank()) {
                                            Text(
                                                text = entry.detail,
                                                style = MonoMetricStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    TextButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cb.setPrimaryClip(android.content.ClipData.newPlainText("Safai Diagnostics", viewModel.exportDiagnosticsText()))
                            onShowSnackbar("Diagnostics copied to clipboard")
                        }
                    ) {
                        Text("Copy")
                    }
                    TextButton(
                        onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Safai Diagnostics Log")
                                putExtra(Intent.EXTRA_TEXT, viewModel.exportDiagnosticsText())
                            }
                            val res = com.example.core.SafeFileActions.openSystemIntent(
                                context = context,
                                primaryIntent = Intent.createChooser(share, "Share diagnostics"),
                                diagnostics = appContainer.diagnosticsLogger,
                                errorMessage = "No app available to share diagnostics"
                            )
                            if (!res.success && res.message != null) onShowSnackbar(res.message)
                        }
                    ) {
                        Text("Share")
                    }
                    Button(onClick = { showDiagnosticsDialog = false }) {
                        Text("Close")
                    }
                }
            }
        )
    }

    if (showVaultPinSetupDialog) {
        var realPin by remember { mutableStateOf("") }
        var decoyPin by remember { mutableStateOf("") }
        var pinErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showVaultPinSetupDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Configure Calculator Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        text = "Enter numeric PINs (4+ digits). Press '=' on the disguised calculator keypad to unlock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = realPin,
                        onValueChange = { if (it.length <= 10 && it.all { c -> c.isDigit() }) realPin = it },
                        label = { Text("Real Vault PIN (4+ digits)") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("setup_real_pin_input")
                    )
                    OutlinedTextField(
                        value = decoyPin,
                        onValueChange = { if (it.length <= 10 && it.all { c -> c.isDigit() }) decoyPin = it },
                        label = { Text("Decoy PIN (optional, shows empty vault)") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("setup_decoy_pin_input")
                    )
                    if (pinErr != null) {
                        Text(pinErr!!, style = MaterialTheme.typography.labelSmall, color = Danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setVaultDisguisePins(realPin, decoyPin)
                            .onSuccess {
                                showVaultPinSetupDialog = false
                                onShowSnackbar("Vault Calculator Disguise PIN saved")
                            }
                            .onFailure { err ->
                                pinErr = err.localizedMessage ?: "Invalid PIN"
                            }
                    },
                    modifier = Modifier.testTag("save_vault_pin_btn")
                ) {
                    Text("Save PINs")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVaultPinSetupDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSafetyTourModal) {
        SafetyTourSheet(
            onFinish = {
                showSafetyTourModal = false
                viewModel.updateSettings { it.copy(safetyTourCompleted = true) }
                onShowSnackbar("Safety Tour completed")
            },
            onDismiss = { showSafetyTourModal = false }
        )
    }
}

@Composable
private fun SettingSwitchRow(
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
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SettingActionRow(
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
private fun CollapsibleSectionHeader(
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
