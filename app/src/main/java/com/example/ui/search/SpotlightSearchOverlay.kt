package com.example.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.nav.Route
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpotlightSearchSheet(
    onDismiss: () -> Unit,
    onNavigateToRoute: (Route) -> Unit,
    onNavigateToCompare: (Long) -> Unit = { onNavigateToRoute(Route.Duplicates) }
) {
    val container = LocalAppContainer.current
    val vm: SpotlightSearchViewModel = viewModel(
        factory = viewModelFactory {
            SpotlightSearchViewModel(
                scannedFileDao = container.database.scannedFileDao(),
                duplicateDao = container.database.duplicateDao(),
                screenshotOcrDao = container.database.screenshotOcrDao(),
                cleanupHistoryDao = container.database.cleanupHistoryDao(),
                smartRuleDao = container.database.smartRuleDao(),
                settingsRepository = container.settingsRepository
            )
        }
    )
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val recent by vm.recentQueries.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val haptics = rememberSafaiHaptics()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    GlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.md)
                .testTag("spotlight_search_sheet"),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.w23_spotlight_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp).testTag("spotlight_close_btn")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.w22_close_d3d2e))
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { vm.setQuery(it) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.w23_spotlight_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                vm.setQuery("")
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.w23_spotlight_clear_cd))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("spotlight_query_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpotlightFilter.entries.forEach { f ->
                    val selected = filter == f
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.tap()
                            vm.setFilter(f)
                        },
                        label = { Text(stringResource(f.labelRes), maxLines = 1) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("spotlight_filter_${f.name.lowercase()}")
                    )
                }
            }

            if (query.isBlank()) {
                if (recent.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.w23_spotlight_recent),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                haptics.tap()
                                vm.clearRecentQueries()
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("spotlight_clear_recent_btn")
                        ) {
                            Text(stringResource(R.string.w23_spotlight_clear_recent))
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        recent.forEach { r ->
                            AssistChip(
                                onClick = {
                                    haptics.tap()
                                    vm.setQuery(r)
                                },
                                label = { Text(r, maxLines = 1) },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.w23_spotlight_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.w23_spotlight_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                val showTools = (filter == SpotlightFilter.ALL || filter == SpotlightFilter.TOOLS) && results.tools.isNotEmpty()
                val showFiles = (filter == SpotlightFilter.ALL || filter == SpotlightFilter.FILES) && results.files.isNotEmpty()
                val showDups = (filter == SpotlightFilter.ALL || filter == SpotlightFilter.DUPLICATES) && results.duplicates.isNotEmpty()
                val showOcr = (filter == SpotlightFilter.ALL || filter == SpotlightFilter.SCREENSHOTS) && results.screenshots.isNotEmpty()
                val showHistory = (filter == SpotlightFilter.ALL || filter == SpotlightFilter.HISTORY) && results.history.isNotEmpty()
                val showRules = (filter == SpotlightFilter.ALL || filter == SpotlightFilter.RULES) && results.rules.isNotEmpty()
                val hasVisible = showTools || showFiles || showDups || showOcr || showHistory || showRules

                AnimatedVisibility(visible = !hasVisible, enter = fadeIn(), exit = fadeOut()) {
                    Text(
                        text = stringResource(R.string.w23_spotlight_no_results, query.trim()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.md)
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = Spacing.sm)
                ) {
                    if (showTools) {
                        item(key = "hdr_tools") {
                            SpotlightSectionHeader(stringResource(R.string.w23_spotlight_section_tools))
                        }
                        items(results.tools, key = { "tool_${it.id}" }) { tool ->
                            SpotlightResultRow(
                                icon = Icons.Rounded.Widgets,
                                title = tool.title,
                                subtitle = tool.subtitle,
                                tag = "spotlight_tool_${tool.id}",
                                onClick = {
                                    haptics.tap()
                                    vm.saveRecentQuery(query)
                                    onDismiss()
                                    onNavigateToRoute(tool.route)
                                }
                            )
                        }
                    }

                    if (showOcr) {
                        item(key = "hdr_ocr") {
                            SpotlightSectionHeader(stringResource(R.string.w23_spotlight_section_ocr))
                        }
                        items(results.screenshots, key = { "ocr_${it.path}" }) { entry ->
                            SpotlightResultRow(
                                icon = Icons.Rounded.DocumentScanner,
                                title = entry.fileName,
                                subtitle = SpotlightCatalog.extractSnippet(entry.extractedText, query),
                                tag = "spotlight_ocr_${entry.fileName}",
                                onClick = {
                                    haptics.tap()
                                    vm.saveRecentQuery(query)
                                    onDismiss()
                                    onNavigateToRoute(Route.ScreenshotHub)
                                }
                            )
                        }
                    }

                    if (showFiles) {
                        item(key = "hdr_files") {
                            SpotlightSectionHeader(stringResource(R.string.w23_spotlight_section_files))
                        }
                        items(results.files, key = { "file_${it.path}" }) { file ->
                            SpotlightResultRow(
                                icon = Icons.AutoMirrored.Rounded.InsertDriveFile,
                                title = file.name,
                                subtitle = "${file.category} · ${Formatters.formatBytes(file.sizeBytes)}",
                                trailing = Formatters.formatBytes(file.sizeBytes),
                                tag = "spotlight_file_${file.name}",
                                onClick = {
                                    haptics.tap()
                                    vm.saveRecentQuery(query)
                                    onDismiss()
                                    onNavigateToRoute(Route.Storage)
                                }
                            )
                        }
                    }

                    if (showDups) {
                        item(key = "hdr_dups") {
                            SpotlightSectionHeader(stringResource(R.string.w23_spotlight_section_dups))
                        }
                        items(results.duplicates, key = { "dup_${it.id}" }) { group ->
                            SpotlightResultRow(
                                icon = Icons.Rounded.ContentCopy,
                                title = "${group.category} · ${group.matchType.replace('_', ' ')}",
                                subtitle = "${Formatters.formatBytes(group.reclaimableBytes)} reclaimable",
                                tag = "spotlight_dup_${group.id}",
                                onClick = {
                                    haptics.tap()
                                    vm.saveRecentQuery(query)
                                    onDismiss()
                                    onNavigateToCompare(group.id)
                                }
                            )
                        }
                    }

                    if (showHistory) {
                        item(key = "hdr_history") {
                            SpotlightSectionHeader(stringResource(R.string.w23_spotlight_section_history))
                        }
                        items(results.history, key = { "hist_${it.id}" }) { run ->
                            SpotlightResultRow(
                                icon = Icons.Rounded.History,
                                title = run.summaryTitle,
                                subtitle = "${run.itemCount} items · ${Formatters.formatBytes(run.bytesFreed)}",
                                tag = "spotlight_hist_${run.id}",
                                onClick = {
                                    haptics.tap()
                                    vm.saveRecentQuery(query)
                                    onDismiss()
                                    onNavigateToRoute(Route.CleanupHistory)
                                }
                            )
                        }
                    }

                    if (showRules) {
                        item(key = "hdr_rules") {
                            SpotlightSectionHeader(stringResource(R.string.w23_spotlight_section_rules))
                        }
                        items(results.rules, key = { "rule_${it.id}" }) { rule ->
                            SpotlightResultRow(
                                icon = Icons.Rounded.AutoFixHigh,
                                title = rule.name,
                                subtitle = "${rule.sourceType} · ${rule.lastMatchCount} matches",
                                tag = "spotlight_rule_${rule.id}",
                                onClick = {
                                    haptics.tap()
                                    vm.saveRecentQuery(query)
                                    onDismiss()
                                    onNavigateToRoute(Route.SmartRules)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = Spacing.xs, start = 4.dp)
    )
}

@Composable
private fun SpotlightResultRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String,
    trailing: String? = null
) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Text(
                    text = trailing,
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
