package com.example.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.ai.AdvisorTargetTool
import com.example.data.settings.AppSettings
import com.example.domain.usecase.SmartPlan
import com.example.domain.usecase.SmartSimulationReport
import com.example.ui.components.IconBadge
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

@Composable
fun WeeklySavingsGoalCard(
    settings: AppSettings,
    onSelectGoalBytes: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showGoalDialog by remember { mutableStateOf(false) }
    val target = settings.storageSavingsGoalBytes.coerceAtLeast(1L)
    val progress = settings.weeklyGoalProgressBytes.coerceAtLeast(0L)
    val fraction = (progress.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    val pct = (fraction * 100f).toInt().coerceIn(0, 100)

    SafaiCard(
        tonal = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_savings_goal_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Weekly Savings Goal",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (settings.cleanupStreakWeeks > 0 || settings.bestStreakWeeks > 0) {
                        val best = maxOf(settings.bestStreakWeeks, settings.cleanupStreakWeeks)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("home_streak_card")
                        ) {
                            Text(
                                text = "${settings.cleanupStreakWeeks}w · Best ${best}w",
                                style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                TextButton(
                    onClick = { showGoalDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_goal_edit_btn")
                ) {
                    Text(
                        text = "Target: ${Formatters.formatBytes(target)}",
                        style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (pct >= 100) Success else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${Formatters.formatBytes(progress)} reclaimed this week",
                    style = MonoMetricStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$pct%",
                    style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = if (pct >= 100) Success else MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    if (showGoalDialog) {
        val presets = listOf(
            1_000_000_000L to "1 GB / week (Light)",
            2_000_000_000L to "2 GB / week (Balanced)",
            5_000_000_000L to "5 GB / week (Ambitious)",
            10_000_000_000L to "10 GB / week (Deep Clean)"
        )
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Weekly Savings Target", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    presets.forEach { (bytes, label) ->
                        val selected = settings.storageSavingsGoalBytes == bytes
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectGoalBytes(bytes)
                                    showGoalDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGoalDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
fun AiCleanupAdvisorCard(
    state: AiAdvisorUiState,
    onAnalyze: () -> Unit,
    onActionClick: (AdvisorTargetTool) -> Unit,
    modifier: Modifier = Modifier
) {
    SafaiCard(
        tonal = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_ai_advisor_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    IconBadge(Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.primary, size = 38.dp)
                    Column {
                        Text(
                            text = "AI Cleanup Advisor",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Prioritized plan from your current scan stats",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onAnalyze,
                    enabled = state !is AiAdvisorUiState.Loading,
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("home_ai_analyze_btn")
                ) {
                    Text(if (state is AiAdvisorUiState.Success) "Refresh" else "Analyze")
                }
            }

            AnimatedContent(targetState = state, label = "ai_advisor_state") { current ->
                when (current) {
                    is AiAdvisorUiState.Idle -> {
                        Text(
                            text = "Tap Analyze to inspect duplicate bloat, APK installers, and quick-folder waste safely.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is AiAdvisorUiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.padding(vertical = Spacing.xs)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Building safe storage optimization plan…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    is AiAdvisorUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = current.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    is AiAdvisorUiState.Success -> {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(
                                text = current.advice.headline,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = current.advice.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            current.advice.actions.forEach { action ->
                                val priorityColor = when (action.priority.uppercase()) {
                                    "HIGH" -> Warning
                                    "LOW" -> Success
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                Surface(
                                    onClick = { onActionClick(action.targetTool) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = priorityColor.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = action.priority,
                                                        style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                                        color = priorityColor,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Text(
                                                    text = action.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (action.reason.isNotBlank()) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = action.reason,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = action.estimatedSavingsLabel,
                                                style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = "Open tool",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartCleanPlanSheet(
    plan: SmartPlan,
    hasScannedOnce: Boolean,
    onConfirm: (Set<String>) -> Unit,
    onScanNow: () -> Unit,
    onDismiss: () -> Unit,
    onSimulate: ((Set<String>) -> Unit)? = null
) {
    var includeDuplicates by remember(plan) { mutableStateOf(plan.exactDuplicateFiles.isNotEmpty()) }
    var includeJunk by remember(plan) { mutableStateOf(plan.junk.isNotEmpty()) }
    var includeApks by remember(plan) { mutableStateOf(plan.oldApks.isNotEmpty()) }
    var includeQuickFolders by remember(plan) { mutableStateOf(plan.staleQuickFolderItems.isNotEmpty()) }
    var includeSocial by remember(plan) { mutableStateOf(plan.socialCacheItems.isNotEmpty()) }

    val dupBytes = remember(plan) { plan.exactDuplicateFiles.sumOf { it.sizeBytes } }
    val junkBytes = remember(plan) { plan.junk.sumOf { it.totalBytes } }
    val apkBytes = remember(plan) { plan.oldApks.sumOf { it.sizeBytes } }
    val quickBytes = remember(plan) { plan.staleQuickFolderItems.sumOf { it.file.sizeBytes } }
    val socialBytes = remember(plan) { plan.socialCacheItems.sumOf { it.sizeBytes } }

    val selectedBytes = (if (includeDuplicates) dupBytes else 0L) +
        (if (includeJunk) junkBytes else 0L) +
        (if (includeApks) apkBytes else 0L) +
        (if (includeQuickFolders) quickBytes else 0L) +
        (if (includeSocial) socialBytes else 0L)

    val selectedPaths = remember(
        plan,
        includeDuplicates,
        includeJunk,
        includeApks,
        includeQuickFolders,
        includeSocial
    ) {
        buildSet {
            if (includeDuplicates) plan.exactDuplicateFiles.forEach { add(it.path) }
            if (includeJunk) plan.junk.forEach { cat -> cat.items.forEach { add(it.path) } }
            if (includeApks) plan.oldApks.forEach { add(it.path) }
            if (includeQuickFolders) plan.staleQuickFolderItems.forEach { add(it.file.path) }
            if (includeSocial) plan.socialCacheItems.forEach { add(it.file.absolutePath) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                IconBadge(Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = "Cross-Tool Smart Clean",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Selected ${Formatters.formatBytes(selectedBytes)} to reclaim safely",
                        style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SafetyBadgeChip(
                text = "Reversible via Recycle Bin · Protected folders excluded",
                tint = Success
            )

            if (plan.skippedProtectedCount > 0) {
                Text(
                    text = "${plan.skippedProtectedCount} item(s) in Protected Folders were automatically excluded.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (plan.totalBytes > 0) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SmartPlanCategoryRow(
                            label = "Exact duplicate copies",
                            detail = "${plan.exactDuplicateFiles.size} files (${Formatters.formatBytes(dupBytes)})",
                            checked = includeDuplicates,
                            enabled = plan.exactDuplicateFiles.isNotEmpty(),
                            onCheckedChange = { includeDuplicates = it }
                        )
                        SmartPlanCategoryRow(
                            label = "Safe temp & cache junk",
                            detail = "${plan.junk.sumOf { it.items.size }} items (${Formatters.formatBytes(junkBytes)})",
                            checked = includeJunk,
                            enabled = plan.junk.isNotEmpty(),
                            onCheckedChange = { includeJunk = it }
                        )
                        SmartPlanCategoryRow(
                            label = "Old / superseded APKs",
                            detail = "${plan.oldApks.size} APKs (${Formatters.formatBytes(apkBytes)})",
                            checked = includeApks,
                            enabled = plan.oldApks.isNotEmpty(),
                            onCheckedChange = { includeApks = it }
                        )
                        SmartPlanCategoryRow(
                            label = "Stale WhatsApp / Downloads",
                            detail = "${plan.staleQuickFolderItems.size} items (${Formatters.formatBytes(quickBytes)})",
                            checked = includeQuickFolders,
                            enabled = plan.staleQuickFolderItems.isNotEmpty(),
                            onCheckedChange = { includeQuickFolders = it }
                        )
                        SmartPlanCategoryRow(
                            label = "Social statuses & sent caches",
                            detail = "${plan.socialCacheItems.size} items (${Formatters.formatBytes(socialBytes)})",
                            checked = includeSocial,
                            enabled = plan.socialCacheItems.isNotEmpty(),
                            onCheckedChange = { includeSocial = it }
                        )
                    }
                }

                if (onSimulate != null && selectedPaths.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onSimulate(selectedPaths) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("smart_clean_simulate_btn")
                    ) {
                        Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simulate Dry Run (Preview Impact)", fontWeight = FontWeight.SemiBold)
                    }
                }

                PrimaryButton(
                    text = if (selectedPaths.isNotEmpty()) {
                        "Clean ${Formatters.formatBytes(selectedBytes)}"
                    } else {
                        "Select at least 1 category"
                    },
                    onClick = { if (selectedPaths.isNotEmpty()) onConfirm(selectedPaths) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_clean_confirm_btn")
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    if (!hasScannedOnce) {
                        Text(
                            text = "No scan data found yet. Run a quick storage scan first to locate exact duplicate copies and clutter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PrimaryButton(
                            text = "Scan Now",
                            onClick = onScanNow,
                            icon = Icons.Rounded.Radar,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = "Everything looks spotless! No exact duplicate bloat, stale APKs, or ephemeral social caches need cleaning.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartPlanCategoryRow(
    label: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = Spacing.xs, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = detail,
                style = MonoMetricStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartSimulationSheet(
    report: SmartSimulationReport,
    onConfirmExecute: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("smart_simulation_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                IconBadge(Icons.Rounded.Science, MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = "Dry-Run Cleanup Simulation",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${report.totalItems} item(s) · ${Formatters.formatBytes(report.totalBytesToReclaim)} projected reclaim",
                        style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SafetyBadgeChip(
                text = "Zero-touch simulation · 0 files modified yet",
                icon = Icons.Rounded.VerifiedUser,
                tint = Success
            )

            if (report.skippedProtectedCount > 0) {
                Text(
                    text = "${report.skippedProtectedCount} protected item(s) safely shielded.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Recoverable via Recycle Bin", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            Formatters.formatBytes(report.recoverableBytes),
                            style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = Success
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Permanent Temp/Cache Purge", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            Formatters.formatBytes(report.permanentJunkBytes),
                            style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = Warning
                        )
                    }
                    if (report.projectedFreeBytesAfter > 0L) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Projected Free Storage After", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                Formatters.formatBytes(report.projectedFreeBytesAfter),
                                style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                report.buckets.forEach { bucket ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bucket.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val sampleHint = if (bucket.sampleNames.isNotEmpty()) {
                                    " · ${bucket.sampleNames.joinToString(", ")}"
                                } else ""
                                Text(
                                    text = "${bucket.itemCount} item(s)$sampleHint",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = Formatters.formatBytes(bucket.bytes),
                                    style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (bucket.recoverableViaTrash) "Reversible" else "Permanent",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (bucket.recoverableViaTrash) Success else Warning
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Back")
                }
                PrimaryButton(
                    text = "Confirm Clean",
                    onClick = onConfirmExecute,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("simulation_confirm_clean_btn")
                )
            }
        }
    }
}

