package com.example.ui.home

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.StorageAccess
import com.example.data.ai.AdvisorTargetTool
import com.example.data.db.ScanCheckpointEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.data.scan.ScanProfile
import com.example.data.scan.ScanState
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.CustomizationDefaults
import com.example.domain.usecase.BloatAnomaly
import com.example.domain.usecase.StorageGrowthDiff
import com.example.ui.components.CleanupGoalPresetsRow
import com.example.ui.components.HealthScoreCard
import com.example.ui.components.IconBadge
import com.example.ui.components.PermissionCard
import com.example.ui.components.SafaiCard
import com.example.ui.components.WeeklyGrowthInsightsCard
import com.example.ui.nav.Route
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
import com.example.ui.theme.glassSpecularRim

internal fun LazyListScope.addHomeOverviewPrimary(
    context: Context,
    stats: HomeStats?,
    scanHistory: List<ScanSessionEntity>,
    scanState: ScanState,
    settings: AppSettings,
    isSmartCleaning: Boolean,
    scannedFolder: String?,
    hasExternalChanges: Boolean,
    selectedScanProfile: ScanProfile,
    showPermissionUpgradeBanner: Boolean,
    aiAdvisorState: AiAdvisorUiState,
    storageDiff: StorageGrowthDiff?,
    bloatAnomalies: List<BloatAnomaly>,
    activeCheckpoint: ScanCheckpointEntity?,
    showPermissionCard: Boolean,
    showScanMenu: Boolean,
    isDark: Boolean,
    palette: AccentPalette,
    insightsExpanded: Boolean = false,
    onToggleInsights: () -> Unit = {},
    onSetShowScanMenu: (Boolean) -> Unit,
    onSelectScanProfile: (ScanProfile) -> Unit,
    onDismissPermissionUpgradeBanner: () -> Unit,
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
    onNavigateToRoute: (Route) -> Unit,
    sectionFilter: String? = null,
    onRunScanPreset: (com.example.data.settings.ScanPreset) -> Unit = {},
    onSaveScanPreset: (com.example.data.settings.ScanPreset) -> Unit = {},
    onDeleteScanPreset: (String) -> Unit = {},
    onHeroDoubleTap: () -> Unit = {},
    onTriggerQuickAction: (com.example.data.settings.HomeQuickActionId) -> Unit = {}
) {
    val totalDeviceBytes = stats?.totalBytes ?: 0L
    val freeBytes = stats?.freeBytes ?: Long.MAX_VALUE
    val freeRatio = if (totalDeviceBytes > 0L) freeBytes.toFloat() / totalDeviceBytes.toFloat() else 1f
    val thresholdRatio = settings.lowSpaceAlertThresholdPercent.coerceIn(3, 35) / 100f
    val isAlertDismissed = System.currentTimeMillis() < settings.lowSpaceAlertDismissedUntilMs
    val showLowSpace = settings.showHomeLowSpaceAlert && !isAlertDismissed && (freeBytes < 1_000_000_000L || (totalDeviceBytes > 0L && freeRatio < thresholdRatio))
    val checkpoint = activeCheckpoint
    val isPartialAccess = StorageAccess.isPartialMediaAccess(context)

    // Hero Scan card block
    if (sectionFilter == null || sectionFilter == CustomizationDefaults.CARD_HERO) {
    item {
        if (settings.homeHeroStyle == com.example.data.settings.HomeHeroStyle.FULL_GAUGE) {
            HomeScanHeroCard(
                context = context,
                stats = stats,
                scanState = scanState,
                scannedFolder = scannedFolder,
                selectedScanProfile = selectedScanProfile,
                showScanMenu = showScanMenu,
                isDark = isDark,
                palette = palette,
                onSetShowScanMenu = onSetShowScanMenu,
                onSelectScanProfile = onSelectScanProfile,
                onShowFolderDialog = onShowFolderDialog,
                onShowUnreadableDialog = onShowUnreadableDialog,
                onRequestScan = onRequestScan,
                onForceFullScan = onForceFullScan,
                onTriggerScanWithNotifCheck = onTriggerScanWithNotifCheck,
                onCancelScan = onCancelScan,
                onNavigateToDuplicates = onNavigateToDuplicates,
                scanPresets = settings.scanPresets,
                onRunScanPreset = onRunScanPreset,
                onSaveScanPreset = onSaveScanPreset,
                onDeleteScanPreset = onDeleteScanPreset,
                showStorageBar = settings.showHomeStorageBar
            )
        } else {
            CompactHomeHeroVariant(
                style = settings.homeHeroStyle,
                stats = stats,
                scanState = scanState,
                onScanNow = onTriggerScanWithNotifCheck,
                onDoubleTap = onHeroDoubleTap,
                showStorageBar = settings.showHomeStorageBar
            )
        }
    }

    item(key = "home_quick_action_dock_item") {
        HomeQuickActionDock(
            actions = settings.homeQuickActions,
            onTrigger = onTriggerQuickAction
        )
    }

    item {
        SafaiCard(
            tonal = true,
            onClick = onPrepareSmartPlan,
            modifier = Modifier.testTag("home_smart_clean_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val density = LocalDensity.current
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.img_smart_clean_banner)
                } else null
                val smartBannerReq = remember(context, density.density) {
                    val wPx = with(density) { 68.dp.roundToPx().coerceAtLeast(108) }
                    val hPx = with(density) { 48.dp.roundToPx().coerceAtLeast(72) }
                    ImageRequest.Builder(context)
                        .data(R.drawable.img_smart_clean_banner)
                        .size(wPx, hPx)
                        .crossfade(true)
                        .build()
                }
                Row(
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .size(width = 68.dp, height = 48.dp)
                            .glassSpecularRim(
                                cornerRadius = GlassTokens.RecessedCornerRadius,
                                topColor = Color.White.copy(alpha = 0.28f),
                                bottomColor = Color.Transparent,
                                topSheenAlpha = 0.12f
                            )
                    ) {
                        AsyncImage(
                            model = smartBannerReq,
                            contentDescription = null,
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_smart_clean_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            val reclaimable = stats?.reclaimableBytes ?: 0L
                            if (reclaimable > 0L) {
                                Surface(
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                                ) {
                                    Text(
                                        text = com.example.core.Formatters.formatBytes(reclaimable),
                                        style = com.example.ui.theme.MonoMetricStyle.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.home_smart_clean_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = onPrepareSmartPlan,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    enabled = !isSmartCleaning,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    if (isSmartCleaning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.home_smart_clean_analyzing),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.home_smart_clean_button),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    item(key = "home_goal_presets_item") {
        CleanupGoalPresetsRow(
            onFreeSpaceFast = onPrepareSmartPlan,
            onCleanGallery = { onNavigateToRoute(Route.PhotoAudit) },
            onSocialSlim = { onNavigateToRoute(Route.SocialCleaner) },
            onSafeTidy = { onNavigateToDuplicates(null) }
        )
    }
    }

    if (sectionFilter == null || sectionFilter == CustomizationDefaults.CARD_ALERTS) {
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

    if (showLowSpace) {
        item {
            LowSpaceAlertBanner(
                freeBytes = freeBytes,
                freePercent = (freeRatio * 100f).toInt().coerceIn(0, 100),
                onCleanNow = onNavigateToJunk,
                onSmartRules = { onNavigateToRoute(Route.SmartRules) },
                onAnalyzeVideos = { onNavigateToRoute(Route.MediaAnalyzer) },
                onDismiss = onDismissLowSpaceAlert
            )
        }
    }

    if (settings.pinnedFolders.isNotEmpty()) {
        item(key = "home_pinned_folders_strip") {
            PinnedFoldersStrip(
                folders = settings.pinnedFolders,
                onOpenFolder = { onNavigateToQuickFolders() }
            )
        }
    }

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

    if (isPartialAccess) {
        item {
            Surface(
                shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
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
                            text = stringResource(R.string.home_partial_photo_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = stringResource(R.string.home_partial_photo_desc),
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
                shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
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
                            text = stringResource(R.string.home_files_changed_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.home_files_changed_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }

    if (showPermissionUpgradeBanner && scanState !is ScanState.Running) {
        item {
            PermissionUpgradeBannerCard(
                onFullRescanNow = onForceFullScan,
                onDismiss = onDismissPermissionUpgradeBanner
            )
        }
    }
    }

    if (sectionFilter == null || sectionFilter == CustomizationDefaults.CARD_INSIGHTS) {
    val expandedInsights = insightsExpanded || aiAdvisorState !is AiAdvisorUiState.Idle
    item {
        val goalPct = (
            (settings.weeklyGoalProgressBytes.toFloat() / settings.storageSavingsGoalBytes.coerceAtLeast(1L).toFloat()) * 100f
            ).toInt().coerceIn(0, 100)
        SafaiCard(
            tonal = true,
            modifier = Modifier.testTag("home_insights_collapsible_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                    .clickable(onClick = onToggleInsights)
                    .padding(vertical = 2.dp)
                    .testTag("home_insights_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.weight(1f)
                ) {
                    IconBadge(
                        icon = Icons.Rounded.Insights,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 40.dp
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.home_insights_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.home_insights_subtitle, goalPct),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expandedInsights) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expandedInsights) stringResource(R.string.home_insights_collapse_cd) else stringResource(R.string.home_insights_expand_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (expandedInsights) {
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
    }
    }
}
