package com.example.ui.duplicates

import androidx.compose.runtime.Composable

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.scan.ScanState
import com.example.data.settings.DuplicateRulePreset
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.EmptyState
import com.example.ui.components.PermissionCard
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.RangeSelectionBar
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiStickyHeader
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.SmartTipBanner
import com.example.ui.components.StickyFolderHeader
import com.example.ui.components.StorageBreakdownChart
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.components.selectPathRange
import androidx.compose.ui.text.style.TextOverflow
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import java.io.File

@OptIn(ExperimentalLayoutApi::class)

internal fun LazyListScope.addDuplicatesControlsSection(
    context: Context,
    diagnostics: DiagnosticsLogger,
    uiState: DuplicatesUiState,
    scanState: ScanState,
    dismissedTips: Set<String>,
    visibleGroups: List<DuplicateGroupUi>,
    orderedVisibleGroupIds: List<String>,
    groupsById: Map<String, DuplicateGroupUi>,
    catOptions: List<QuickFilterOption<MediaCategory?>>,
    presetOptions: List<QuickFilterOption<DuplicateRulePreset>>,
    hasFilters: Boolean,
    groupByFolder: Boolean,
    onSetGroupByFolder: (Boolean) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onDismissTip: () -> Unit,
    onSelectCategory: (MediaCategory?) -> Unit,
    onResetFilters: () -> Unit,
    onToggleConfidence: (String) -> Unit,
    onApplyRulePreset: (DuplicateRulePreset) -> Unit,
    onSelectRecommendedForCertain: () -> Unit,
    onOpenReviewSheet: () -> Unit,
    onSetGroupSelection: (DuplicateGroupUi, Boolean) -> Unit,
    onSelectAllDuplicates: () -> Unit,
    onDeselectAllDuplicates: () -> Unit,
    onSelectFormatFilter: (String?) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onQuickKeepOldest: () -> Unit = {},
    onQuickKeepNewest: () -> Unit = {},
    onQuickKeepShortestPath: () -> Unit = {},
    onQuickKeepBestQuality: () -> Unit = {},
    onQuickInvert: () -> Unit = {},
    onSelectSourceFilter: (DupSourceFilter) -> Unit = {},
    onSelectMinSizeFilter: (DupMinSizeFilter) -> Unit = {}
) {
    if (StorageAccess.isPartialMediaAccess(context)) {
        item {
            PermissionCard(
                title = stringResource(R.string.dup_partial_access_title),
                text = stringResource(R.string.dup_partial_access_body),
                buttonLabel = stringResource(R.string.dup_partial_access_btn),
                onClick = {
                    val res = SafeFileActions.openSystemIntent(
                        context = context,
                        primaryIntent = StorageAccess.appDetailsIntent(context),
                        diagnostics = diagnostics,
                        errorMessage = "Could not open app settings"
                    )
                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                }
            )
        }
    }

    if (scanState is ScanState.Running) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = stringResource(R.string.dup_scan_in_progress_banner),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }

    item {
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onSearchFocusChange(it.isFocused) },
            placeholder = { Text(stringResource(R.string.dup_search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.dup_search_clear_cd))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        )
    }

    item {
        SmartTipBanner(
            visible = "tip_duplicates_longpress" !in dismissedTips,
            title = stringResource(R.string.dup_tip_title),
            message = stringResource(R.string.dup_tip_body),
            onDismiss = onDismissTip
        )
    }

    item {
        UnifiedFilterBar(
            options = catOptions,
            selectedId = uiState.selectedCategory,
            onSelect = onSelectCategory,
            showReset = hasFilters,
            onReset = onResetFilters
        )
    }

    item {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                listOf("Certain" to Success, "Likely" to Warning, "Review" to Danger).forEach { (conf, color) ->
                    val selected = conf in uiState.confidenceFilter
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                            .clickable { onToggleConfidence(conf) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = if (selected) color.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, if (selected) color else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(
                                text = conf,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (uiState.protectedFolders.isNotEmpty()) {
                    SafetyBadgeChip(
                        text = stringResource(R.string.dup_protected_badge, uiState.protectedFolders.size),
                        icon = Icons.Rounded.VerifiedUser,
                        tint = Success
                    )
                }
            }
            UnifiedFilterBar(
                options = presetOptions,
                selectedId = uiState.activeRulePreset,
                onSelect = onApplyRulePreset,
                showReset = uiState.activeRulePreset != DuplicateRulePreset.BALANCED,
                onReset = { onApplyRulePreset(DuplicateRulePreset.BALANCED) }
            )
            DuplicatesSourceAndSizeFilterRow(
                selectedSource = uiState.selectedSourceFilter,
                selectedMinSize = uiState.selectedMinSizeFilter,
                onSelectSource = onSelectSourceFilter,
                onSelectMinSize = onSelectMinSizeFilter
            )
            if (uiState.filteredGroups.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().testTag("dup_quick_presets_row"),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    listOf(
                        stringResource(R.string.dup_preset_best_quality) to onQuickKeepBestQuality,
                        stringResource(R.string.dup_preset_newest) to onQuickKeepNewest,
                        stringResource(R.string.dup_preset_oldest) to onQuickKeepOldest,
                        stringResource(R.string.dup_preset_shortest_path) to onQuickKeepShortestPath,
                        stringResource(R.string.dup_preset_invert) to onQuickInvert
                    ).forEach { (label, action) ->
                        FilterChip(
                            selected = false,
                            onClick = action,
                            label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(false),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }

    if (uiState.filteredGroups.isNotEmpty()) {
        item {
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dup_sets_found_format, uiState.filteredGroups.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                R.string.dup_selected_summary_format,
                                uiState.totalSelectedCount,
                                Formatters.formatBytes(uiState.totalSelectedBytes)
                            ),
                            style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        TextButton(
                            onClick = onSelectRecommendedForCertain,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.dup_auto_pick_btn), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        Button(
                            onClick = onOpenReviewSheet,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            enabled = uiState.totalSelectedCount > 0,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.dup_review_btn), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    FilterChip(
                        selected = !groupByFolder,
                        onClick = { onSetGroupByFolder(false) },
                        label = { Text(stringResource(R.string.dup_group_by_category), fontSize = 11.sp, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(!groupByFolder),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dup_group_category_chip")
                    )
                    FilterChip(
                        selected = groupByFolder,
                        onClick = { onSetGroupByFolder(true) },
                        label = { Text(stringResource(R.string.dup_group_by_folder), fontSize = 11.sp, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(groupByFolder),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dup_group_folder_chip")
                    )
                }
            }
        }
        if (uiState.totalSelectedCount > 0) {
            item {
                val selectedGroupIds = remember(visibleGroups, uiState.fileKeepOverrides) {
                    visibleGroups.mapNotNull { g ->
                        val hasRemoval = g.files.any { !(uiState.fileKeepOverrides[it.file.path] ?: it.recommendedKeep) }
                        if (hasRemoval) g.id.toString() else null
                    }
                }
                val bounds = remember(selectedGroupIds, orderedVisibleGroupIds) {
                    val idxs = orderedVisibleGroupIds.mapIndexedNotNull { idx, id ->
                        if (id in selectedGroupIds) idx to id else null
                    }
                    if (idxs.size >= 2) idxs.first().second to idxs.last().second else null
                }
                RangeSelectionBar(
                    selectedCount = uiState.totalSelectedCount,
                    onSelectRange = bounds?.let { (fromId, toId) ->
                        {
                            selectPathRange(orderedVisibleGroupIds, fromId, toId).forEach { id ->
                                groupsById[id]?.let { g -> onSetGroupSelection(g, true) }
                            }
                        }
                    },
                    onSelectAll = onSelectAllDuplicates,
                    onClear = onDeselectAllDuplicates
                )
            }
        }
    }

    if ((uiState.selectedCategory == null || uiState.selectedCategory == MediaCategory.AUDIO) && uiState.allAudioFiles.isNotEmpty()) {
        item {
            StorageBreakdownChart(
                allFiles = uiState.allAudioFiles,
                duplicateGroups = uiState.allGroups,
                onSelectFormatFilter = onSelectFormatFilter
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.addDuplicateGroupListItems(
    headerPrefix: String,
    uiState: DuplicatesUiState,
    visibleGroups: List<DuplicateGroupUi>,
    groupedVisible: Map<MediaCategory, List<DuplicateGroupUi>>,
    groupedByFolder: Map<String, List<DuplicateGroupUi>>,
    groupByFolder: Boolean,
    showEmptyStateInList: Boolean,
    currentlyPlayingPath: String?,
    auditionProgressMs: Long,
    exoPlayer: ExoPlayer?,
    onSetCurrentlyPlayingPath: (String?) -> Unit,
    onToggleKeep: (DuplicateGroupUi, String) -> Unit,
    onCompare: (Long) -> Unit,
    onNotDuplicate: (DuplicateGroupUi) -> Unit,
    onCleanGroup: (DuplicateGroupUi) -> Unit,
    onSelectStrategy: (DuplicateGroupUi, KeepStrategy) -> Unit,
    onEditTags: (MediaFile) -> Unit,
    onBatchEditTags: (List<MediaFile>) -> Unit,
    onInspectFile: (MediaFile) -> Unit,
    onShowMessage: (String) -> Unit,
    onIgnoreFolder: (String) -> Unit,
    onAiPickBest: (DuplicateGroupUi) -> Unit,
    onResetFilters: () -> Unit,
    onToggleFolderSelection: (List<DuplicateGroupUi>, Boolean) -> Unit,
    onLoadMore: () -> Unit
) {
    if (showEmptyStateInList && uiState.filteredGroups.isEmpty()) {
        item {
            EmptyState(
                icon = Icons.Rounded.SearchOff,
                illustrationRes = R.drawable.img_empty_duplicates,
                title = stringResource(R.string.dup_empty_title),
                message = "No duplicate files match your filter or search criteria.",
                actionLabel = "Reset Filters",
                onAction = onResetFilters,
                modifier = Modifier.padding(vertical = Spacing.lg)
            )
        }
    }

    val renderGroupCard: @androidx.compose.runtime.Composable (DuplicateGroupUi) -> Unit = { group ->
        DuplicateGroupCard(
            group = group,
            fileKeepOverrides = uiState.fileKeepOverrides,
            onToggleKeep = { path -> onToggleKeep(group, path) },
            onCompare = { onCompare(group.id) },
            onNotDuplicate = { onNotDuplicate(group) },
            onCleanGroup = { onCleanGroup(group) },
            onSelectStrategy = { strategy -> onSelectStrategy(group, strategy) },
            onEditTags = onEditTags,
            onBatchEditTags = onBatchEditTags,
            currentlyPlayingPath = currentlyPlayingPath,
            onTogglePlayAudio = { audioFile ->
                val player = exoPlayer
                if (player == null) {
                    onShowMessage("Audio preview player is unavailable on this device.")
                    return@DuplicateGroupCard
                }
                if (currentlyPlayingPath == audioFile.path) {
                    runCatching { player.stop() }
                    onSetCurrentlyPlayingPath(null)
                } else {
                    runCatching {
                        val uri = if (audioFile.uri != null) Uri.parse(audioFile.uri) else Uri.fromFile(File(audioFile.path))
                        player.setMediaItem(MediaItem.fromUri(uri))
                        player.prepare()
                        player.playWhenReady = true
                        onSetCurrentlyPlayingPath(audioFile.path)
                    }.onFailure {
                        onSetCurrentlyPlayingPath(null)
                        onShowMessage("Unable to play ${audioFile.name}")
                    }
                }
            },
            playingProgressMs = auditionProgressMs,
            onInspectFile = onInspectFile,
            onShowMessage = onShowMessage,
            onIgnoreFolder = onIgnoreFolder,
            isAiPicking = uiState.aiAnalyzingGroupId == group.id,
            aiRationale = uiState.aiGroupRationale[group.id],
            onAiPickBest = { onAiPickBest(group) }
        )
    }

    if (groupByFolder) {
        groupedByFolder.forEach { (folderTitle, folderGroups) ->
            val selectedInFolder = folderGroups.count { g ->
                g.files.any { !(uiState.fileKeepOverrides[it.file.path] ?: it.recommendedKeep) }
            }
            stickyHeader(key = "${headerPrefix}_folder_$folderTitle") {
                StickyFolderHeader(
                    folderTitle = folderTitle,
                    itemCount = folderGroups.size,
                    totalBytes = folderGroups.sumOf { it.reclaimableBytes },
                    selectedCount = selectedInFolder,
                    onToggleSelectFolder = {
                        val selectAll = selectedInFolder < folderGroups.size
                        onToggleFolderSelection(folderGroups, selectAll)
                    }
                )
            }
            items(items = folderGroups, key = { it.id }) { group ->
                renderGroupCard(group)
            }
        }
    } else {
        groupedVisible.forEach { (category, catGroups) ->
            val catTitle = when (category) {
                MediaCategory.IMAGE -> "Photos"
                MediaCategory.AUDIO -> "Audio & Music"
                MediaCategory.VIDEO -> "Videos"
                MediaCategory.DOCUMENT -> "Documents & PDFs"
                MediaCategory.ARCHIVE -> "Archives"
                MediaCategory.APK -> "APKs"
                MediaCategory.OTHER -> "Other Files"
            }
            stickyHeader(key = "${headerPrefix}_${category.name}") {
                SafaiStickyHeader(title = catTitle, count = catGroups.size)
            }
            items(items = catGroups, key = { it.id }) { group ->
                renderGroupCard(group)
            }
        }
    }

    if (uiState.filteredGroups.size > visibleGroups.size) {
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                    .clickable(onClick = onLoadMore),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Box(modifier = Modifier.padding(Spacing.md), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.dup_show_more_format, uiState.filteredGroups.size - visibleGroups.size),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DuplicatesSourceAndSizeFilterRow(
    selectedSource: DupSourceFilter,
    selectedMinSize: DupMinSizeFilter,
    onSelectSource: (DupSourceFilter) -> Unit,
    onSelectMinSize: (DupMinSizeFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dup_source_size_filter_row"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            listOf(
                DupSourceFilter.WHATSAPP to R.string.dup_source_whatsapp,
                DupSourceFilter.TELEGRAM to R.string.dup_source_telegram,
                DupSourceFilter.DOWNLOADS to R.string.dup_source_downloads,
                DupSourceFilter.CAMERA to R.string.dup_source_camera
            ).forEach { (source, labelRes) ->
                val isSelected = selectedSource == source
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSource(source) },
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(isSelected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dup_source_chip_${source.testKey}")
                )
            }
            listOf(
                DupMinSizeFilter.OVER_1_MB to R.string.dup_size_over_1mb,
                DupMinSizeFilter.OVER_10_MB to R.string.dup_size_over_10mb,
                DupMinSizeFilter.OVER_100_MB to R.string.dup_size_over_100mb
            ).forEach { (sizeFilter, labelRes) ->
                val isSelected = selectedMinSize == sizeFilter
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectMinSize(sizeFilter) },
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(isSelected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dup_size_chip_${sizeFilter.testKey}")
                )
            }
        }
    }
}

