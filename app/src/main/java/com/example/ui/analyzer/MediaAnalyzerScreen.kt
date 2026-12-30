package com.example.ui.analyzer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.EmptyState
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.rememberSafaiHaptics
import java.util.Locale

@Composable
fun MediaAnalyzerScreen(
    onNavigateBack: () -> Unit,
    onQueueInCompressor: (List<String>) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { m, _, _ -> onShowSnackbar(m) },
    modifier: Modifier = Modifier,
    viewModel: MediaAnalyzerViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            MediaAnalyzerViewModel(
                scannedFileDao = c.database.scannedFileDao(),
                safeCleanupUseCase = c.safeCleanupUseCase,
                trashUseCase = c.trashUseCase,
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
        title = stringResource(R.string.w23_analyzer_title),
        subtitle = stringResource(R.string.w23_analyzer_subtitle),
        onNavigateBack = onNavigateBack,
        actions = {
            IconButton(
                onClick = {
                    haptics.tap()
                    viewModel.refresh()
                },
                modifier = Modifier.size(48.dp).testTag("analyzer_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.w22_reset_526d6))
            }
        },
        bottomBar = {
            val showVideoBar = state.activeTab == 0 && state.selectedVideoPaths.isNotEmpty()
            val showVoiceBar = state.activeTab == 1 && state.selectedVoicePaths.isNotEmpty()
            AnimatedVisibility(visible = showVideoBar || showVoiceBar, enter = fadeIn(), exit = fadeOut()) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
                    if (showVideoBar) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onQueueInCompressor(state.selectedVideoPaths.toList())
                            },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("analyzer_queue_btn")
                        ) {
                            Icon(Icons.Rounded.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.w23_analyzer_queue_btn, state.selectedVideoPaths.size),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                haptics.confirm()
                                viewModel.trashSelectedVoiceNotes { count, ids ->
                                    val msg = "Moved $count voice note(s) to Recycle Bin"
                                    if (ids.isNotEmpty()) {
                                        onShowSnackbarWithAction(msg, context.getString(R.string.action_undo)) {
                                            viewModel.undoTrash(ids)
                                        }
                                    } else onShowSnackbar(msg)
                                }
                            },
                            enabled = !state.isWorking,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("analyzer_trash_voice_btn")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.w23_analyzer_trash_voice_btn, state.selectedVoicePaths.size),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        modifier = modifier
    ) { contentModifier ->
        Column(
            modifier = contentModifier.fillMaxSize().padding(horizontal = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            TabRow(
                selectedTabIndex = state.activeTab,
                modifier = Modifier.fillMaxWidth().testTag("analyzer_tabs")
            ) {
                Tab(
                    selected = state.activeTab == 0,
                    onClick = { haptics.tap(); viewModel.setTab(0) },
                    text = { Text(stringResource(R.string.w23_analyzer_tab_videos), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("analyzer_tab_videos")
                )
                Tab(
                    selected = state.activeTab == 1,
                    onClick = { haptics.tap(); viewModel.setTab(1) },
                    text = { Text(stringResource(R.string.w23_analyzer_tab_voice), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("analyzer_tab_voice")
                )
            }

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (state.activeTab == 0) {
                SafaiCard(tonal = true) {
                    Text(
                        text = stringResource(
                            R.string.w23_analyzer_video_summary,
                            state.heavyVideos.size,
                            Formatters.formatBytes(state.totalVideoSaveableBytes)
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (state.heavyVideos.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.VideoLibrary,
                        title = stringResource(R.string.w23_analyzer_empty_videos),
                        message = stringResource(R.string.w23_analyzer_subtitle),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("analyzer_video_list"),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(bottom = Spacing.xxl)
                    ) {
                        items(state.heavyVideos, key = { it.file.path }) { item ->
                            val selected = item.file.path in state.selectedVideoPaths
                            HeavyVideoRow(
                                item = item,
                                selected = selected,
                                onToggle = {
                                    haptics.tap()
                                    viewModel.toggleVideo(item.file.path)
                                }
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceNoteFilter.entries.forEach { f ->
                        val selected = state.voiceFilter == f
                        FilterChip(
                            selected = selected,
                            onClick = { haptics.tap(); viewModel.setVoiceFilter(f) },
                            label = { Text(stringResource(f.labelRes), maxLines = 1) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(selected),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("voice_filter_${f.name.lowercase()}")
                        )
                    }
                }
                SafaiCard(tonal = true) {
                    Text(
                        text = stringResource(
                            R.string.w23_analyzer_voice_summary,
                            state.visibleVoiceNotes.size,
                            Formatters.formatBytes(state.totalVoiceBytes)
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (state.visibleVoiceNotes.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.w23_analyzer_empty_voice),
                        message = stringResource(R.string.w23_analyzer_subtitle),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("analyzer_voice_list"),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(bottom = Spacing.xxl)
                    ) {
                        items(state.visibleVoiceNotes, key = { it.file.path }) { item ->
                            val selected = item.file.path in state.selectedVoicePaths
                            VoiceNoteRow(
                                item = item,
                                selected = selected,
                                onToggle = {
                                    haptics.tap()
                                    viewModel.toggleVoice(item.file.path)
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
private fun HeavyVideoRow(item: HeavyVideoItem, selected: Boolean, onToggle: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).testTag("heavy_video_${item.file.name}")
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = Formatters.formatBytes(item.file.sizeBytes),
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.w23_analyzer_video_badge_mbmin, String.format(Locale.US, "%.1f", item.mbPerMinute)),
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = stringResource(R.string.w23_analyzer_video_est_save, Formatters.formatBytes(item.estimatedSavingsBytes)),
                    style = MaterialTheme.typography.labelSmall,
                    color = Success
                )
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun VoiceNoteRow(item: VoiceNoteItem, selected: Boolean, onToggle: () -> Unit) {
    val durSec = ((item.file.durationMs ?: 0L) / 1000L).coerceAtLeast(0L)
    val durLabel = if (durSec >= 60) "${durSec / 60}m ${durSec % 60}s" else "${durSec}s"
    Surface(
        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).testTag("voice_note_${item.file.name}")
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.sourceLabel} · $durLabel · ${Formatters.formatBytes(item.file.sizeBytes)}",
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
