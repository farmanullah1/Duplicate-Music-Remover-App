package com.example.ui.rules

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.data.db.SmartRuleEntity
import com.example.data.rules.RuleActionType
import com.example.data.rules.RuleSourceType
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.service.RulePreviewAlerts
import com.example.ui.components.EmptyState
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassDialog
import com.example.ui.components.IconBadge
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.CatDocument
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Motion
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.rememberSafaiHaptics

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartCleanRulesScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenDiagnostics: () -> Unit = {},
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    viewModel: SmartRulesViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            SmartRulesViewModel(
                repository = c.smartRulesRepository,
                diagnostics = c.diagnosticsLogger,
                settingsRepository = c.settingsRepository,
                recycleBinManager = c.recycleBinManager
            )
        })
    }
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val haptics = rememberSafaiHaptics()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val previews by viewModel.previews.collectAsStateWithLifecycle()
    val draftPreview by viewModel.draftPreview.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    var editingRule by remember { mutableStateOf<SmartRuleEntity?>(null) }
    var showBuilderSheet by remember { mutableStateOf(false) }
    var inspectingRuleId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingPermDeleteRuleId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingPermQueue by remember { mutableStateOf<List<Long>>(emptyList()) }

    LaunchedEffect(rules.size) {
        if (rules.isNotEmpty() && previews.isEmpty()) {
            viewModel.refreshPreviews()
        }
    }

    val runOutcomeSummary: (SmartRuleEntity, com.example.data.rules.RuleExecuteOutcome) -> Unit = { rule, outcome ->
        val act = runCatching { RuleActionType.valueOf(rule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)
        val isPerm = act == RuleActionType.DELETE_PERMANENT
        val msg = com.example.core.CleanupSummaryFormatter.format(
            counts = com.example.core.CleanupSummaryFormatter.Counts(
                stagedToTrash = if (isPerm) 0 else outcome.movedOrDeletedCount,
                permanentlyFreed = if (isPerm) outcome.movedOrDeletedCount else 0,
                failed = outcome.failedCount,
                bytesProcessed = outcome.bytesProcessed,
                isDuplicateOperation = outcome.isDuplicateOperation
            ),
            firstFailure = if (outcome.movedOrDeletedCount == 0) outcome.message else null
        )
        if (outcome.trashIds.isNotEmpty()) {
            onShowSnackbarWithAction(msg, context.getString(R.string.action_undo)) {
                viewModel.undoTrash(outcome.trashIds) { restored ->
                    onShowSnackbar(context.getString(R.string.rules_restored_files, restored))
                }
            }
        } else {
            onShowSnackbar(msg)
        }
    }

    val isWideLayout = com.example.ui.components.rememberIsWideLayout()
    val rulesListPane: @Composable () -> Unit = {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            contentPadding = PaddingValues(top = Spacing.xs, bottom = 96.dp)
        ) {
            item(key = "rules_header_card") {
                SafaiCard(tonal = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconBadge(Icons.Rounded.AutoFixHigh, CatDocument, size = 40.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.rules_automation_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.rules_automation_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = Spacing.xs)) {
                                Text(
                                    text = stringResource(R.string.rules_preview_before_run_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.rules_preview_before_run_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.autoCleanRequireRuleApproval,
                                onCheckedChange = { checked ->
                                    haptics.tap()
                                    viewModel.setRequirePreviewApproval(checked)
                                },
                                modifier = Modifier.testTag("rules_preview_approval_switch")
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.tap()
                                viewModel.runAutoCleanPreviewDigest { digest ->
                                    if (digest.hasMatches) {
                                        RulePreviewAlerts.postPreviewNotification(context, digest)
                                    } else {
                                        RulePreviewAlerts.cancelPreviewNotification(context)
                                        onShowSnackbar(context.getString(R.string.rules_digest_no_matches))
                                    }
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("rules_preview_now_btn")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.rules_preview_now_btn), maxLines = 1)
                        }
                    }
                }
            }

            item(key = "rules_schedule_guard") {
                SmartRulesScheduleGuardCard(
                    autoCleanEnabled = settings.autoCleanWeekly,
                    lastAutoCleanAtMs = settings.lastAutoCleanAtMs,
                    requiresCharging = settings.smartCleanRequiresCharging,
                    onToggleRequiresCharging = { checked ->
                        haptics.tap()
                        viewModel.setRequiresCharging(checked, context)
                        onShowSnackbar(
                            context.getString(
                                if (checked) R.string.rules_charging_guard_enabled_snack
                                else R.string.rules_charging_guard_disabled_snack
                            )
                        )
                    }
                )
            }

            item(key = "rules_pending_digest") {
                AnimatedVisibility(
                    visible = settings.hasPendingRuleDigest,
                    enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(Motion.Medium)) + expandVertically(tween(Motion.Medium, easing = Motion.Emphasized)),
                    exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(Motion.Short)) + shrinkVertically(tween(Motion.Short))
                ) {
                    PendingRuleDigestCard(
                        settings = settings,
                        isBusy = isBusy,
                        onApproveSafe = {
                            haptics.confirm()
                            RulePreviewAlerts.cancelPreviewNotification(context)
                            viewModel.approveSafeRulesDigest(settings.pendingRuleDigestId) { res ->
                                val msg = com.example.core.CleanupSummaryFormatter.format(
                                    counts = com.example.core.CleanupSummaryFormatter.Counts(
                                        stagedToTrash = res.movedCount,
                                        bytesProcessed = res.bytesMoved
                                    )
                                )
                                if (res.movedCount > 0) {
                                    if (res.trashIds.isNotEmpty()) {
                                        onShowSnackbarWithAction(msg, context.getString(R.string.action_undo)) {
                                            viewModel.undoTrash(res.trashIds) { restored ->
                                                onShowSnackbar(context.getString(R.string.rules_restored_files, restored))
                                            }
                                        }
                                    } else {
                                        onShowSnackbar(msg)
                                    }
                                } else {
                                    onShowSnackbar(context.getString(R.string.rules_digest_no_safe_pending))
                                }
                            }
                        },
                        onReviewPermanent = {
                            haptics.warning()
                            val permIds = rules.filter { r ->
                                r.enabled && r.includeInAutoClean &&
                                    r.actionType == RuleActionType.DELETE_PERMANENT.name &&
                                    ((previews[r.id]?.matchedFiles?.size ?: r.lastMatchCount) > 0)
                            }.map { it.id }
                            if (permIds.isNotEmpty()) {
                                pendingPermDeleteRuleId = permIds.first()
                                pendingPermQueue = permIds.drop(1)
                            } else {
                                onShowSnackbar(context.getString(R.string.rules_digest_perm_remaining))
                            }
                        },
                        onDismiss = {
                            haptics.tap()
                            RulePreviewAlerts.cancelPreviewNotification(context)
                            viewModel.dismissPendingDigest {
                                onShowSnackbar(context.getString(R.string.rules_digest_dismissed))
                            }
                        }
                    )
                }
            }

            items(rules, key = { it.id }) { rule ->
                val match = previews[rule.id]
                val matchCount = match?.matchedFiles?.size ?: rule.lastMatchCount
                val matchBytes = match?.totalBytes ?: rule.lastMatchedBytes
                val source = runCatching { RuleSourceType.valueOf(rule.sourceType) }.getOrDefault(RuleSourceType.DOWNLOADS)
                val action = runCatching { RuleActionType.valueOf(rule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)

                SafaiCard(
                    tonal = isWideLayout && inspectingRuleId == rule.id,
                    modifier = Modifier.fillMaxWidth().testTag("rule_card_${rule.id}"),
                    onClick = {
                        editingRule = rule
                        showBuilderSheet = true
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.rules_meta_summary, source.label, rule.minAgeDays, rule.minSizeMb) +
                                    if (rule.nameContains.isNotBlank()) " · \"${rule.nameContains}\"" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { enabled ->
                                haptics.tap()
                                viewModel.toggleRule(rule.id, enabled)
                            }
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val inspectCd = stringResource(R.string.rules_matches_inspect_cd, rule.name)
                        val canInspectMatches = matchCount > 0 && match != null && match.matchedFiles.isNotEmpty()
                        Box(
                            modifier = Modifier
                                .heightIn(min = if (canInspectMatches) 48.dp else 0.dp)
                                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                                .then(
                                    if (canInspectMatches) {
                                        Modifier
                                            .semantics { contentDescription = inspectCd }
                                            .clickable {
                                                haptics.tap()
                                                inspectingRuleId = rule.id
                                            }
                                            .testTag("rule_matches_chip_${rule.id}")
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            SafetyBadgeChip(
                                text = stringResource(R.string.rules_matches_badge, matchCount, Formatters.formatBytes(matchBytes)),
                                icon = Icons.Rounded.Visibility,
                                tint = if (matchCount > 0) MaterialTheme.colorScheme.primary else Success
                            )
                        }
                        Box(
                            modifier = Modifier.heightIn(min = if (canInspectMatches) 48.dp else 0.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            SafetyBadgeChip(
                                text = action.label,
                                tint = if (action == RuleActionType.DELETE_PERMANENT) Danger else MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        FilterChip(
                            selected = rule.includeInAutoClean,
                            onClick = {
                                haptics.tap()
                                viewModel.setAutoCleanIncluded(rule.id, !rule.includeInAutoClean)
                            },
                            label = { Text(stringResource(R.string.rules_weekly_autoclean_chip), fontSize = 11.sp, maxLines = 1) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(rule.includeInAutoClean),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    haptics.warning()
                                    if (inspectingRuleId == rule.id) inspectingRuleId = null
                                    viewModel.deleteRule(rule.id)
                                    onShowSnackbar(context.getString(R.string.rules_deleted_snack, rule.name))
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.rules_delete_cd), tint = Danger, modifier = Modifier.size(18.dp))
                            }

                            Button(
                                onClick = {
                                    if (action == RuleActionType.DELETE_PERMANENT) {
                                        haptics.warning()
                                        pendingPermDeleteRuleId = rule.id
                                    } else {
                                        haptics.snap()
                                        viewModel.executeRule(rule) { outcome ->
                                            runOutcomeSummary(rule, outcome)
                                        }
                                    }
                                },
                                enabled = !isBusy && matchCount > 0,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("rule_run_${rule.id}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.rules_run_now_btn), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.rules_screen_title),
        subtitle = stringResource(R.string.rules_screen_subtitle, rules.count { it.enabled }),
        onNavigateBack = onNavigateBack,
        actions = {
            IconButton(
                onClick = {
                    haptics.tap()
                    viewModel.refreshPreviews()
                },
                enabled = !isBusy,
                modifier = Modifier.size(48.dp).testTag("rules_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.rules_refresh_cd))
            }
        },
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            viewModel.refreshPreviews()
        },
        onDismissError = viewModel::clearError,
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier
    ) { contentModifier ->
        Box(modifier = contentModifier.fillMaxSize()) {
            if (rules.isEmpty() && !isBusy) {
                EmptyState(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = stringResource(R.string.rules_empty_title),
                    message = stringResource(R.string.rules_empty_body),
                    actionLabel = stringResource(R.string.rules_empty_action),
                    onAction = {
                        editingRule = null
                        showBuilderSheet = true
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                com.example.ui.components.TwoPaneSplitLayout(
                    modifier = Modifier.fillMaxSize(),
                    primaryWeight = 0.56f,
                    secondaryWeight = 0.44f,
                    primaryPane = rulesListPane,
                    secondaryPane = {
                        val activeRule = inspectingRuleId?.let { id -> rules.firstOrNull { it.id == id } }
                            ?: rules.firstOrNull { (previews[it.id]?.matchedFiles?.size ?: 0) > 0 }
                        val activeMatch = activeRule?.let { previews[it.id] }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                        ) {
                            if (activeRule != null && activeMatch != null) {
                                SafaiCard(tonal = true, modifier = Modifier.fillMaxWidth()) {
                                    RuleMatchedFilesContent(
                                        rule = activeRule,
                                        matchResult = activeMatch,
                                        isBusy = isBusy,
                                        onRunRule = {
                                            val act = runCatching { RuleActionType.valueOf(activeRule.actionType) }
                                                .getOrDefault(RuleActionType.RECYCLE_BIN)
                                            if (act == RuleActionType.DELETE_PERMANENT) {
                                                haptics.warning()
                                                pendingPermDeleteRuleId = activeRule.id
                                            } else {
                                                haptics.snap()
                                                viewModel.executeRule(activeRule) { outcome ->
                                                    runOutcomeSummary(activeRule, outcome)
                                                }
                                            }
                                        },
                                        onDismiss = null
                                    )
                                }
                            } else {
                                EmptyState(
                                    icon = Icons.Rounded.Visibility,
                                    title = stringResource(R.string.rules_detail_empty_title),
                                    message = stringResource(R.string.rules_detail_empty_body),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    },
                    compactContent = rulesListPane
                )
            }
            val fabPosition = com.example.ui.theme.LocalFabPosition.current
            if (fabPosition != com.example.data.settings.FabPosition.HIDDEN) {
                val fabAlignment = when (fabPosition) {
                    com.example.data.settings.FabPosition.START -> Alignment.BottomStart
                    com.example.data.settings.FabPosition.CENTER -> Alignment.BottomCenter
                    else -> Alignment.BottomEnd
                }
                FloatingActionButton(
                    onClick = {
                        haptics.tap()
                        editingRule = null
                        showBuilderSheet = true
                    },
                    modifier = Modifier
                        .align(fabAlignment)
                        .navigationBarsPadding()
                        .padding(Spacing.md)
                        .testTag("rules_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.rules_create_fab_cd))
                }
            }
        }
    }

    if (showBuilderSheet) {
        GlassBottomSheet(
            onDismissRequest = { showBuilderSheet = false }
        ) {
            SmartRuleBuilderContent(
                initialRule = editingRule,
                previewResult = draftPreview,
                onPreviewRequested = { draft -> viewModel.previewDraft(draft) },
                onSave = { built ->
                    viewModel.saveRule(built) {
                        showBuilderSheet = false
                        onShowSnackbar(context.getString(R.string.rules_saved_snack, built.name))
                    }
                },
                onCancel = { showBuilderSheet = false }
            )
        }
    }

    val inspectingRule = inspectingRuleId?.let { id -> rules.firstOrNull { it.id == id } }
    val inspectingMatch = inspectingRule?.let { previews[it.id] }
    if (!isWideLayout && inspectingRule != null && inspectingMatch != null) {
        RuleMatchedFilesSheet(
            rule = inspectingRule,
            matchResult = inspectingMatch,
            isBusy = isBusy,
            onRunRule = {
                inspectingRuleId = null
                val act = runCatching { RuleActionType.valueOf(inspectingRule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)
                if (act == RuleActionType.DELETE_PERMANENT) {
                    haptics.warning()
                    pendingPermDeleteRuleId = inspectingRule.id
                } else {
                    haptics.snap()
                    viewModel.executeRule(inspectingRule) { outcome ->
                        runOutcomeSummary(inspectingRule, outcome)
                    }
                }
            },
            onDismiss = { inspectingRuleId = null }
        )
    }

    val pendingRule = pendingPermDeleteRuleId?.let { id -> rules.firstOrNull { it.id == id } }
    if (pendingRule != null) {
        val pendingPreview = previews[pendingRule.id]
        val pendingCount = pendingPreview?.matchedFiles?.size ?: pendingRule.lastMatchCount
        val pendingBytes = pendingPreview?.totalBytes ?: pendingRule.lastMatchedBytes
        val advanceQueue = {
            if (pendingPermQueue.isNotEmpty()) {
                pendingPermDeleteRuleId = pendingPermQueue.first()
                pendingPermQueue = pendingPermQueue.drop(1)
            } else {
                pendingPermDeleteRuleId = null
            }
        }
        GlassDialog(
            onDismissRequest = {
                pendingPermQueue = emptyList()
                pendingPermDeleteRuleId = null
            },
            icon = Icons.Rounded.DeleteForever,
            title = stringResource(R.string.rules_confirm_perm_title),
            text = {
                Text(
                    text = stringResource(
                        R.string.rules_confirm_perm_msg,
                        pendingRule.name,
                        pendingCount,
                        Formatters.formatBytes(pendingBytes)
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        advanceQueue()
                        haptics.warning()
                        viewModel.executeRule(pendingRule) { outcome ->
                            runOutcomeSummary(pendingRule, outcome)
                            if (pendingPermDeleteRuleId == null && settings.hasPendingRuleDigest) {
                                viewModel.runAutoCleanPreviewDigest { }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("rules_confirm_perm_btn")
                ) {
                    Text(stringResource(R.string.rules_confirm_perm_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = advanceQueue,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(if (pendingPermQueue.isNotEmpty()) R.string.action_skip else R.string.action_cancel))
                }
            }
        )
    }
}
