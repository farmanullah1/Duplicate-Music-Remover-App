package com.example.ui.duplicates

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.core.Formatters
import com.example.data.scan.ScanState
import com.example.data.scan.ScanStateHolder
import com.example.data.settings.AppSettings
import com.example.data.settings.DuplicateRulePreset
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.EmptyState
import com.example.ui.components.FastScrollThumb
import com.example.ui.components.KeyboardShortcutsDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SelectionBottomBar
import com.example.ui.components.TopBarOverflowAction
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.rangeDragSelectable
import com.example.ui.components.rememberIsWideLayout
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DuplicatesScreen(
    initialCategory: String?,
    onNavigateToCompare: (Long) -> Unit,
    onNavigateToScan: () -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialMatchType: String? = null,
    onOpenHistory: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    viewModel: DuplicatesViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            DuplicatesViewModel(
                fileRepository = c.fileRepository,
                trashUseCase = c.trashUseCase,
                settingsRepository = c.settingsRepository,
                diagnostics = c.diagnosticsLogger,
                safeCleanupUseCase = c.safeCleanupUseCase
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val pendingPresetPreview by viewModel.pendingPresetPreview.collectAsStateWithLifecycle()
    val canUndoSelection by viewModel.canUndoSelection.collectAsStateWithLifecycle()
    val lastCleanedTrashIds by viewModel.lastCleanedTrashIds.collectAsStateWithLifecycle()
    val scanState by ScanStateHolder.state.collectAsStateWithLifecycle()
    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(
        initialValue = AppSettings()
    )
    val coroutineScope = rememberCoroutineScope()
    val isWide = rememberIsWideLayout()

    var showBatchMenu by remember { mutableStateOf(false) }
    var showShortcutsDialog by remember { mutableStateOf(false) }
    var selectedCompareGroupId by rememberSaveable { mutableLongStateOf(-1L) }
    var previewingFile by remember { mutableStateOf<MediaFile?>(null) }
    var fileToEditMetadata by remember { mutableStateOf<MediaFile?>(null) }
    var groupToConfirmClean by remember { mutableStateOf<DuplicateGroupUi?>(null) }
    var showConfirmDeleteForeverDialog by remember { mutableStateOf(false) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var showBatchAudioMetadataDialog by remember { mutableStateOf(false) }
    var batchAudioTargetFiles by remember { mutableStateOf<List<MediaFile>>(emptyList()) }
    var isSearchFocused by remember { mutableStateOf(false) }
    var pendingAiGroupForConsent by remember { mutableStateOf<DuplicateGroupUi?>(null) }
    val defaultCleanViewMode = com.example.ui.theme.LocalCleanViewMode.current
    var deckMode by rememberSaveable { mutableStateOf(defaultCleanViewMode == com.example.data.settings.CleanViewMode.DECK) }
    var reviewedDeckIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var deckUndoStack by remember { mutableStateOf<List<Pair<Long, DuplicateDeckDecision>>>(emptyList()) }

    val handleUndo: () -> Unit = {
        if (canUndoSelection && viewModel.undoLastSelection()) {
            onShowSnackbar(context.getString(R.string.dup_selection_undone))
        } else if (lastCleanedTrashIds.isNotEmpty()) {
            val ids = lastCleanedTrashIds
            viewModel.undoTrash(ids)
            onShowSnackbar(context.getString(R.string.dup_restored_snack, ids.size))
        }
    }

    val activeCompareGroup = remember(uiState.filteredGroups, selectedCompareGroupId) {
        uiState.filteredGroups.firstOrNull { it.id == selectedCompareGroupId }
            ?: uiState.filteredGroups.firstOrNull()
    }
    val activeCompareIndex = remember(uiState.filteredGroups, activeCompareGroup) {
        if (activeCompareGroup == null) -1 else uiState.filteredGroups.indexOfFirst { it.id == activeCompareGroup.id }
    }

    val exoPlayer = remember {
        runCatching {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_OFF
            }
        }.getOrNull()
    }
    var currentlyPlayingPath by remember { mutableStateOf<String?>(null) }
    var auditionProgressMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(exoPlayer) {
        val player = exoPlayer
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    currentlyPlayingPath = null
                    auditionProgressMs = 0L
                }
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
            runCatching { player?.release() }
        }
    }

    LaunchedEffect(exoPlayer, currentlyPlayingPath) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (isActive && currentlyPlayingPath != null) {
            auditionProgressMs = player.currentPosition
            delay(150)
        }
    }

    LaunchedEffect(initialCategory) {
        if (!initialCategory.isNullOrBlank()) {
            val cat = runCatching { MediaCategory.valueOf(initialCategory) }.getOrNull()
            viewModel.setCategory(cat)
        }
    }

    LaunchedEffect(initialMatchType) {
        if (!initialMatchType.isNullOrBlank()) {
            val parsed = runCatching { MatchType.valueOf(initialMatchType) }.getOrNull()
            viewModel.setMatchType(parsed)
        }
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.tab_duplicates),
        subtitle = if (uiState.allGroups.isNotEmpty()) {
            stringResource(R.string.dup_subtitle_sets, uiState.filteredGroups.size, Formatters.formatBytes(uiState.totalReclaimable))
        } else null,
        overflowActions = listOf(
            TopBarOverflowAction(
                id = "dup_sort_space",
                label = stringResource(R.string.dup_sort_space),
                icon = Icons.AutoMirrored.Rounded.Sort,
                onClick = { viewModel.setSort(DupSort.MOST_SPACE) }
            ),
            TopBarOverflowAction(
                id = "dup_sort_files",
                label = stringResource(R.string.dup_sort_files),
                icon = Icons.AutoMirrored.Rounded.Sort,
                onClick = { viewModel.setSort(DupSort.MOST_FILES) }
            ),
            TopBarOverflowAction(
                id = "dup_sort_name",
                label = stringResource(R.string.dup_sort_name),
                icon = Icons.AutoMirrored.Rounded.Sort,
                onClick = { viewModel.setSort(DupSort.NAME) }
            ),
            TopBarOverflowAction(
                id = "dup_history",
                label = stringResource(R.string.dup_history_cd),
                icon = Icons.Rounded.History,
                onClick = onOpenHistory
            ),
            TopBarOverflowAction(
                id = "dup_shortcuts",
                label = stringResource(R.string.shortcuts_dialog_title),
                icon = Icons.Rounded.Keyboard,
                onClick = { showShortcutsDialog = true }
            )
        ),
        actions = {
            if (canUndoSelection || lastCleanedTrashIds.isNotEmpty()) {
                IconButton(
                    onClick = handleUndo,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.dup_undo_cd))
                }
            }
            if (uiState.allGroups.isNotEmpty()) {
                IconButton(
                    onClick = { deckMode = !deckMode },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (deckMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.Style,
                        contentDescription = stringResource(
                            if (deckMode) R.string.dup_mode_list else R.string.dup_mode_deck
                        )
                    )
                }
                Box {
                    IconButton(onClick = { showBatchMenu = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = stringResource(R.string.dup_batch_tools_cd))
                    }
                    DuplicatesBatchActionsMenu(
                        expanded = showBatchMenu,
                        onDismiss = { showBatchMenu = false },
                        uiState = uiState,
                        viewModel = viewModel,
                        onOpenBatchRename = { showBatchRenameDialog = true },
                        onOpenBatchAudioTags = { files ->
                            batchAudioTargetFiles = files
                            showBatchAudioMetadataDialog = true
                        },
                        onShowSnackbar = onShowSnackbar
                    )
                }
            }
        },
        error = errorState,
        onRetryError = viewModel::clearError,
        onDismissError = viewModel::clearError,
        onOpenDiagnostics = onOpenDiagnostics,
        bottomBar = {
            if (uiState.totalSelectedCount > 0) {
                SelectionBottomBar(
                    count = uiState.totalSelectedCount,
                    size = uiState.totalSelectedBytes,
                    onClear = viewModel::deselectAllDuplicates,
                    onDelete = {
                        if (scanState is ScanState.Running) {
                            onShowSnackbar(context.getString(R.string.dup_wait_scan))
                        } else {
                            viewModel.setReviewSheetOpen(true)
                        }
                    },
                    label = stringResource(R.string.dup_review_and_clean)
                )
            }
        },
        modifier = modifier.safaiKeyboardShortcuts(
            onSelectAll = viewModel::selectAllDuplicates,
            onUndo = handleUndo,
            onMoveFocus = { delta ->
                val list = uiState.filteredGroups
                if (list.isNotEmpty()) {
                    val cur = activeCompareIndex.coerceAtLeast(0)
                    val next = (cur + delta).coerceIn(0, list.lastIndex)
                    selectedCompareGroupId = list[next].id
                }
            },
            onOpenFocused = {
                activeCompareGroup?.let { g -> onNavigateToCompare(g.id) }
            },
            onDeleteSelection = {
                if (uiState.totalSelectedCount > 0 && scanState !is ScanState.Running) {
                    viewModel.setReviewSheetOpen(true)
                }
            },
            onEscape = {
                if (showShortcutsDialog) showShortcutsDialog = false
                else if (uiState.searchQuery.isNotEmpty()) viewModel.setSearchQuery("")
                else if (uiState.totalSelectedCount > 0) viewModel.deselectAllDuplicates()
            },
            onShowShortcuts = { showShortcutsDialog = true },
            isTextInputActive = {
                isSearchFocused ||
                    fileToEditMetadata != null ||
                    showBatchAudioMetadataDialog ||
                    showBatchRenameDialog ||
                    previewingFile != null
            }
        )
    ) { contentModifier ->
        if (uiState.allGroups.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.ContentCopy,
                illustrationRes = R.drawable.img_empty_duplicates,
                title = stringResource(R.string.dup_empty_noscan_title),
                message = stringResource(R.string.dup_empty_noscan_message),
                actionLabel = stringResource(R.string.action_scan_now),
                onAction = onNavigateToScan,
                modifier = contentModifier
            )
        } else {
            val haptics = rememberSafaiHaptics()
            var renderLimit by rememberSaveable { mutableIntStateOf(500) }
            val rememberedSettings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(
                initialValue = com.example.data.settings.AppSettings()
            )
            var groupByFolder by remember(rememberedSettings.screenSortMemory.duplicatesGroupByFolder) {
                mutableStateOf(rememberedSettings.screenSortMemory.duplicatesGroupByFolder)
            }
            val visibleGroups = remember(uiState.filteredGroups, renderLimit) { uiState.filteredGroups.take(renderLimit) }
            val groupedVisible = remember(visibleGroups) { visibleGroups.groupBy { it.category } }
            val groupedByFolder = remember(visibleGroups) {
                visibleGroups.groupBy { g ->
                    val folderPath = g.files.firstOrNull { !it.recommendedKeep }?.file?.folder
                        ?: g.files.firstOrNull()?.file?.folder
                        ?: "Storage"
                    File(folderPath).name.ifBlank { folderPath }
                }
            }
            val groupsById = remember(visibleGroups) { visibleGroups.associateBy { it.id.toString() } }
            val orderedVisibleGroupIds = remember(groupByFolder, groupedVisible, groupedByFolder) {
                val list = if (groupByFolder) groupedByFolder.values else groupedVisible.values
                list.flatten().map { it.id.toString() }
            }
            val catOptions = remember(uiState.allGroups, uiState.selectedCategory) {
                buildList<QuickFilterOption<MediaCategory?>> {
                    add(QuickFilterOption(null, "All", uiState.allGroups.size))
                    MediaCategory.entries.filter { it != MediaCategory.OTHER }.forEach { cat ->
                        val count = uiState.allGroups.count { it.category == cat }
                        if (count > 0 || uiState.selectedCategory == cat) {
                            add(QuickFilterOption(cat, cat.name.lowercase().replaceFirstChar { it.uppercase() }, count))
                        }
                    }
                }
            }
            val hasFilters = uiState.selectedCategory != null ||
                uiState.selectedMatchType != null ||
                uiState.selectedSourceFilter != DupSourceFilter.ALL ||
                uiState.selectedMinSizeFilter != DupMinSizeFilter.ALL ||
                uiState.searchQuery.isNotEmpty() ||
                !uiState.selectedFormatFilter.isNullOrBlank() ||
                uiState.confidenceFilter.size < 3
            val presetOptions = remember {
                DuplicateRulePreset.entries.map { preset -> QuickFilterOption(preset, preset.label) }
            }

            val handleAiPickBest: (DuplicateGroupUi) -> Unit = { group ->
                if (settings.cloudAiEnabled) {
                    viewModel.aiPickBestForGroup(group, appContainer.geminiAdvisorService) { msg -> onShowSnackbar(msg) }
                } else {
                    pendingAiGroupForConsent = group
                }
            }

            val handleCleanGroupClick: (DuplicateGroupUi) -> Unit = { group ->
                if (scanState is ScanState.Running) {
                    onShowSnackbar(context.getString(R.string.dup_wait_scan))
                } else {
                    groupToConfirmClean = group
                }
            }

            val handleNotDuplicate: (DuplicateGroupUi) -> Unit = { group ->
                viewModel.markNotDuplicate(group) { undoFn ->
                    onShowSnackbarWithAction(
                        context.getString(R.string.dup_not_dup_snack),
                        context.getString(R.string.dup_undo_label)
                    ) {
                        coroutineScope.launch { undoFn() }
                    }
                }
            }

            val handleIgnoreFolder: (String) -> Unit = { folder ->
                viewModel.ignoreFolder(folder) {
                    onShowSnackbarWithAction(
                        context.getString(R.string.dup_protected_folder_snack, File(folder).name),
                        context.getString(R.string.dup_undo_label)
                    ) {
                        viewModel.undoIgnoreFolder(folder)
                    }
                }
            }

            fun androidx.compose.foundation.lazy.LazyListScope.controlsSection() {
                if (uiState.selectedMatchType == MatchType.EXACT_CONTENT) {
                    item(key = "dup_exact_match_chip") {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.setMatchType(null) },
                            label = { Text(stringResource(R.string.dup_filter_exact_only)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Verified,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.dup_filter_exact_clear_cd),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                addDuplicatesControlsSection(
                    context = context,
                    diagnostics = appContainer.diagnosticsLogger,
                    uiState = uiState,
                    scanState = scanState,
                    dismissedTips = settings.dismissedTips,
                    visibleGroups = visibleGroups,
                    orderedVisibleGroupIds = orderedVisibleGroupIds,
                    groupsById = groupsById,
                    catOptions = catOptions,
                    presetOptions = presetOptions,
                    hasFilters = hasFilters,
                    groupByFolder = groupByFolder,
                    onSetGroupByFolder = { enabled ->
                        groupByFolder = enabled
                        viewModel.setGroupByFolderRemembered(enabled)
                    },
                    onSearchFocusChange = { isSearchFocused = it },
                    onSearchQueryChange = viewModel::setSearchQuery,
                    onDismissTip = {
                        coroutineScope.launch {
                            appContainer.settingsRepository.update {
                                it.copy(dismissedTips = it.dismissedTips + "tip_duplicates_longpress")
                            }
                        }
                    },
                    onSelectCategory = viewModel::setCategory,
                    onResetFilters = viewModel::resetFilters,
                    onToggleConfidence = viewModel::toggleConfidence,
                    onApplyRulePreset = { preset -> viewModel.requestRulePresetPreview(preset) },
                    onSelectRecommendedForCertain = viewModel::selectRecommendedForCertain,
                    onOpenReviewSheet = { viewModel.setReviewSheetOpen(true) },
                    onSetGroupSelection = viewModel::setGroupSelection,
                    onSelectAllDuplicates = viewModel::selectAllDuplicates,
                    onDeselectAllDuplicates = viewModel::deselectAllDuplicates,
                    onSelectFormatFilter = viewModel::setFormatFilter,
                    onShowSnackbar = onShowSnackbar,
                    onQuickKeepOldest = {
                        viewModel.selectPurgeCopiesOldest()
                        onShowSnackbar(context.getString(R.string.dup_preset_applied_oldest, uiState.filteredGroups.size))
                    },
                    onQuickKeepNewest = {
                        viewModel.selectKeepNewest()
                        onShowSnackbar(context.getString(R.string.dup_preset_applied_newest, uiState.filteredGroups.size))
                    },
                    onQuickKeepShortestPath = {
                        val n = viewModel.selectShortestPath()
                        onShowSnackbar(context.getString(R.string.dup_preset_applied_shortest, n))
                    },
                    onQuickKeepBestQuality = {
                        viewModel.selectBestBitrate()
                        viewModel.selectSharpestPhotos()
                        onShowSnackbar(context.getString(R.string.dup_preset_applied_best, uiState.filteredGroups.size))
                    },
                    onQuickInvert = viewModel::invertSelection,
                    onSelectSourceFilter = viewModel::setSourceFilter,
                    onSelectMinSizeFilter = viewModel::setMinSizeFilter
                )
            }

            fun androidx.compose.foundation.lazy.LazyListScope.groupsList(
                prefix: String,
                showEmpty: Boolean
            ) {
                addDuplicateGroupListItems(
                    headerPrefix = prefix,
                    uiState = uiState,
                    visibleGroups = visibleGroups,
                    groupedVisible = groupedVisible,
                    groupedByFolder = groupedByFolder,
                    groupByFolder = groupByFolder,
                    showEmptyStateInList = showEmpty,
                    currentlyPlayingPath = currentlyPlayingPath,
                    auditionProgressMs = auditionProgressMs,
                    exoPlayer = exoPlayer,
                    onSetCurrentlyPlayingPath = { currentlyPlayingPath = it },
                    onToggleKeep = { group, path ->
                        if (!viewModel.toggleFileKeep(group, path)) {
                            onShowSnackbar(context.getString(R.string.dup_keep_one_guard))
                        }
                    },
                    onCompare = { gId ->
                        if (isWide) {
                            selectedCompareGroupId = gId
                        } else {
                            onNavigateToCompare(gId)
                        }
                    },
                    onNotDuplicate = handleNotDuplicate,
                    onCleanGroup = handleCleanGroupClick,
                    onSelectStrategy = viewModel::applyGroupStrategy,
                    onEditTags = { fileToEditMetadata = it },
                    onBatchEditTags = { files ->
                        batchAudioTargetFiles = files
                        showBatchAudioMetadataDialog = true
                    },
                    onInspectFile = { previewingFile = it },
                    onShowMessage = onShowSnackbar,
                    onIgnoreFolder = handleIgnoreFolder,
                    onAiPickBest = handleAiPickBest,
                    onResetFilters = viewModel::resetFilters,
                    onToggleFolderSelection = viewModel::setFolderGroupSelection,
                    onLoadMore = { renderLimit += 500 }
                )
            }

            val deckGroups = remember(uiState.filteredGroups, reviewedDeckIds) {
                uiState.filteredGroups.filter { it.id !in reviewedDeckIds }
            }
            val handleDeckDecision: (DuplicateGroupUi, DuplicateDeckDecision) -> Unit = { group, decision ->
                reviewedDeckIds = reviewedDeckIds + group.id
                deckUndoStack = (deckUndoStack + (group.id to decision)).takeLast(30)
                when (decision) {
                    DuplicateDeckDecision.STAGE_EXTRAS -> {
                        viewModel.setGroupSelection(group, true)
                    }
                    DuplicateDeckDecision.SKIP_KEEP_ALL -> {
                        viewModel.setGroupSelection(group, false)
                    }
                    DuplicateDeckDecision.NOT_DUPLICATE -> {
                        handleNotDuplicate(group)
                    }
                }
            }
            val handleUndoDeck: () -> Unit = {
                val last = deckUndoStack.lastOrNull()
                if (last != null) {
                    deckUndoStack = deckUndoStack.dropLast(1)
                    reviewedDeckIds = reviewedDeckIds - last.first
                    if (last.second == DuplicateDeckDecision.STAGE_EXTRAS || last.second == DuplicateDeckDecision.SKIP_KEEP_ALL) {
                        viewModel.undoLastSelection()
                    }
                }
            }

            if (deckMode) {
                DuplicatesTriageDeck(
                    groups = deckGroups,
                    fileKeepOverrides = uiState.fileKeepOverrides,
                    totalCount = uiState.filteredGroups.size,
                    reviewedCount = uiState.filteredGroups.size - deckGroups.size,
                    canUndoDeck = deckUndoStack.isNotEmpty(),
                    onDecision = handleDeckDecision,
                    onUndoDeck = handleUndoDeck,
                    onCompareGroup = { gId -> onNavigateToCompare(gId) },
                    onResetDeck = {
                        reviewedDeckIds = emptySet()
                        deckUndoStack = emptyList()
                    },
                    onSwitchToList = { deckMode = false },
                    showPath = settings.cleanShowPath,
                    showDimensions = settings.cleanShowDimensions,
                    showDate = settings.cleanShowDate,
                    showBitrate = settings.cleanShowBitrate,
                    modifier = contentModifier
                )
            } else TwoPaneSplitLayout(
                modifier = contentModifier,
                primaryWeight = 0.44f,
                secondaryWeight = 0.56f,
                primaryPane = {
                    val dupListState = rememberLazyListState()
                    val wideIndexKeys = remember(groupByFolder, groupedVisible, groupedByFolder) {
                        buildList<String?> {
                            val sections = if (groupByFolder) groupedByFolder.values else groupedVisible.values
                            sections.forEach { sectionGroups ->
                                add(null)
                                sectionGroups.forEach { add(it.id.toString()) }
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = dupListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = Spacing.sm)
                                .rangeDragSelectable(
                                    listState = dupListState,
                                    enabled = visibleGroups.isNotEmpty(),
                                    keyAtListIndex = { idx -> wideIndexKeys.getOrNull(idx) },
                                    isSelected = { key ->
                                        val g = groupsById[key]
                                        g?.files?.any { !(uiState.fileKeepOverrides[it.file.path] ?: it.recommendedKeep) } == true
                                    },
                                    onSetSelected = { key, sel ->
                                        groupsById[key]?.let { g -> viewModel.setGroupSelection(g, sel) }
                                    },
                                    onTick = { haptics.tap() }
                                ),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                        ) {
                            controlsSection()
                            groupsList(prefix = "dup_wide", showEmpty = true)
                        }
                        FastScrollThumb(
                            listState = dupListState,
                            totalItemsCount = visibleGroups.size + groupedVisible.size,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                },
                secondaryPane = {
                    DuplicatesInlineComparePane(
                        group = activeCompareGroup,
                        groupIndex = activeCompareIndex,
                        totalGroups = uiState.filteredGroups.size,
                        fileKeepOverrides = uiState.fileKeepOverrides,
                        protectedFolders = uiState.protectedFolders,
                        diagnostics = appContainer.diagnosticsLogger,
                        onStepGroup = { delta ->
                            val list = uiState.filteredGroups
                            if (list.isNotEmpty()) {
                                val next = (activeCompareIndex.coerceAtLeast(0) + delta).coerceIn(0, list.lastIndex)
                                selectedCompareGroupId = list[next].id
                            }
                        },
                        onOpenFullCompare = onNavigateToCompare,
                        onToggleKeep = { group, path ->
                            if (!viewModel.toggleFileKeep(group, path)) {
                                onShowSnackbar(context.getString(R.string.dup_keep_one_guard))
                            }
                        },
                        onSelectStrategy = viewModel::applyGroupStrategy,
                        onEditTags = { fileToEditMetadata = it },
                        onNotDuplicate = handleNotDuplicate,
                        onCleanGroup = handleCleanGroupClick,
                        onShowSnackbar = onShowSnackbar
                    )
                },
                compactContent = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                    ) {
                        controlsSection()
                        groupsList(prefix = "dup_compact", showEmpty = true)
                    }
                }
            )
        }
    }

    DuplicatesDialogsHost(
        context = context,
        coroutineScope = coroutineScope,
        diagnosticsLogger = appContainer.diagnosticsLogger,
        settings = settings,
        uiState = uiState,
        viewModel = viewModel,
        exoPlayer = exoPlayer,
        currentlyPlayingPath = currentlyPlayingPath,
        onClearCurrentlyPlayingPath = { currentlyPlayingPath = null },
        previewingFile = previewingFile,
        onDismissPreview = { previewingFile = null },
        groupToConfirmClean = groupToConfirmClean,
        onDismissGroupConfirm = { groupToConfirmClean = null },
        showConfirmDeleteForeverDialog = showConfirmDeleteForeverDialog,
        onRequestDeleteForever = { showConfirmDeleteForeverDialog = true },
        onDismissDeleteForever = { showConfirmDeleteForeverDialog = false },
        fileToEditMetadata = fileToEditMetadata,
        onDismissEditMetadata = { fileToEditMetadata = null },
        showBatchRenameDialog = showBatchRenameDialog,
        onDismissBatchRename = { showBatchRenameDialog = false },
        showBatchAudioMetadataDialog = showBatchAudioMetadataDialog,
        batchAudioTargetFiles = batchAudioTargetFiles,
        onDismissBatchAudio = { showBatchAudioMetadataDialog = false },
        pendingAiGroupForConsent = pendingAiGroupForConsent,
        onDismissAiConsent = { pendingAiGroupForConsent = null },
        pendingPresetPreview = pendingPresetPreview,
        onShowSnackbar = onShowSnackbar,
        onShowSnackbarWithAction = onShowSnackbarWithAction
    )

    if (showShortcutsDialog) {
        KeyboardShortcutsDialog(onDismiss = { showShortcutsDialog = false })
    }
}
