package com.example.ui.rules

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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.Formatters
import com.example.data.db.SmartRuleEntity
import com.example.data.rules.RuleActionType
import com.example.data.rules.RuleSourceType
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.EmptyState
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.IconBadge
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.CatDocument
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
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
    viewModel: SmartRulesViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            SmartRulesViewModel(c.smartRulesRepository, c.diagnosticsLogger)
        })
    }
) {
    val haptics = rememberSafaiHaptics()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val previews by viewModel.previews.collectAsStateWithLifecycle()
    val draftPreview by viewModel.draftPreview.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    var editingRule by remember { mutableStateOf<SmartRuleEntity?>(null) }
    var showBuilderSheet by remember { mutableStateOf(false) }

    LaunchedEffect(rules.size) {
        if (rules.isNotEmpty() && previews.isEmpty()) {
            viewModel.refreshPreviews()
        }
    }

    SafaiScreenScaffold(
        title = "Smart Clean Rules",
        subtitle = "${rules.count { it.enabled }} active · dry-run preview before clean",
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
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh rule matches")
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
                    title = "No Smart Rules Yet",
                    message = "Create automated age, size, and folder cleanup rules with live match previews.",
                    actionLabel = "Create Rule",
                    onAction = {
                        editingRule = null
                        showBuilderSheet = true
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = 96.dp)
                ) {
                    item {
                        SafaiCard(tonal = true) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IconBadge(Icons.Rounded.AutoFixHigh, CatDocument, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Custom Rule Automation",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Every rule respects your Protected Folders allowlist and shows a live match preview before cleaning.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                    }

                    items(rules, key = { it.id }) { rule ->
                        val match = previews[rule.id]
                        val matchCount = match?.matchedFiles?.size ?: rule.lastMatchCount
                        val matchBytes = match?.totalBytes ?: rule.lastMatchedBytes
                        val source = runCatching { RuleSourceType.valueOf(rule.sourceType) }.getOrDefault(RuleSourceType.DOWNLOADS)
                        val action = runCatching { RuleActionType.valueOf(rule.actionType) }.getOrDefault(RuleActionType.RECYCLE_BIN)

                        SafaiCard(
                            tonal = false,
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
                                        text = "${source.label} · Age >= ${rule.minAgeDays}d · Min ${rule.minSizeMb} MB" +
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
                                SafetyBadgeChip(
                                    text = "Matches $matchCount file(s) · ${Formatters.formatBytes(matchBytes)}",
                                    icon = Icons.Rounded.Visibility,
                                    tint = if (matchCount > 0) MaterialTheme.colorScheme.primary else Success
                                )
                                SafetyBadgeChip(
                                    text = action.label,
                                    tint = if (action == RuleActionType.DELETE_PERMANENT) Danger else MaterialTheme.colorScheme.secondary
                                )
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
                                    label = { Text("Weekly Auto-Clean", fontSize = 11.sp, maxLines = 1) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                    colors = safaiFilterChipColors(),
                                    border = safaiFilterChipBorder(rule.includeInAutoClean),
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            haptics.warning()
                                            viewModel.deleteRule(rule.id)
                                            onShowSnackbar("Deleted rule \"${rule.name}\"")
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete rule", tint = Danger, modifier = Modifier.size(18.dp))
                                    }

                                    Button(
                                        onClick = {
                                            haptics.snap()
                                            viewModel.executeRule(rule) { outcome ->
                                                onShowSnackbar("${outcome.message} (${Formatters.formatBytes(outcome.bytesProcessed)})")
                                            }
                                        },
                                        enabled = !isBusy && matchCount > 0,
                                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("rule_run_${rule.id}")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Run Now", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            FloatingActionButton(
                onClick = {
                    haptics.tap()
                    editingRule = null
                    showBuilderSheet = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(Spacing.md)
                    .testTag("rules_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create Smart Rule")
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
                        onShowSnackbar("Saved Smart Rule \"${built.name}\"")
                    }
                },
                onCancel = { showBuilderSheet = false }
            )
        }
    }
}
