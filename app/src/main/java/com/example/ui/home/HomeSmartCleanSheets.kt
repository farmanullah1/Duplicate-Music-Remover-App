package com.example.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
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
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Motion
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartCleanPlanSheet(
    plan: SmartPlan,
    hasScannedOnce: Boolean,
    onConfirm: (Set<String>) -> Unit,
    onScanNow: () -> Unit,
    onDismiss: () -> Unit,
    onSimulate: ((Set<String>) -> Unit)? = null,
    onReviewDuplicates: (() -> Unit)? = null,
    onReviewJunk: (() -> Unit)? = null,
    onReviewApks: (() -> Unit)? = null,
    onReviewQuickFolders: (() -> Unit)? = null,
    onReviewSocial: (() -> Unit)? = null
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

    val selectionFraction = if (plan.totalBytes > 0L) {
        (selectedBytes.toFloat() / plan.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animSelectionFraction by animateFloatAsState(
        targetValue = selectionFraction,
        animationSpec = tween(durationMillis = 280, easing = Motion.Emphasized),
        label = "smart_plan_savings_meter"
    )
    val allAvailableSelected =
        (plan.exactDuplicateFiles.isEmpty() || includeDuplicates) &&
            (plan.junk.isEmpty() || includeJunk) &&
            (plan.oldApks.isEmpty() || includeApks) &&
            (plan.staleQuickFolderItems.isEmpty() || includeQuickFolders) &&
            (plan.socialCacheItems.isEmpty() || includeSocial)
    val reversibleOnlySelected =
        (plan.exactDuplicateFiles.isEmpty() || includeDuplicates) &&
            (plan.oldApks.isEmpty() || includeApks) &&
            (plan.staleQuickFolderItems.isEmpty() || includeQuickFolders) &&
            !includeJunk && !includeSocial &&
            (plan.exactDuplicateFiles.isNotEmpty() || plan.oldApks.isNotEmpty() || plan.staleQuickFolderItems.isNotEmpty())
    val noneSelected = !includeDuplicates && !includeJunk && !includeApks && !includeQuickFolders && !includeSocial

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
                Column(modifier = Modifier.weight(1f)) {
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
                if (plan.totalBytes > 0L) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = "${(selectionFraction * 100f).toInt()}%",
                            style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (plan.totalBytes > 0L) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("smart_plan_savings_meter")
                ) {
                    LinearProgressIndicator(
                        progress = { animSelectionFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(GlassTokens.PillCornerRadius)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.smart_plan_items_count, Formatters.formatCount(selectedPaths.size)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.smart_plan_of_total, Formatters.formatBytes(plan.totalBytes)),
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_plan_quick_select_row")
                ) {
                    FilterChip(
                        selected = allAvailableSelected,
                        onClick = {
                            includeDuplicates = plan.exactDuplicateFiles.isNotEmpty()
                            includeJunk = plan.junk.isNotEmpty()
                            includeApks = plan.oldApks.isNotEmpty()
                            includeQuickFolders = plan.staleQuickFolderItems.isNotEmpty()
                            includeSocial = plan.socialCacheItems.isNotEmpty()
                        },
                        label = { Text(stringResource(R.string.smart_plan_preset_all), maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(allAvailableSelected),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("smart_plan_preset_all")
                    )
                    FilterChip(
                        selected = reversibleOnlySelected,
                        onClick = {
                            includeDuplicates = plan.exactDuplicateFiles.isNotEmpty()
                            includeApks = plan.oldApks.isNotEmpty()
                            includeQuickFolders = plan.staleQuickFolderItems.isNotEmpty()
                            includeJunk = false
                            includeSocial = false
                        },
                        label = { Text(stringResource(R.string.smart_plan_preset_safe), maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(reversibleOnlySelected),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("smart_plan_preset_safe")
                    )
                    FilterChip(
                        selected = noneSelected,
                        onClick = {
                            includeDuplicates = false
                            includeJunk = false
                            includeApks = false
                            includeQuickFolders = false
                            includeSocial = false
                        },
                        label = { Text(stringResource(R.string.action_clear), maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(noneSelected),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("smart_plan_preset_clear")
                    )
                }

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
                            detail = "${Formatters.formatCount(plan.exactDuplicateFiles.size)} files (${Formatters.formatBytes(dupBytes)})",
                            safetyTag = stringResource(R.string.smart_plan_tag_bin),
                            isReversible = true,
                            checked = includeDuplicates,
                            enabled = plan.exactDuplicateFiles.isNotEmpty(),
                            onCheckedChange = { includeDuplicates = it },
                            onReview = onReviewDuplicates,
                            reviewTestTag = "smart_plan_review_duplicates"
                        )
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_junk),
                            detail = "${Formatters.formatCount(plan.junk.sumOf { it.items.size })} items (${Formatters.formatBytes(junkBytes)})",
                            safetyTag = stringResource(R.string.smart_plan_tag_cache),
                            isReversible = false,
                            checked = includeJunk,
                            enabled = plan.junk.isNotEmpty(),
                            onCheckedChange = { includeJunk = it },
                            onReview = onReviewJunk,
                            reviewTestTag = "smart_plan_review_junk"
                        )
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_apks),
                            detail = "${Formatters.formatCount(plan.oldApks.size)} APKs (${Formatters.formatBytes(apkBytes)})",
                            safetyTag = stringResource(R.string.smart_plan_tag_bin),
                            isReversible = true,
                            checked = includeApks,
                            enabled = plan.oldApks.isNotEmpty(),
                            onCheckedChange = { includeApks = it },
                            onReview = onReviewApks,
                            reviewTestTag = "smart_plan_review_apks"
                        )
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_quick),
                            detail = "${Formatters.formatCount(plan.staleQuickFolderItems.size)} items (${Formatters.formatBytes(quickBytes)})",
                            safetyTag = stringResource(R.string.smart_plan_tag_bin),
                            isReversible = true,
                            checked = includeQuickFolders,
                            enabled = plan.staleQuickFolderItems.isNotEmpty(),
                            onCheckedChange = { includeQuickFolders = it },
                            onReview = onReviewQuickFolders,
                            reviewTestTag = "smart_plan_review_quick_folders"
                        )
                        SmartPlanCategoryRow(
                            label = stringResource(R.string.home_smart_plan_social),
                            detail = "${Formatters.formatCount(plan.socialCacheItems.size)} items (${Formatters.formatBytes(socialBytes)})",
                            safetyTag = stringResource(R.string.smart_plan_tag_cache),
                            isReversible = false,
                            checked = includeSocial,
                            enabled = plan.socialCacheItems.isNotEmpty(),
                            onCheckedChange = { includeSocial = it },
                            onReview = onReviewSocial,
                            reviewTestTag = "smart_plan_review_social"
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
    safetyTag: String,
    isReversible: Boolean,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onReview: (() -> Unit)? = null,
    reviewTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(start = Spacing.xs, end = if (enabled && onReview != null) 0.dp else Spacing.xs, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    color = (if (isReversible) Success else Warning).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, (if (isReversible) Success else Warning).copy(alpha = 0.35f))
                ) {
                    Text(
                        text = safetyTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = if (isReversible) Success else Warning,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = detail,
                style = MonoMetricStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (enabled && onReview != null) {
            IconButton(
                onClick = onReview,
                modifier = if (reviewTestTag != null) Modifier.size(48.dp).testTag(reviewTestTag) else Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.smart_plan_review_cd, label),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartSimulationSheet(
    report: SmartSimulationReport,
    onConfirmExecute: () -> Unit,
    onDismiss: () -> Unit,
    onInspectBucket: ((String) -> Unit)? = null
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
                val drillableIds = remember { setOf("duplicates", "junk", "apks", "quick_folders", "social") }
                report.buckets.forEach { bucket ->
                    val canInspect = onInspectBucket != null && bucket.id in drillableIds
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                            .then(
                                if (canInspect) {
                                    Modifier
                                        .clickable { onInspectBucket?.invoke(bucket.id) }
                                        .testTag("sim_inspect_${bucket.id}")
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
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
                            if (canInspect) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.smart_sim_inspect_cd, bucket.label),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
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
