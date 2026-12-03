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
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.SafaiApp
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.data.scan.ScanState
import com.example.data.scan.ScanStateHolder
import com.example.data.settings.AppSettings
import com.example.data.settings.DuplicateRulePreset
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.BatchAudioMetadataEditorDialog
import com.example.ui.components.BatchMetadataAndRenameDialog
import com.example.ui.components.CloudAiConsentDialog
import com.example.ui.components.EmptyState
import com.example.ui.components.FastScrollThumb
import com.example.ui.components.FilePreviewSheet
import com.example.ui.components.MetadataEditorDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SelectionBottomBar
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.rangeDragSelectable
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatImage
import com.example.ui.theme.Gold400
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Violet400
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
    val scanState by ScanStateHolder.state.collectAsStateWithLifecycle()
    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(
        initialValue = AppSettings()
    )
    val coroutineScope = rememberCoroutineScope()

    var showSortMenu by remember { mutableStateOf(false) }
    var showBatchMenu by remember { mutableStateOf(false) }
    var previewingFile by remember { mutableStateOf<MediaFile?>(null) }
    var fileToEditMetadata by remember { mutableStateOf<MediaFile?>(null) }
    var groupToConfirmClean by remember { mutableStateOf<DuplicateGroupUi?>(null) }
    var showConfirmDeleteForeverDialog by remember { mutableStateOf(false) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var showBatchAudioMetadataDialog by remember { mutableStateOf(false) }
    var batchAudioTargetFiles by remember { mutableStateOf<List<MediaFile>>(emptyList()) }
    var isSearchFocused by remember { mutableStateOf(false) }
    var pendingAiGroupForConsent by remember { mutableStateOf<DuplicateGroupUi?>(null) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    var currentlyPlayingPath by remember { mutableStateOf<String?>(null) }
    var auditionProgressMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    currentlyPlayingPath = null
                    auditionProgressMs = 0L
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(currentlyPlayingPath) {
        while (isActive && currentlyPlayingPath != null) {
            auditionProgressMs = exoPlayer.currentPosition
            delay(150)
        }
    }

    LaunchedEffect(initialCategory) {
        if (!initialCategory.isNullOrBlank()) {
            val cat = runCatching { MediaCategory.valueOf(initialCategory) }.getOrNull()
            viewModel.setCategory(cat)
        }
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.tab_duplicates),
        subtitle = if (uiState.allGroups.isNotEmpty()) {
            "${uiState.filteredGroups.size} sets · ${Formatters.formatBytes(uiState.totalReclaimable)} reclaimable"
        } else null,
        actions = {
            if (uiState.allGroups.isNotEmpty()) {
                Box {
                    IconButton(onClick = { showBatchMenu = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Batch selection tools")
                    }
                    DropdownMenu(
                        expanded = showBatchMenu,
                        onDismissRequest = { showBatchMenu = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        DropdownMenuItem(
                            text = { Text("Keep Sharpest Photo") },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CatImage) },
                            onClick = {
                                showBatchMenu = false
                                viewModel.selectSharpestPhotos { groupsCount ->
                                    if (groupsCount > 0) {
                                        onShowSnackbar("Selected sharpest keepers across $groupsCount photo group(s)")
                                    } else {
                                        onShowSnackbar("No image duplicate groups in current filter")
                                    }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Keep Best Bitrate") },
                            leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, tint = Gold400) },
                            onClick = { showBatchMenu = false; viewModel.selectBestBitrate() }
                        )
                        DropdownMenuItem(
                            text = { Text("Purge Copies (Keep Oldest)") },
                            leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                            onClick = { showBatchMenu = false; viewModel.selectPurgeCopiesOldest() }
                        )
                        DropdownMenuItem(
                            text = { Text("Keep Complete Tags") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, tint = Violet400) },
                            onClick = { showBatchMenu = false; viewModel.selectKeepCompleteTags() }
                        )
                        DropdownMenuItem(
                            text = { Text("Keep Newest") },
                            leadingIcon = { Icon(Icons.Rounded.NewReleases, contentDescription = null) },
                            onClick = { showBatchMenu = false; viewModel.selectKeepNewest() }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text("Select All Duplicates") },
                            leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
                            onClick = { showBatchMenu = false; viewModel.selectAllDuplicates() }
                        )
                        DropdownMenuItem(
                            text = { Text("Deselect All") },
                            leadingIcon = { Icon(Icons.Rounded.Deselect, contentDescription = null) },
                            onClick = { showBatchMenu = false; viewModel.deselectAllDuplicates() }
                        )
                        DropdownMenuItem(
                            text = { Text("Invert Selection") },
                            leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                            onClick = { showBatchMenu = false; viewModel.invertSelection() }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text("Batch Rename & Tags") },
                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, tint = Success) },
                            onClick = { showBatchMenu = false; showBatchRenameDialog = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Batch ID3 Tags") },
                            leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, tint = CatAudio) },
                            onClick = {
                                showBatchMenu = false
                                val audioFiles = uiState.filteredGroups
                                    .filter { it.category == MediaCategory.AUDIO }
                                    .flatMap { g -> g.files.map { it.file } }
                                    .distinctBy { it.path }
                                if (audioFiles.isNotEmpty()) {
                                    batchAudioTargetFiles = audioFiles
                                    showBatchAudioMetadataDialog = true
                                } else {
                                    onShowSnackbar("No audio duplicate entries found in current filter")
                                }
                            }
                        )
                    }
                }
            }
            Box {
                IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    DropdownMenuItem(
                        text = { Text("Most space reclaimable") },
                        onClick = { viewModel.setSort(DupSort.MOST_SPACE); showSortMenu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Most duplicate files") },
                        onClick = { viewModel.setSort(DupSort.MOST_FILES); showSortMenu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("File name (A-Z)") },
                        onClick = { viewModel.setSort(DupSort.NAME); showSortMenu = false }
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
                            onShowSnackbar("Wait for the scan to finish")
                        } else {
                            viewModel.setReviewSheetOpen(true)
                        }
                    },
                    label = "Review & Clean"
                )
            }
        },
        modifier = modifier.safaiKeyboardShortcuts(
            onSelectAll = viewModel::selectAllDuplicates,
            onDeleteSelection = {
                if (uiState.totalSelectedCount > 0 && scanState !is ScanState.Running) {
                    viewModel.setReviewSheetOpen(true)
                }
            },
            onEscape = {
                if (uiState.searchQuery.isNotEmpty()) viewModel.setSearchQuery("")
                else if (uiState.totalSelectedCount > 0) viewModel.deselectAllDuplicates()
            },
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
                illustrationRes = R.drawable.img_empty_clean,
                title = stringResource(R.string.dup_empty_noscan_title),
                message = stringResource(R.string.dup_empty_noscan_message),
                actionLabel = "Scan Now",
                onAction = onNavigateToScan,
                modifier = contentModifier
            )
        } else {
            val haptics = rememberSafaiHaptics()
            var renderLimit by rememberSaveable { mutableIntStateOf(500) }
            var groupByFolder by rememberSaveable { mutableStateOf(false) }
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
                    onShowSnackbar("Wait for the scan to finish")
                } else {
                    groupToConfirmClean = group
                }
            }

            val handleNotDuplicate: (DuplicateGroupUi) -> Unit = { group ->
                viewModel.markNotDuplicate(group) { undoFn ->
                    onShowSnackbarWithAction("Won't show these together again", "Undo") {
                        coroutineScope.launch { undoFn() }
                    }
                }
            }

            val handleIgnoreFolder: (String) -> Unit = { folder ->
                viewModel.ignoreFolder(folder) {
                    onShowSnackbarWithAction("Protected folder ${File(folder).name}", "Undo") {
                        viewModel.undoIgnoreFolder(folder)
                    }
                }
            }

            TwoPaneSplitLayout(
                modifier = contentModifier,
                primaryWeight = 0.42f,
                secondaryWeight = 0.58f,
                primaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.lg)
                    ) {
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
                            onSetGroupByFolder = { groupByFolder = it },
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
                            onApplyRulePreset = { preset ->
                                viewModel.requestRulePresetPreview(preset)
                            },
                            onSelectRecommendedForCertain = viewModel::selectRecommendedForCertain,
                            onOpenReviewSheet = { viewModel.setReviewSheetOpen(true) },
                            onSetGroupSelection = viewModel::setGroupSelection,
                            onSelectAllDuplicates = viewModel::selectAllDuplicates,
                            onDeselectAllDuplicates = viewModel::deselectAllDuplicates,
                            onSelectFormatFilter = viewModel::setFormatFilter,
                            onShowSnackbar = onShowSnackbar
                        )
                    }
                },
                secondaryPane = {
                    if (uiState.filteredGroups.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.SearchOff,
                            illustrationRes = R.drawable.img_empty_clean,
                            title = stringResource(R.string.dup_empty_title),
                            message = "No duplicate files match your filter or search criteria.",
                            actionLabel = "Reset Filters",
                            onAction = viewModel::resetFilters,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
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
                                contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.lg)
                            ) {
                                addDuplicateGroupListItems(
                                    headerPrefix = "dup_wide",
                                    uiState = uiState,
                                    visibleGroups = visibleGroups,
                                    groupedVisible = groupedVisible,
                                    groupedByFolder = groupedByFolder,
                                    groupByFolder = groupByFolder,
                                    showEmptyStateInList = false,
                                    currentlyPlayingPath = currentlyPlayingPath,
                                    auditionProgressMs = auditionProgressMs,
                                    exoPlayer = exoPlayer,
                                    onSetCurrentlyPlayingPath = { currentlyPlayingPath = it },
                                    onToggleKeep = { group, path ->
                                        if (!viewModel.toggleFileKeep(group, path)) {
                                            onShowSnackbar("At least one file must be kept")
                                        }
                                    },
                                    onCompare = onNavigateToCompare,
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
                            FastScrollThumb(
                                listState = dupListState,
                                totalItemsCount = visibleGroups.size + groupedVisible.size,
                                modifier = Modifier.align(Alignment.CenterEnd)
                            )
                        }
                    }
                },
                compactContent = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.lg)
                    ) {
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
                            onSetGroupByFolder = { groupByFolder = it },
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
                            onApplyRulePreset = { preset ->
                                viewModel.requestRulePresetPreview(preset)
                            },
                            onSelectRecommendedForCertain = viewModel::selectRecommendedForCertain,
                            onOpenReviewSheet = { viewModel.setReviewSheetOpen(true) },
                            onSetGroupSelection = viewModel::setGroupSelection,
                            onSelectAllDuplicates = viewModel::selectAllDuplicates,
                            onDeselectAllDuplicates = viewModel::deselectAllDuplicates,
                            onSelectFormatFilter = viewModel::setFormatFilter,
                            onShowSnackbar = onShowSnackbar
                        )
                        addDuplicateGroupListItems(
                            headerPrefix = "dup_compact",
                            uiState = uiState,
                            visibleGroups = visibleGroups,
                            groupedVisible = groupedVisible,
                            groupedByFolder = groupedByFolder,
                            groupByFolder = groupByFolder,
                            showEmptyStateInList = true,
                            currentlyPlayingPath = currentlyPlayingPath,
                            auditionProgressMs = auditionProgressMs,
                            exoPlayer = exoPlayer,
                            onSetCurrentlyPlayingPath = { currentlyPlayingPath = it },
                            onToggleKeep = { group, path ->
                                if (!viewModel.toggleFileKeep(group, path)) {
                                    onShowSnackbar("At least one file must be kept")
                                }
                            },
                            onCompare = onNavigateToCompare,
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
                }
            )
        }
    }

    previewingFile?.let { file ->
        FilePreviewSheet(
            file = file,
            onDismiss = { previewingFile = null },
            onOpen = {
                val res = SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onShare = {
                val res = SafeFileActions.shareFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onRename = { newName -> viewModel.renameFile(file.path, newName, onShowSnackbar) }
        )
    }

    groupToConfirmClean?.let { group ->
        CleanSingleGroupDialog(
            group = group,
            fileKeepOverrides = uiState.fileKeepOverrides,
            onConfirmClean = { target ->
                groupToConfirmClean = null
                if (currentlyPlayingPath != null) {
                    runCatching { exoPlayer.stop() }.onFailure {
                        appContainer.diagnosticsLogger.logWarning(DiagnosticsSubsystem.TRASH, "Audio player stop failed", it.message)
                    }
                    currentlyPlayingPath = null
                }
                viewModel.cleanGroup(target) { batch ->
                    if (batch.failed.isNotEmpty() && batch.succeeded.isEmpty()) {
                        onShowSnackbar("Could not clean: ${batch.failed.first()}")
                    } else {
                        onShowSnackbarWithAction("Moved ${batch.succeeded.size} files to Recycle Bin", "Undo") {
                            viewModel.undoTrash(batch.succeeded.map { it.id })
                        }
                    }
                }
            },
            onDismiss = { groupToConfirmClean = null }
        )
    }

    if (showConfirmDeleteForeverDialog) {
        DeleteForeverConfirmDialog(
            selectedCount = uiState.totalSelectedCount,
            selectedBytes = uiState.totalSelectedBytes,
            onConfirmDeleteForever = {
                showConfirmDeleteForeverDialog = false
                viewModel.setReviewSheetOpen(false)
                if (currentlyPlayingPath != null) {
                    exoPlayer.stop()
                    currentlyPlayingPath = null
                }
                viewModel.cleanAllSelected(permanent = true) { batch ->
                    onShowSnackbar("Permanently deleted ${Formatters.formatBytes(batch.bytes)}")
                }
            },
            onDismiss = { showConfirmDeleteForeverDialog = false }
        )
    }

    if (fileToEditMetadata != null) {
        MetadataEditorDialog(
            mediaFile = fileToEditMetadata!!,
            onSave = { path, title, artist, album ->
                viewModel.updateMetadata(path, title, artist, album) {
                    onShowSnackbar("Updated tags for ${fileToEditMetadata!!.name}")
                }
                fileToEditMetadata = null
            },
            onDismiss = { fileToEditMetadata = null }
        )
    }

    if (uiState.reviewSheetOpen) {
        DuplicatesReviewBottomSheet(
            selectedCount = uiState.totalSelectedCount,
            selectedBytes = uiState.totalSelectedBytes,
            onMoveToRecycleBin = {
                if (currentlyPlayingPath != null) {
                    exoPlayer.stop()
                    currentlyPlayingPath = null
                }
                viewModel.cleanAllSelected(permanent = false) { batch ->
                    onShowSnackbarWithAction("Moved ${batch.succeeded.size} files to Recycle Bin", "Undo") {
                        viewModel.undoTrash(batch.succeeded.map { it.id })
                    }
                }
            },
            onRequestDeleteForever = { showConfirmDeleteForeverDialog = true },
            onDismiss = { viewModel.setReviewSheetOpen(false) }
        )
    }

    if (showBatchRenameDialog) {
        val filesToBatch = uiState.filteredGroups.flatMap { g -> g.files.map { it.file } }.distinctBy { it.path }
        BatchMetadataAndRenameDialog(
            files = filesToBatch,
            onApplyRenames = { renames ->
                coroutineScope.launch {
                    val container = (context.applicationContext as SafaiApp).container
                    var renamedCount = 0
                    renames.forEach { (oldPath, newName) ->
                        if (File(oldPath).name != newName && container.fileRepository.renameFile(oldPath, newName)) {
                            renamedCount++
                        }
                    }
                    onShowSnackbar("Successfully renamed $renamedCount file(s)")
                }
            },
            onApplyMetadata = { paths, artist, album ->
                coroutineScope.launch {
                    val container = (context.applicationContext as SafaiApp).container
                    container.fileRepository.batchUpdateMetadata(paths, artist, album)
                    onShowSnackbar("Updated tags for ${paths.size} file(s)")
                }
            },
            onDismiss = { showBatchRenameDialog = false }
        )
    }

    if (showBatchAudioMetadataDialog && batchAudioTargetFiles.isNotEmpty()) {
        BatchAudioMetadataEditorDialog(
            selectedFiles = batchAudioTargetFiles,
            onSaveBatch = { updates ->
                viewModel.updateBatchFullAudioMetadata(updates) {
                    onShowSnackbar("Saved ID3 tags (Title, Artist, Album, Year) for ${updates.size} audio file(s)")
                }
                showBatchAudioMetadataDialog = false
            },
            onDismiss = { showBatchAudioMetadataDialog = false },
            onAiSuggestTags = { files -> appContainer.geminiAdvisorService.suggestAudioTagsBatch(files) },
            cloudAiEnabled = settings.cloudAiEnabled,
            onAllowCloudAi = {
                appContainer.settingsRepository.update { s ->
                    s.copy(cloudAiEnabled = true, cloudAiConsentGrantedAtMs = System.currentTimeMillis())
                }
            }
        )
    }

    pendingAiGroupForConsent?.let { consentGroup ->
        CloudAiConsentDialog(
            featureTitle = "AI Pick Best Shot",
            sharedDataSummary = "Sends up to 5 downscaled candidate photo thumbnails (max 768px) and filenames from this group to Gemini to recommend the sharpest frame.",
            onAllowAndContinue = {
                pendingAiGroupForConsent = null
                coroutineScope.launch {
                    appContainer.settingsRepository.update { s ->
                        s.copy(cloudAiEnabled = true, cloudAiConsentGrantedAtMs = System.currentTimeMillis())
                    }
                    viewModel.aiPickBestForGroup(consentGroup, appContainer.geminiAdvisorService) { msg -> onShowSnackbar(msg) }
                }
            },
            onDismiss = { pendingAiGroupForConsent = null }
        )
    }

    pendingPresetPreview?.let { preview ->
        RulePresetPreviewDialog(
            preview = preview,
            onConfirm = {
                viewModel.confirmRulePresetPreview()
                onShowSnackbar("Applied '${preview.preset.label}' keeper rule")
            },
            onDismiss = viewModel::dismissRulePresetPreview
        )
    }
}
