package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.domain.usecase.SmartPlan
import com.example.domain.usecase.SmartSimulationReport
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.IconBadge
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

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

    GlassBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                        text = stringResource(R.string.home_smart_plan_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.home_smart_plan_selected, Formatters.formatBytes(selectedBytes)),
                        style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SafetyBadgeChip(
                text = stringResource(R.string.home_smart_plan_badge),
                tint = Success
            )

            if (plan.skippedProtectedCount > 0) {
                Text(
                    text = stringResource(R.string.home_smart_plan_protected, plan.skippedProtectedCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (plan.totalBytes > 0) {
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_dups),
                            detail = "${plan.exactDuplicateFiles.size} files (${Formatters.formatBytes(dupBytes)})",
                            checked = includeDuplicates,
                            enabled = plan.exactDuplicateFiles.isNotEmpty(),
                            onCheckedChange = { includeDuplicates = it }
                        )
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_junk),
                            detail = "${plan.junk.sumOf { it.items.size }} items (${Formatters.formatBytes(junkBytes)})",
                            checked = includeJunk,
                            enabled = plan.junk.isNotEmpty(),
                            onCheckedChange = { includeJunk = it }
                        )
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_apks),
                            detail = "${plan.oldApks.size} APKs (${Formatters.formatBytes(apkBytes)})",
                            checked = includeApks,
                            enabled = plan.oldApks.isNotEmpty(),
                            onCheckedChange = { includeApks = it }
                        )
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_quick),
                            detail = "${plan.staleQuickFolderItems.size} items (${Formatters.formatBytes(quickBytes)})",
                            checked = includeQuickFolders,
                            enabled = plan.staleQuickFolderItems.isNotEmpty(),
                            onCheckedChange = { includeQuickFolders = it }
                        )
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_social),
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
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("smart_clean_simulate_btn")
                    ) {
                        Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.home_smart_plan_simulate), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                PrimaryButton(
                    text = if (selectedPaths.isNotEmpty()) {
                        stringResource(R.string.junk_clean_btn, Formatters.formatBytes(selectedBytes))
                    } else {
                        stringResource(R.string.home_smart_plan_select_one)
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
                            text = stringResource(R.string.home_smart_plan_no_scan),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PrimaryButton(
                            text = stringResource(R.string.action_scan_now),
                            onClick = onScanNow,
                            icon = Icons.Rounded.Radar,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.home_smart_plan_spotless),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.action_close))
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
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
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
    GlassBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("smart_simulation_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                        text = stringResource(R.string.home_sim_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.home_sim_subtitle, report.totalItems, Formatters.formatBytes(report.totalBytesToReclaim)),
                        style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SafetyBadgeChip(
                text = stringResource(R.string.home_sim_badge),
                icon = Icons.Rounded.VerifiedUser,
                tint = Success
            )

            if (report.skippedProtectedCount > 0) {
                Text(
                    text = stringResource(R.string.home_sim_protected, report.skippedProtectedCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Surface(
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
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
                        Text(stringResource(R.string.home_sim_recoverable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Text(stringResource(R.string.home_sim_permanent), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Text(stringResource(R.string.home_sim_projected_free), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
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
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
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
                                    text = if (bucket.recoverableViaTrash) stringResource(R.string.home_sim_reversible) else stringResource(R.string.home_sim_perm_short),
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
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_back), maxLines = 1)
                }
                PrimaryButton(
                    text = stringResource(R.string.home_sim_confirm),
                    onClick = onConfirmExecute,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("simulation_confirm_clean_btn")
                )
            }
        }
    }
}
