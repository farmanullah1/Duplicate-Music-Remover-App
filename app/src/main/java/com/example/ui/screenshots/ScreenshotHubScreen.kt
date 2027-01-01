package com.example.ui.screenshots

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.repository.toMediaFile
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.EmptyState
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.ThumbnailImage
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.search.SpotlightCatalog
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics

@Composable
fun ScreenshotHubScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { m, _, _ -> onShowSnackbar(m) },
    modifier: Modifier = Modifier,
    viewModel: ScreenshotHubViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            ScreenshotHubViewModel(
                scannedFileDao = c.database.scannedFileDao(),
                screenshotOcrDao = c.database.screenshotOcrDao(),
                screenshotOcrIndexer = c.screenshotOcrIndexer,
                safeCleanupUseCase = c.safeCleanupUseCase,
                trashUseCase = c.trashUseCase,
                vaultRepository = c.vaultRepository,
                diagnostics = c.diagnosticsLogger
            )
        })
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = rememberSafaiHaptics()

    BackHandler(onBack = onNavigateBack)

    SafaiScreenScaffold(
        title = stringResource(R.string.w23_shot_hub_title),
        subtitle = if (state.allItems.isNotEmpty()) {
            stringResource(R.string.w23_shot_hub_summary, state.allItems.size, state.indexedCount)
        } else stringResource(R.string.w23_shot_hub_subtitle),
        onNavigateBack = onNavigateBack,
        actions = {
            IconButton(
                onClick = {
                    haptics.tap()
                    viewModel.refresh()
                },
                modifier = Modifier.size(48.dp).testTag("shot_hub_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.w22_reset_526d6))
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = state.selectedPaths.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    tonalElevation = 3.dp,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().testTag("shot_hub_batch_bar")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.w23_shot_hub_selected,
                                    state.selectedPaths.size,
                                    Formatters.formatBytes(state.selectedBytes)
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    viewModel.clearSelection()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.w22_clear_selection_80fff))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptics.confirm()
                                    viewModel.vaultSelected { moved ->
                                        onShowSnackbar(context.getString(R.string.w23_shot_hub_vault_done, moved))
                                    }
                                },
                                enabled = !state.isWorking,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("shot_hub_vault_btn")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.w23_shot_hub_vault_btn), maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    viewModel.trashSelected { count, ids ->
                                        val msg = "Moved $count screenshot(s) to Recycle Bin"
                                        if (ids.isNotEmpty()) {
                                            onShowSnackbarWithAction(msg, context.getString(R.string.action_undo)) {
                                                viewModel.undoTrash(ids) {}
                                            }
                                        } else onShowSnackbar(msg)
                                    }
                                },
                                enabled = !state.isWorking,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("shot_hub_trash_btn")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.w23_shot_hub_trash_btn), maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        modifier = modifier
    ) { contentModifier ->
        Column(
            modifier = contentModifier
                .fillMaxSize()
                .padding(horizontal = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = {
                    Text(
                        stringResource(R.string.w23_shot_hub_search_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (state.searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { viewModel.setSearchQuery("") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.w23_spotlight_clear_cd))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.fillMaxWidth().testTag("shot_hub_search_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ScreenshotBucket.entries.forEach { bucket ->
                    val selected = state.selectedBucket == bucket
                    val count = state.bucketCounts[bucket] ?: 0
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.tap()
                            viewModel.selectBucket(bucket)
                        },
                        label = {
                            Text("${stringResource(bucket.labelRes)} ($count)", maxLines = 1)
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(selected),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("shot_bucket_${bucket.name.lowercase()}")
                    )
                }
            }

            if (state.isScanningOcr) {
                val (done, total) = state.ocrProgress
                SafaiCard(tonal = true) {
                    Text(
                        text = stringResource(R.string.w23_shot_hub_scanning, done, total),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    if (total > 0) {
                        LinearProgressIndicator(
                            progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            } else if (state.allItems.any { !it.isIndexed }) {
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        viewModel.scanUnindexed { count ->
                            onShowSnackbar(context.getString(R.string.w23_shot_hub_ocr_done, count))
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("shot_hub_scan_ocr_btn")
                ) {
                    Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.w23_shot_hub_scan_btn))
                }
            }

            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.allItems.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Rounded.DocumentScanner,
                        title = stringResource(R.string.w23_shot_hub_empty_title),
                        message = stringResource(R.string.w23_shot_hub_empty_body),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                state.visibleItems.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.w23_shot_hub_no_match),
                        message = stringResource(R.string.w23_shot_hub_subtitle),
                        actionLabel = stringResource(R.string.w22_reset_526d6),
                        onAction = {
                            viewModel.selectBucket(ScreenshotBucket.ALL)
                            viewModel.setSearchQuery("")
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("shot_hub_list"),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(top = 4.dp, bottom = Spacing.xxl)
                    ) {
                        items(state.visibleItems, key = { it.file.path }) { item ->
                            val isSelected = item.file.path in state.selectedPaths
                            ScreenshotHubRowCard(
                                item = item,
                                searchQuery = state.searchQuery,
                                selected = isSelected,
                                onToggle = {
                                    haptics.tap()
                                    viewModel.toggleSelection(item.file.path)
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
private fun ScreenshotHubRowCard(
    item: ScreenshotHubItem,
    searchQuery: String,
    selected: Boolean,
    onToggle: () -> Unit
) {
    val border = if (selected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    }
    val bg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
        color = bg,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag("shot_row_${item.file.name}")
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            val thumbSize = com.example.ui.theme.LocalThumbnailSizePreset.current.sizeDp.dp
            Box(
                modifier = Modifier
                    .size(thumbSize)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                ThumbnailImage(
                    file = item.file.toMediaFile(),
                    size = thumbSize,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.file.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = stringResource(item.bucket.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                val snippet = item.ocr?.extractedText?.let {
                    SpotlightCatalog.extractSnippet(it, searchQuery, maxChars = 76)
                }.orEmpty()
                if (snippet.isNotBlank()) {
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = Formatters.formatBytes(item.file.sizeBytes),
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
