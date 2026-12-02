package com.example.ui.home

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.data.ai.AdvisorTargetTool
import com.example.data.db.ScanCheckpointEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.data.scan.ScanPhase
import com.example.data.scan.ScanState
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.domain.usecase.BloatAnomaly
import com.example.domain.usecase.StorageGrowthDiff
import com.example.ui.components.HealthScoreCard
import com.example.ui.components.PermissionCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.StatPill
import com.example.ui.components.WeeklyGrowthInsightsCard
import com.example.ui.nav.Route
import com.example.ui.theme.Danger
import com.example.ui.theme.Gold400
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import com.example.ui.theme.brandGradientFor
import com.example.ui.theme.heroBrushFor

internal fun LazyListScope.addHomeOverviewPrimary(
    context: Context,
    stats: HomeStats?,
    scanHistory: List<ScanSessionEntity>,
    scanState: ScanState,
    settings: AppSettings,
    isSmartCleaning: Boolean,
    scannedFolder: String?,
    hasExternalChanges: Boolean,
    aiAdvisorState: AiAdvisorUiState,
    storageDiff: StorageGrowthDiff?,
    bloatAnomalies: List<BloatAnomaly>,
    activeCheckpoint: ScanCheckpointEntity?,
    showPermissionCard: Boolean,
    showScanMenu: Boolean,
    isDark: Boolean,
    palette: AccentPalette,
    onSetShowScanMenu: (Boolean) -> Unit,
    onShowFolderDialog: () -> Unit,
    onShowUnreadableDialog: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onRequestScan: () -> Unit,
    onForceFullScan: () -> Unit,
    onTriggerScanWithNotifCheck: () -> Unit,
    onCancelScan: () -> Unit,
    onPrepareSmartPlan: () -> Unit,
    onDismissLowSpaceAlert: () -> Unit,
    onResumeInterruptedScan: () -> Unit,
    onDiscardCheckpoint: () -> Unit,
    onExploreStorage: () -> Unit,
    onSelectSavingsGoal: (Long) -> Unit,
    onAnalyzeAi: () -> Unit,
    onAiAction: (AdvisorTargetTool) -> Unit,
    onNavigateToJunk: () -> Unit,
    onNavigateToStorage: () -> Unit,
    onNavigateToQuickFolders: () -> Unit,
    onNavigateToDuplicates: (String?) -> Unit,
    onNavigateToRoute: (Route) -> Unit
) {
    val totalDeviceBytes = stats?.totalBytes ?: 0L
    val freeBytes = stats?.freeBytes ?: Long.MAX_VALUE
    val freeRatio = if (totalDeviceBytes > 0L) freeBytes.toFloat() / totalDeviceBytes.toFloat() else 1f
    val thresholdRatio = settings.lowSpaceAlertThresholdPercent.coerceIn(3, 35) / 100f
    val isAlertDismissed = System.currentTimeMillis() < settings.lowSpaceAlertDismissedUntilMs
    if (!isAlertDismissed && (freeBytes < 1_000_000_000L || (totalDeviceBytes > 0L && freeRatio < thresholdRatio))) {
        item {
            LowSpaceAlertBanner(
                freeBytes = freeBytes,
                freePercent = (freeRatio * 100f).toInt().coerceIn(0, 100),
                onCleanNow = onNavigateToJunk,
                onSmartRules = { onNavigateToRoute(Route.SmartRules) },
                onDismiss = onDismissLowSpaceAlert
            )
        }
    }

    val checkpoint = activeCheckpoint
    if (checkpoint != null && scanState !is ScanState.Running) {
        item {
            ResumeScanBanner(
                processedCount = checkpoint.processedCount,
                totalCandidates = checkpoint.totalCandidates,
                phase = checkpoint.phase,
                onResume = onResumeInterruptedScan,
                onDiscard = onDiscardCheckpoint
            )
        }
    }

    if (showPermissionCard) {
        item {
            PermissionCard(
                title = stringResource(R.string.perm_all_files_title),
                text = stringResource(R.string.perm_all_files_desc),
                buttonLabel = stringResource(R.string.perm_all_files_button),
                onClick = onRequestPermission
            )
        }
    }

    if (StorageAccess.isPartialMediaAccess(context)) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAppDetails)
            ) {
                Row(
                    modifier = Modifier.padding(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Partial Photo Access (Selected Only)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Safai can only see photos you selected. Tap to allow all photos in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }

    if (hasExternalChanges) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRequestScan)
            ) {
                Row(
                    modifier = Modifier.padding(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Files changed on storage",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "New or modified files detected since last scan. Tap to rescan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }

    item {
        SafaiCard(
            brush = brandGradientFor(palette, isDark),
            onClick = onPrepareSmartPlan
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White
                        )
                        Text(
                            text = stringResource(R.string.home_smart_clean_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        text = stringResource(R.string.home_smart_clean_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
                Button(
                    onClick = onPrepareSmartPlan,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0F172A)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    enabled = !isSmartCleaning
                ) {
                    if (isSmartCleaning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Analyzing…",
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = "Clean Safe",
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    item {
        HealthScoreCard(
            stats = stats,
            history = scanHistory,
            onNavigateRoute = onNavigateToRoute,
            onExploreStorage = onExploreStorage
        )
    }

    item {
        WeeklySavingsGoalCard(
            settings = settings,
            onSelectGoalBytes = onSelectSavingsGoal
        )
    }

    if (storageDiff != null || stats?.lastScanAt != null) {
        item {
            WeeklyGrowthInsightsCard(
                diff = storageDiff,
                anomalies = bloatAnomalies,
                onInspectStorage = onNavigateToStorage,
                onCleanQuickFolders = onNavigateToQuickFolders
            )
        }
    }

    item {
        AiCleanupAdvisorCard(
            state = aiAdvisorState,
            onAnalyze = onAnalyzeAi,
            onActionClick = onAiAction
        )
    }

    item {
        SafaiCard(brush = heroBrushFor(palette, isDark)) {
            AnimatedContent(
                targetState = scanState,
                transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
                label = "scan_hero_morph"
            ) { targetState ->
                when (targetState) {
                    is ScanState.Idle -> {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                        modifier = Modifier.size(54.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_hero_scan),
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = stringResource(R.string.home_scan_hero_title),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        val lastScan = stats?.lastScanAt
                                        Text(
                                            text = if (lastScan == null) stringResource(R.string.home_scan_hero_never)
                                            else "Last scan: " + Formatters.formatDate(lastScan),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                }

                                if (StorageAccess.mode(context) == StorageAccess.Mode.FULL) {
                                    Box {
                                        IconButton(onClick = { onSetShowScanMenu(true) }) {
                                            Icon(
                                                Icons.Rounded.MoreVert,
                                                contentDescription = "Scan options",
                                                tint = Color.White
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showScanMenu,
                                            onDismissRequest = { onSetShowScanMenu(false) },
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Scan a folder…") },
                                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                                                onClick = {
                                                    onSetShowScanMenu(false)
                                                    onShowFolderDialog()
                                                }
                                            )
                                            if (scannedFolder != null) {
                                                DropdownMenuItem(
                                                    text = { Text("Scan entire storage") },
                                                    leadingIcon = { Icon(Icons.Rounded.Storage, contentDescription = null) },
                                                    onClick = {
                                                        onSetShowScanMenu(false)
                                                        onRequestScan()
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Force full rescan (bypass delta)") },
                                                leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                                                onClick = {
                                                    onSetShowScanMenu(false)
                                                    onForceFullScan()
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (scannedFolder != null) {
                                Spacer(Modifier.height(Spacing.xs))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White.copy(alpha = 0.15f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Target: $scannedFolder",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = onRequestScan,
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Clear folder",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(Spacing.md))
                            PrimaryButton(
                                text = if (scannedFolder != null) "Scan This Folder" else stringResource(R.string.home_scan_button),
                                onClick = onTriggerScanWithNotifCheck,
                                icon = Icons.Rounded.Radar,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_scan_btn")
                            )

                            if (stats?.lastScanAt == null) {
                                Spacer(Modifier.height(Spacing.xs))
                                Text(
                                    text = "The first scan can take several minutes on large libraries. You can leave the app.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.75f),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    is ScanState.Running -> {
                        val p = targetState.progress
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 3.dp,
                                        color = Color.White
                                    )
                                    Text(
                                        text = when (p.phase) {
                                            ScanPhase.ENUMERATING -> "Discovering files…"
                                            ScanPhase.READING_INFO -> "Reading file info…"
                                            ScanPhase.HASHING -> "Checking exact matches…"
                                            ScanPhase.COMPARING -> "Grouping duplicates…"
                                            ScanPhase.SAVING -> "Saving results…"
                                            ScanPhase.DONE -> "Finishing up…"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                TextButton(onClick = onCancelScan) {
                                    Text(stringResource(R.string.home_cancel), color = Warning)
                                }
                            }
                            Spacer(Modifier.height(Spacing.sm))

                            if (p.total > 0) {
                                val progressFraction = (p.processed.toFloat() / p.total.toFloat()).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = Color.White,
                                    trackColor = Color.White.copy(alpha = 0.22f)
                                )
                                Spacer(Modifier.height(Spacing.xs))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${p.processed} of ${p.total} files",
                                        style = MonoMetricStyle,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                    Text(
                                        text = if (p.groupsFound > 0) "${p.groupsFound} sets found" else "",
                                        style = MonoMetricStyle,
                                        color = Gold400
                                    )
                                }
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = Color.White,
                                    trackColor = Color.White.copy(alpha = 0.22f)
                                )
                            }

                            if (p.throttleLabel != null) {
                                Spacer(Modifier.height(Spacing.xs))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .semantics { liveRegion = LiveRegionMode.Polite }
                                        .testTag("scan_throttle_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BatterySaver,
                                            contentDescription = null,
                                            tint = Gold400,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = p.throttleLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            if (p.currentPath.isNotBlank()) {
                                Spacer(Modifier.height(Spacing.xs))
                                Text(
                                    text = p.currentPath,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    is ScanState.Finished -> {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Success)
                                Text(
                                    text = "Scan Completed",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            Spacer(Modifier.height(Spacing.md))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatPill(
                                    icon = Icons.Rounded.Description,
                                    value = targetState.filesScanned.toString(),
                                    label = "Scanned"
                                )
                                StatPill(
                                    icon = Icons.Rounded.ContentCopy,
                                    value = targetState.groups.toString(),
                                    label = "Sets",
                                    tint = Gold400
                                )
                                StatPill(
                                    icon = Icons.Rounded.DeleteSweep,
                                    value = Formatters.formatBytes(targetState.reclaimableBytes),
                                    label = "Can free",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (targetState.unreadable > 0) {
                                Spacer(Modifier.height(Spacing.xs))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.clickable(onClick = onShowUnreadableDialog)
                                ) {
                                    Icon(
                                        Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = Warning,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${targetState.unreadable} files could not be read (tap to view)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Warning,
                                        textDecoration = TextDecoration.Underline
                                    )
                                }
                            }
                            Spacer(Modifier.height(Spacing.md))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                PrimaryButton(
                                    text = stringResource(R.string.home_review_duplicates),
                                    onClick = { onNavigateToDuplicates(null) },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = onRequestScan,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) {
                                    Text(stringResource(R.string.home_scan_again))
                                }
                            }
                        }
                    }

                    is ScanState.Failed -> {
                        Column {
                            Text(
                                text = "Scan Failed: ${targetState.message}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Danger
                            )
                            Spacer(Modifier.height(Spacing.sm))
                            PrimaryButton(
                                text = "Retry Scan",
                                onClick = onRequestScan,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun hasPostNotificationsPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else true
}
