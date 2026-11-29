package com.example.ui.duplicates

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.core.Formatters
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
                diagnostics = c.diagnosticsLogger
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val scanState by com.example.data.scan.ScanStateHolder.state.collectAsStateWithLifecycle()
    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(
        initialValue = com.example.data.settings.AppSettings()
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

    // Quick audition ExoPlayer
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
                    IconButton(
                        onClick = { showBatchMenu = true },
                        modifier = Modifier.size(48.dp)
                    ) {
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
                            onClick = {
                                showBatchMenu = false
                                viewModel.selectBestBitrate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Purge Copies (Keep Oldest)") },
                            leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                            onClick = {
                                showBatchMenu = false
                                viewModel.selectPurgeCopiesOldest()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Keep Complete Tags") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, tint = Violet400) },
                            onClick = {
                                showBatchMenu = false
                                viewModel.selectKeepCompleteTags()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Keep Newest") },
                            leadingIcon = { Icon(Icons.Rounded.NewReleases, contentDescription = null) },
                            onClick = {
                                showBatchMenu = false
                                viewModel.selectKeepNewest()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text("Select All Duplicates") },
                            leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
                            onClick = {
                                showBatchMenu = false
                                viewModel.selectAllDuplicates()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Deselect All") },
                            leadingIcon = { Icon(Icons.Rounded.Deselect, contentDescription = null) },
                            onClick = {
                                showBatchMenu = false
                                viewModel.deselectAllDuplicates()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Invert Selection") },
                            leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                            onClick = {
                                showBatchMenu = false
                                viewModel.invertSelection()
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text("Batch Rename & Tags") },
                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, tint = Success) },
                            onClick = {
                                showBatchMenu = false
                                showBatchRenameDialog = true
                            }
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
                IconButton(
                    onClick = { showSortMenu = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    DropdownMenuItem(
                        text = { Text("Most space reclaimable") },
                        onClick = {
                            viewModel.setSort(DupSort.MOST_SPACE)
                            showSortMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Most duplicate files") },
                        onClick = {
                            viewModel.setSort(DupSort.MOST_FILES)
                            showSortMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("File name (A-Z)") },
                        onClick = {
                            viewModel.setSort(DupSort.NAME)
                            showSortMenu = false
                        }
                    )
                }
            }
        },
        error = errorState,
        onRetryError = { viewModel.clearError() },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        bottomBar = {
            if (uiState.totalSelectedCount > 0) {
                SelectionBottomBar(
                    count = uiState.totalSelectedCount,
                    size = uiState.totalSelectedBytes,
                    onClear = { viewModel.deselectAllDuplicates() },
                    onDelete = {
                        if (scanState is com.example.data.scan.ScanState.Running) {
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
            onSelectAll = { viewModel.selectAllDuplicates() },
            onDeleteSelection = {
                if (uiState.totalSelectedCount > 0 && scanState !is com.example.data.scan.ScanState.Running) {
                    viewModel.setReviewSheetOpen(true)
                }
            },
            onEscape = {
                if (uiState.searchQuery.isNotEmpty()) {
                    viewModel.setSearchQuery("")
                } else if (uiState.totalSelectedCount > 0) {
                    viewModel.deselectAllDuplicates()
                }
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
            var renderLimit by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(500) }
            var groupByFolder by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            val visibleGroups = remember(uiState.filteredGroups, renderLimit) {
                uiState.filteredGroups.take(renderLimit)
            }
            val groupedVisible = remember(visibleGroups) {
                visibleGroups.groupBy { it.category }
            }
            val groupedByFolder = remember(visibleGroups) {
                visibleGroups.groupBy { g ->
                    val folderPath = g.files.firstOrNull { !it.recommendedKeep }?.file?.folder
                        ?: g.files.firstOrNull()?.file?.folder
                        ?: "Storage"
                    java.io.File(folderPath).name.ifBlank { folderPath }
                }
            }
            val groupsById = remember(visibleGroups) {
                visibleGroups.associateBy { it.id.toString() }
            }
            val orderedVisibleGroupIds = remember(groupByFolder, groupedVisible, groupedByFolder) {
                if (groupByFolder) {
                    groupedByFolder.values.flatten().map { it.id.toString() }
                } else {
                    groupedVisible.values.flatten().map { it.id.toString() }
                }
            }
            val catOptions = remember(uiState.allGroups, uiState.selectedCategory) {
                buildList<QuickFilterOption<MediaCategory?>> {
                    add(QuickFilterOption(null, "All", uiState.allGroups.size))
                    MediaCategory.entries.filter { it != MediaCategory.OTHER }.forEach { cat ->
                        val count = uiState.allGroups.count { it.category == cat }
                        if (count > 0 || uiState.selectedCategory == cat) {
                            val label = cat.name.lowercase().replaceFirstChar { it.uppercase() }
                            add(QuickFilterOption(cat, label, count))
                        }
                    }
                }
            }
            val hasFilters = uiState.selectedCategory != null ||
                uiState.searchQuery.isNotEmpty() ||
                !uiState.selectedFormatFilter.isNullOrBlank() ||
                uiState.confidenceFilter.size < 3
            val presetOptions = remember {
                com.example.data.settings.DuplicateRulePreset.entries.map { preset ->
                    QuickFilterOption(preset, preset.label)
                }
            }

            @Composable
            fun ControlsAndSummaryColumn(scrollable: Boolean, mod: Modifier = Modifier) {
                LazyColumn(
                    modifier = mod.padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.lg)
                ) {
                    if (com.example.core.StorageAccess.isPartialMediaAccess(context)) {
                        item {
                            PermissionCard(
                                title = "Partial Photo Access (Selected Only)",
                                text = "Safai can only see the photos you selected. Allow all photos to find every duplicate.",
                                buttonLabel = "App Settings",
                                onClick = {
                                    val res = com.example.core.SafeFileActions.openSystemIntent(
                                        context = context,
                                        primaryIntent = com.example.core.StorageAccess.appDetailsIntent(context),
                                        diagnostics = appContainer.diagnosticsLogger,
                                        errorMessage = "Could not open app settings"
                                    )
                                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                                }
                            )
                        }
                    }

                    if (scanState is com.example.data.scan.ScanState.Running) {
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
                                        text = "Storage scan in progress… Please wait before cleaning.",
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
                            onValueChange = { viewModel.setSearchQuery(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isSearchFocused = it.isFocused },
                            placeholder = { Text(stringResource(R.string.dup_search_hint)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    }

                    item {
                        SmartTipBanner(
                            visible = "tip_duplicates_longpress" !in settings.dismissedTips,
                            title = "Quick Tip · Inspect & Protect",
                            message = "Long-press any file row to open it externally, edit ID3 tags, or view full path details. Tap KEEP/REMOVE to toggle.",
                            onDismiss = {
                                coroutineScope.launch {
                                    appContainer.settingsRepository.update {
                                        it.copy(dismissedTips = it.dismissedTips + "tip_duplicates_longpress")
                                    }
                                }
                            }
                        )
                    }

                    item {
                        UnifiedFilterBar(
                            options = catOptions,
                            selectedId = uiState.selectedCategory,
                            onSelect = { viewModel.setCategory(it) },
                            showReset = hasFilters,
                            onReset = { viewModel.resetFilters() }
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("Certain" to Success, "Likely" to Warning, "Review" to Danger).forEach { (conf, color) ->
                                    val selected = conf in uiState.confidenceFilter
                                    Surface(
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { viewModel.toggleConfidence(conf) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) color.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(1.dp, if (selected) color else MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                            Text(
                                                text = conf,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                                if (uiState.protectedFolders.isNotEmpty()) {
                                    SafetyBadgeChip(
                                        text = "${uiState.protectedFolders.size} protected",
                                        icon = Icons.Rounded.VerifiedUser,
                                        tint = Success
                                    )
                                }
                            }
                            UnifiedFilterBar(
                                options = presetOptions,
                                selectedId = uiState.activeRulePreset,
                                onSelect = { preset ->
                                    viewModel.applyRulePreset(preset)
                                    onShowSnackbar("Applied '${preset.label}' keeper rule")
                                },
                                showReset = uiState.activeRulePreset != com.example.data.settings.DuplicateRulePreset.BALANCED,
                                onReset = {
                                    viewModel.applyRulePreset(com.example.data.settings.DuplicateRulePreset.BALANCED)
                                }
                            )
                        }
                    }

                    if (uiState.filteredGroups.isNotEmpty()) {
                        item {
                            SafaiCard(tonal = true) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = "${uiState.filteredGroups.size} Duplicate Sets Found",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Selected: ${uiState.totalSelectedCount} files (${Formatters.formatBytes(uiState.totalSelectedBytes)})",
                                            style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                        TextButton(onClick = { viewModel.selectRecommendedForCertain() }) {
                                            Text("Auto Pick", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Button(
                                            onClick = { viewModel.setReviewSheetOpen(true) },
                                            shape = RoundedCornerShape(12.dp),
                                            enabled = uiState.totalSelectedCount > 0,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Review", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(Spacing.xs))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = !groupByFolder,
                                        onClick = { groupByFolder = false },
                                        label = { Text("By Category", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                        colors = safaiFilterChipColors(),
                                        border = safaiFilterChipBorder(!groupByFolder),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("dup_group_category_chip")
                                    )
                                    FilterChip(
                                        selected = groupByFolder,
                                        onClick = { groupByFolder = true },
                                        label = { Text("By Folder", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                        colors = safaiFilterChipColors(),
                                        border = safaiFilterChipBorder(groupByFolder),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("dup_group_folder_chip")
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
                                                groupsById[id]?.let { g -> viewModel.setGroupSelection(g, true) }
                                            }
                                        }
                                    },
                                    onSelectAll = { viewModel.selectAllDuplicates() },
                                    onClear = { viewModel.deselectAllDuplicates() }
                                )
                            }
                        }
                    }

                    if ((uiState.selectedCategory == null || uiState.selectedCategory == MediaCategory.AUDIO) && uiState.allAudioFiles.isNotEmpty()) {
                        item {
                            StorageBreakdownChart(
                                allFiles = uiState.allAudioFiles,
                                duplicateGroups = uiState.allGroups,
                                onSelectFormatFilter = { fmt -> viewModel.setFormatFilter(fmt) }
                            )
                        }
                    }

                    if (scrollable) {
                        if (uiState.filteredGroups.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = Icons.Rounded.SearchOff,
                                    illustrationRes = R.drawable.img_empty_clean,
                                    title = stringResource(R.string.dup_empty_title),
                                    message = "No duplicate files match your filter or search criteria.",
                                    actionLabel = "Reset Filters",
                                    onAction = { viewModel.resetFilters() },
                                    modifier = Modifier.padding(vertical = Spacing.lg)
                                )
                            }
                        }
                        if (groupByFolder) {
                            groupedByFolder.forEach { (folderTitle, folderGroups) ->
                                val selectedInFolder = folderGroups.count { g ->
                                    g.files.any { !(uiState.fileKeepOverrides[it.file.path] ?: it.recommendedKeep) }
                                }
                                stickyHeader(key = "dup_folder_hdr_$folderTitle") {
                                    StickyFolderHeader(
                                        folderTitle = folderTitle,
                                        itemCount = folderGroups.size,
                                        totalBytes = folderGroups.sumOf { it.reclaimableBytes },
                                        selectedCount = selectedInFolder,
                                        onToggleSelectFolder = {
                                            val selectAll = selectedInFolder < folderGroups.size
                                            viewModel.setFolderGroupSelection(folderGroups, selectAll)
                                        }
                                    )
                                }
                                items(items = folderGroups, key = { it.id }) { group ->
                                    DuplicateGroupCard(
                                        group = group,
                                        fileKeepOverrides = uiState.fileKeepOverrides,
                                        onToggleKeep = { path ->
                                            val success = viewModel.toggleFileKeep(group, path)
                                            if (!success) onShowSnackbar("At least one file must be kept")
                                        },
                                        onCompare = { onNavigateToCompare(group.id) },
                                        onNotDuplicate = {
                                            viewModel.markNotDuplicate(group) { undoFn ->
                                                onShowSnackbarWithAction("Won't show these together again", "Undo") {
                                                    coroutineScope.launch { undoFn() }
                                                }
                                            }
                                        },
                                        onCleanGroup = {
                                            if (scanState is com.example.data.scan.ScanState.Running) {
                                                onShowSnackbar("Wait for the scan to finish")
                                            } else {
                                                groupToConfirmClean = group
                                            }
                                        },
                                        onSelectStrategy = { strategy -> viewModel.applyGroupStrategy(group, strategy) },
                                        onEditTags = { file -> fileToEditMetadata = file },
                                        onBatchEditTags = { files ->
                                            batchAudioTargetFiles = files
                                            showBatchAudioMetadataDialog = true
                                        },
                                        currentlyPlayingPath = currentlyPlayingPath,
                                        onTogglePlayAudio = { audioFile ->
                                            if (currentlyPlayingPath == audioFile.path) {
                                                exoPlayer.stop()
                                                currentlyPlayingPath = null
                                            } else {
                                                currentlyPlayingPath = audioFile.path
                                                val uri = if (audioFile.uri != null) Uri.parse(audioFile.uri) else Uri.fromFile(java.io.File(audioFile.path))
                                                exoPlayer.setMediaItem(MediaItem.fromUri(uri))
                                                exoPlayer.prepare()
                                                exoPlayer.playWhenReady = true
                                            }
                                        },
                                        playingProgressMs = auditionProgressMs,
                                        onInspectFile = { file -> previewingFile = file },
                                        onShowMessage = onShowSnackbar,
                                        onIgnoreFolder = { folder ->
                                            viewModel.ignoreFolder(folder) {
                                                onShowSnackbarWithAction(
                                                    "Protected folder ${java.io.File(folder).name}",
                                                    "Undo"
                                                ) { viewModel.undoIgnoreFolder(folder) }
                                            }
                                        },
                                        isAiPicking = uiState.aiAnalyzingGroupId == group.id,
                                        aiRationale = uiState.aiGroupRationale[group.id],
                                        onAiPickBest = {
                                            viewModel.aiPickBestForGroup(group, appContainer.geminiAdvisorService) { msg ->
                                                onShowSnackbar(msg)
                                            }
                                        }
                                    )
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
                                stickyHeader(key = "dup_hdr_${category.name}") {
                                    SafaiStickyHeader(
                                        title = catTitle,
                                        count = catGroups.size
                                    )
                                }
                                items(items = catGroups, key = { it.id }) { group ->
                                DuplicateGroupCard(
                                    group = group,
                                    fileKeepOverrides = uiState.fileKeepOverrides,
                                    onToggleKeep = { path ->
                                        val success = viewModel.toggleFileKeep(group, path)
                                        if (!success) onShowSnackbar("At least one file must be kept")
                                    },
                                    onCompare = { onNavigateToCompare(group.id) },
                                    onNotDuplicate = {
                                        viewModel.markNotDuplicate(group) { undoFn ->
                                            onShowSnackbarWithAction("Won't show these together again", "Undo") {
                                                coroutineScope.launch { undoFn() }
                                            }
                                        }
                                    },
                                    onCleanGroup = {
                                        if (scanState is com.example.data.scan.ScanState.Running) {
                                            onShowSnackbar("Wait for the scan to finish")
                                        } else {
                                            groupToConfirmClean = group
                                        }
                                    },
                                    onSelectStrategy = { strategy -> viewModel.applyGroupStrategy(group, strategy) },
                                    onEditTags = { file -> fileToEditMetadata = file },
                                    onBatchEditTags = { files ->
                                        batchAudioTargetFiles = files
                                        showBatchAudioMetadataDialog = true
                                    },
                                    currentlyPlayingPath = currentlyPlayingPath,
                                    onTogglePlayAudio = { audioFile ->
                                        if (currentlyPlayingPath == audioFile.path) {
                                            exoPlayer.stop()
                                            currentlyPlayingPath = null
                                        } else {
                                            currentlyPlayingPath = audioFile.path
                                            val uri = if (audioFile.uri != null) Uri.parse(audioFile.uri) else Uri.fromFile(java.io.File(audioFile.path))
                                            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
                                            exoPlayer.prepare()
                                            exoPlayer.playWhenReady = true
                                        }
                                    },
                                    playingProgressMs = auditionProgressMs,
                                    onInspectFile = { file -> previewingFile = file },
                                    onShowMessage = onShowSnackbar,
                                    onIgnoreFolder = { folder ->
                                        viewModel.ignoreFolder(folder) {
                                            onShowSnackbarWithAction(
                                                "Protected folder ${java.io.File(folder).name}",
                                                "Undo"
                                            ) { viewModel.undoIgnoreFolder(folder) }
                                        }
                                    },
                                    isAiPicking = uiState.aiAnalyzingGroupId == group.id,
                                    aiRationale = uiState.aiGroupRationale[group.id],
                                    onAiPickBest = {
                                        viewModel.aiPickBestForGroup(group, appContainer.geminiAdvisorService) { msg ->
                                            onShowSnackbar(msg)
                                        }
                                    }
                                )
                            }
                        }
                        }
                        if (uiState.filteredGroups.size > visibleGroups.size) {
                            item {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { renderLimit += 500 },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Box(modifier = Modifier.padding(Spacing.md), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Show more (${uiState.filteredGroups.size - visibleGroups.size} remaining)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            TwoPaneSplitLayout(
                modifier = contentModifier,
                primaryWeight = 0.42f,
                secondaryWeight = 0.58f,
                primaryPane = {
                    ControlsAndSummaryColumn(scrollable = false, mod = Modifier.fillMaxSize())
                },
                secondaryPane = {
                    if (uiState.filteredGroups.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.SearchOff,
                            illustrationRes = R.drawable.img_empty_clean,
                            title = stringResource(R.string.dup_empty_title),
                            message = "No duplicate files match your filter or search criteria.",
                            actionLabel = "Reset Filters",
                            onAction = { viewModel.resetFilters() },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val dupListState = rememberLazyListState()
                        val wideIndexKeys = remember(groupByFolder, groupedVisible, groupedByFolder) {
                            buildList<String?> {
                                val sections = if (groupByFolder) groupedByFolder.values else groupedVisible.values
                                sections.forEach { sectionGroups ->
                                    add(null) // stickyHeader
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
                                if (groupByFolder) {
                                    groupedByFolder.forEach { (folderTitle, folderGroups) ->
                                        val selectedInFolder = folderGroups.count { g ->
                                            g.files.any { !(uiState.fileKeepOverrides[it.file.path] ?: it.recommendedKeep) }
                                        }
                                        stickyHeader(key = "dup_hdr_wide_folder_$folderTitle") {
                                            StickyFolderHeader(
                                                folderTitle = folderTitle,
                                                itemCount = folderGroups.size,
                                                totalBytes = folderGroups.sumOf { it.reclaimableBytes },
                                                selectedCount = selectedInFolder,
                                                onToggleSelectFolder = {
                                                    val selectAll = selectedInFolder < folderGroups.size
                                                    viewModel.setFolderGroupSelection(folderGroups, selectAll)
                                                }
                                            )
                                        }
                                        items(items = folderGroups, key = { it.id }) { group ->
                                            DuplicateGroupCard(
                                                group = group,
                                                fileKeepOverrides = uiState.fileKeepOverrides,
                                                onToggleKeep = { path ->
                                                    val success = viewModel.toggleFileKeep(group, path)
                                                    if (!success) onShowSnackbar("At least one file must be kept")
                                                },
                                                onCompare = { onNavigateToCompare(group.id) },
                                                onNotDuplicate = {
                                                    viewModel.markNotDuplicate(group) { undoFn ->
                                                        onShowSnackbarWithAction("Won't show these together again", "Undo") {
                                                            coroutineScope.launch { undoFn() }
                                                        }
                                                    }
                                                },
                                                onCleanGroup = {
                                                    if (scanState is com.example.data.scan.ScanState.Running) {
                                                        onShowSnackbar("Wait for the scan to finish")
                                                    } else {
                                                        groupToConfirmClean = group
                                                    }
                                                },
                                                onSelectStrategy = { strategy -> viewModel.applyGroupStrategy(group, strategy) },
                                                onEditTags = { file -> fileToEditMetadata = file },
                                                onBatchEditTags = { files ->
                                                    batchAudioTargetFiles = files
                                                    showBatchAudioMetadataDialog = true
                                                },
                                                currentlyPlayingPath = currentlyPlayingPath,
                                                onTogglePlayAudio = { audioFile ->
                                                    if (currentlyPlayingPath == audioFile.path) {
                                                        exoPlayer.stop()
                                                        currentlyPlayingPath = null
                                                    } else {
                                                        currentlyPlayingPath = audioFile.path
                                                        val uri = if (audioFile.uri != null) Uri.parse(audioFile.uri) else Uri.fromFile(java.io.File(audioFile.path))
                                                        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
                                                        exoPlayer.prepare()
                                                        exoPlayer.playWhenReady = true
                                                    }
                                                },
                                                playingProgressMs = auditionProgressMs,
                                                onInspectFile = { file -> previewingFile = file },
                                                onShowMessage = onShowSnackbar,
                                                onIgnoreFolder = { folder ->
                                                    viewModel.ignoreFolder(folder) {
                                                        onShowSnackbarWithAction(
                                                            "Protected folder ${java.io.File(folder).name}",
                                                            "Undo"
                                                        ) { viewModel.undoIgnoreFolder(folder) }
                                                    }
                                                },
                                                isAiPicking = uiState.aiAnalyzingGroupId == group.id,
                                                aiRationale = uiState.aiGroupRationale[group.id],
                                                onAiPickBest = {
                                                    viewModel.aiPickBestForGroup(group, appContainer.geminiAdvisorService) { msg ->
                                                        onShowSnackbar(msg)
                                                    }
                                                }
                                            )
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
                                        stickyHeader(key = "dup_hdr_wide_${category.name}") {
                                            SafaiStickyHeader(
                                                title = catTitle,
                                                count = catGroups.size
                                            )
                                        }
                                        items(items = catGroups, key = { it.id }) { group ->
                                            DuplicateGroupCard(
                                                group = group,
                                                fileKeepOverrides = uiState.fileKeepOverrides,
                                                onToggleKeep = { path ->
                                                    val success = viewModel.toggleFileKeep(group, path)
                                                    if (!success) onShowSnackbar("At least one file must be kept")
                                                },
                                                onCompare = { onNavigateToCompare(group.id) },
                                                onNotDuplicate = {
                                                    viewModel.markNotDuplicate(group) { undoFn ->
                                                        onShowSnackbarWithAction("Won't show these together again", "Undo") {
                                                            coroutineScope.launch { undoFn() }
                                                        }
                                                    }
                                                },
                                                onCleanGroup = {
                                                    if (scanState is com.example.data.scan.ScanState.Running) {
                                                        onShowSnackbar("Wait for the scan to finish")
                                                    } else {
                                                        groupToConfirmClean = group
                                                    }
                                                },
                                                onSelectStrategy = { strategy -> viewModel.applyGroupStrategy(group, strategy) },
                                                onEditTags = { file -> fileToEditMetadata = file },
                                                onBatchEditTags = { files ->
                                                    batchAudioTargetFiles = files
                                                    showBatchAudioMetadataDialog = true
                                                },
                                                currentlyPlayingPath = currentlyPlayingPath,
                                                onTogglePlayAudio = { audioFile ->
                                                    if (currentlyPlayingPath == audioFile.path) {
                                                        exoPlayer.stop()
                                                        currentlyPlayingPath = null
                                                    } else {
                                                        currentlyPlayingPath = audioFile.path
                                                        val uri = if (audioFile.uri != null) Uri.parse(audioFile.uri) else Uri.fromFile(java.io.File(audioFile.path))
                                                        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
                                                        exoPlayer.prepare()
                                                        exoPlayer.playWhenReady = true
                                                    }
                                                },
                                                playingProgressMs = auditionProgressMs,
                                                onInspectFile = { file -> previewingFile = file },
                                                onShowMessage = onShowSnackbar,
                                                onIgnoreFolder = { folder ->
                                                    viewModel.ignoreFolder(folder) {
                                                        onShowSnackbarWithAction(
                                                            "Protected folder ${java.io.File(folder).name}",
                                                            "Undo"
                                                        ) { viewModel.undoIgnoreFolder(folder) }
                                                    }
                                                },
                                                isAiPicking = uiState.aiAnalyzingGroupId == group.id,
                                                aiRationale = uiState.aiGroupRationale[group.id],
                                                onAiPickBest = {
                                                    viewModel.aiPickBestForGroup(group, appContainer.geminiAdvisorService) { msg ->
                                                        onShowSnackbar(msg)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                                if (uiState.filteredGroups.size > visibleGroups.size) {
                                    item {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().clickable { renderLimit += 500 },
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Box(modifier = Modifier.padding(Spacing.md), contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "Show more (${uiState.filteredGroups.size - visibleGroups.size} remaining)",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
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
                    ControlsAndSummaryColumn(scrollable = true, mod = Modifier.fillMaxSize())
                }
            )
        }
    }

    previewingFile?.let { file ->
        FilePreviewSheet(
            file = file,
            onDismiss = { previewingFile = null },
            onOpen = {
                val res = com.example.core.SafeFileActions.openFile(context, java.io.File(file.path), file.mime, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onShare = {
                val res = com.example.core.SafeFileActions.shareFile(context, java.io.File(file.path), file.mime, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onRename = { newName ->
                viewModel.renameFile(file.path, newName, onShowSnackbar)
            }
        )
    }

    // Confirmation Dialog before cleaning a single group
    if (groupToConfirmClean != null) {
        val group = groupToConfirmClean!!
        val overrides = uiState.fileKeepOverrides
        var filesToRemove = group.files.filter { !(overrides[it.file.path] ?: it.recommendedKeep) }
        if (filesToRemove.isEmpty() && group.files.size > 1) {
            val keeper = group.files.firstOrNull { it.recommendedKeep } ?: group.files.first()
            filesToRemove = group.files.filter { it.file.path != keeper.file.path }
        }
        val toRemoveBytes = filesToRemove.sumOf { it.file.sizeBytes }

        AlertDialog(
            onDismissRequest = { groupToConfirmClean = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Danger) },
            title = { Text("Clean Duplicate Group?") },
            text = {
                Text(
                    "You are about to remove ${filesToRemove.size} duplicate copies (${Formatters.formatBytes(toRemoveBytes)}) from \"${group.files.firstOrNull()?.file?.name}\".\n\n" +
                    "At least one original file will be safely kept. Redundant copies will be moved to your Recycle Bin."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = group
                        groupToConfirmClean = null
                        if (currentlyPlayingPath != null) {
                            runCatching { exoPlayer.stop() }.onFailure {
                                appContainer.diagnosticsLogger.logWarning(com.example.core.DiagnosticsSubsystem.TRASH, "Audio player stop failed", it.message)
                            }
                            currentlyPlayingPath = null
                        }
                        viewModel.cleanGroup(target) { batch ->
                            if (batch.failed.isNotEmpty() && batch.succeeded.isEmpty()) {
                                onShowSnackbar("Could not clean: ${batch.failed.first()}")
                            } else {
                                onShowSnackbarWithAction(
                                    "Moved ${batch.succeeded.size} files to Recycle Bin",
                                    "Undo"
                                ) {
                                    viewModel.undoTrash(batch.succeeded.map { it.id })
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Clean Group")
                }
            },
            dismissButton = {
                TextButton(onClick = { groupToConfirmClean = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showConfirmDeleteForeverDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDeleteForeverDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Danger) },
            title = { Text("Delete Files Permanently?") },
            text = {
                Text(
                    "You are about to permanently delete ${uiState.totalSelectedCount} file(s) (${Formatters.formatBytes(uiState.totalSelectedBytes)}).\n\n" +
                    "These files will not be moved to the Recycle Bin and cannot be recovered. Are you sure you want to proceed?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDeleteForeverDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Metadata Tag Editor Dialog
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

    // Review Modal Bottom Sheet
    if (uiState.reviewSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setReviewSheetOpen(false) },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.lg)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Text(
                    text = "Review Clean Selection",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SafetyBadgeChip(text = "Safe auto-selection · Originals preserved")
                Text(
                    text = "You are about to remove ${uiState.totalSelectedCount} duplicate copies (${Formatters.formatBytes(uiState.totalSelectedBytes)}). Every duplicate set will keep at least one original copy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(
                            text = "Safe Deletion Options",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "• Move to Recycle Bin: safe for 30 days with instant 1-tap restore.\n• Delete permanently: removes files immediately to free hardware storage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    PrimaryButton(
                        text = "To Recycle Bin",
                        onClick = {
                            if (currentlyPlayingPath != null) {
                                exoPlayer.stop()
                                currentlyPlayingPath = null
                            }
                            viewModel.cleanAllSelected(permanent = false) { batch ->
                                onShowSnackbarWithAction(
                                    "Moved ${batch.succeeded.size} files to Recycle Bin",
                                    "Undo"
                                ) {
                                    viewModel.undoTrash(batch.succeeded.map { it.id })
                                }
                            }
                        },
                        icon = Icons.Rounded.DeleteOutline,
                        modifier = Modifier.weight(1f)
                    )

                    DangerButton(
                        text = "Delete Forever",
                        onClick = {
                            showConfirmDeleteForeverDialog = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showBatchRenameDialog) {
        val filesToBatch = uiState.filteredGroups.flatMap { g -> g.files.map { it.file } }.distinctBy { it.path }
        BatchMetadataAndRenameDialog(
            files = filesToBatch,
            onApplyRenames = { renames ->
                coroutineScope.launch {
                    val appContainer = (context.applicationContext as com.example.SafaiApp).container
                    var renamedCount = 0
                    renames.forEach { (oldPath, newName) ->
                        val oldFile = java.io.File(oldPath)
                        if (oldFile.name != newName) {
                            val ok = appContainer.fileRepository.renameFile(oldPath, newName)
                            if (ok) renamedCount++
                        }
                    }
                    onShowSnackbar("Successfully renamed $renamedCount file(s)")
                }
            },
            onApplyMetadata = { paths, artist, album ->
                coroutineScope.launch {
                    val appContainer = (context.applicationContext as com.example.SafaiApp).container
                    appContainer.fileRepository.batchUpdateMetadata(paths, artist, album)
                    onShowSnackbar("Updated tags for ${paths.size} file(s)")
                }
            },
            onDismiss = { showBatchRenameDialog = false }
        )
    }

    // Batch ID3 Audio Metadata Editor Dialog (Title, Artist, Album, Year)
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
            onAiSuggestTags = { files -> appContainer.geminiAdvisorService.suggestAudioTagsBatch(files) }
        )
    }
}
