package com.example.ui.storage

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.FolderAccessStatus
import com.example.core.Formatters
import com.example.core.NaturalFileQueryParser
import com.example.core.PersistedSafGrant
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.core.StorageVolumeSnapshot
import com.example.core.StorageVolumeStats
import com.example.data.settings.AppSettings
import com.example.data.settings.FolderColorTag
import com.example.data.settings.PinnedFolder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewAgenda
import com.example.data.storage.StorageNode
import com.example.data.storage.listing
import com.example.di.AppContainer
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun StorageExplorerTabContent(
    context: Context,
    appContainer: AppContainer,
    coroutineScope: CoroutineScope,
    uiState: StorageUiState,
    safGrants: List<PersistedSafGrant>,
    previewingFile: MediaFile?,
    onSetPreviewingFile: (MediaFile?) -> Unit,
    onRequestAnalyze: () -> Unit,
    onLaunchSafPicker: () -> Unit,
    onNavigateTo: (String) -> Unit,
    onNavigateToBreadcrumb: (String) -> Unit,
    onToggleNodeSelection: (String) -> Unit,
    onSetNodeSelected: (String, Boolean) -> Unit,
    onRenameNode: (String, String, (String) -> Unit) -> Unit,
    onMoveNodeToTrash: (String, (StorageTrashSummary) -> Unit) -> Unit,
    onUndoTrash: (List<Long>, (Int) -> Unit) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    pinnedFolders: List<PinnedFolder> = emptyList(),
    onTogglePinFolder: (String, String, Long) -> Unit = { _, _, _ -> },
    onUpdatePinnedFolderColor: (String, Long) -> Unit = { _, _ -> }
) {
    val haptics = rememberSafaiHaptics()
    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val gridColumns = LocalExplorerGridColumns.current.coerceIn(2, 4)
    var useGridView by remember(gridColumns) { mutableStateOf(settings.explorerGridColumns != 3) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedQuickFilter by remember { mutableStateOf(ExplorerQuickFilter.ALL) }
    var colorPickerFolder by remember { mutableStateOf<PinnedFolder?>(null) }

    if (uiState.isAnalyzing) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(Spacing.lg))
            Text(
                text = stringResource(R.string.w22_analyzing_storage_directory_cf211),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = "${Formatters.formatCount(uiState.analyzedFilesCount)} files indexed",
                style = MonoMetricStyle.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = uiState.currentAnalyzingDir,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else if (uiState.index == null) {
        EmptyState(
            icon = Icons.Rounded.PieChart,
            title = "Analyze Your Storage",
            message = "Inspect folder-by-folder usage like a disk-usage explorer to find space hogs.",
            actionLabel = "Analyze Storage",
            onAction = onRequestAnalyze,
            modifier = modifier.fillMaxSize()
        )
    } else {
        val index = uiState.index
        val volume by produceState(initialValue = StorageVolumeSnapshot(0L, 0L), key1 = uiState.currentPath) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                StorageVolumeStats.readExternalOrFallback(fallbackDir = context.filesDir)
            }
        }
        val totalBytes = volume.totalBytes
        val freeBytes = volume.freeBytes
        val rawNodes = index.listing(uiState.currentPath, uiState.sort)
        val parsedQuery = remember(searchQuery) { NaturalFileQueryParser.parse(searchQuery) }
        val nodes = remember(rawNodes, parsedQuery, selectedQuickFilter, settings.explorerShowHidden) {
            filterExplorerNodes(
                rawNodes = rawNodes,
                showHidden = settings.explorerShowHidden,
                filter = selectedQuickFilter,
                matchesSearch = { n ->
                    parsedQuery.isEmpty || parsedQuery.matches(
                        name = n.name,
                        path = n.path,
                        sizeBytes = n.bytes,
                        modifiedMs = n.modifiedMs
                    )
                }
            )
        }
        val currentFolderPin = pinnedFolders.firstOrNull { it.path == uiState.currentPath }
        val currentFolderLabel = if (uiState.currentPath in index.roots) "Internal" else uiState.currentPath.substringAfterLast('/').ifBlank { "Folder" }

        val internalSummaryCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.w22_internal_storage_a9b66),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${Formatters.formatBytes(totalBytes - freeBytes)} used of ${Formatters.formatBytes(totalBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${Formatters.formatBytes(freeBytes)} free",
                            style = MonoMetricStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (uiState.currentPath.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    if (currentFolderPin != null) {
                                        onTogglePinFolder(uiState.currentPath, currentFolderLabel, currentFolderPin.colorHex)
                                        onShowSnackbar(context.getString(R.string.explorer_pinned_removed, currentFolderLabel))
                                    } else {
                                        onTogglePinFolder(uiState.currentPath, currentFolderLabel, FolderColorTag.TEAL.hex)
                                        onShowSnackbar(context.getString(R.string.explorer_pinned_added, currentFolderLabel))
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("explorer_pin_current_folder_btn")
                            ) {
                                Icon(
                                    imageVector = if (currentFolderPin != null) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = stringResource(
                                        if (currentFolderPin != null) R.string.explorer_unpin_folder else R.string.explorer_pin_folder
                                    ),
                                    tint = if (currentFolderPin != null) Color(currentFolderPin.colorHex) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        val searchAndPinsBar: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.explorer_search_clear))
                            }
                        }
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.explorer_search_hint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explorer_natural_search_input")
                )

                val chipLabels = remember(parsedQuery) { parsedQuery.chipLabels() }
                if (chipLabels.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        modifier = Modifier.testTag("explorer_parsed_filter_chips")
                    ) {
                        items(chipLabels) { label ->
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        modifier = Modifier.weight(1f).testTag("explorer_quick_filter_row")
                    ) {
                        items(ExplorerQuickFilter.entries, key = { it.name }) { filter ->
                            val isSelected = selectedQuickFilter == filter
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedQuickFilter = if (isSelected && filter != ExplorerQuickFilter.ALL) {
                                        ExplorerQuickFilter.ALL
                                    } else {
                                        filter
                                    }
                                },
                                label = { Text(filter.label, maxLines = 1) },
                                colors = safaiFilterChipColors(),
                                border = safaiFilterChipBorder(isSelected),
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("explorer_quick_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            useGridView = !useGridView
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("explorer_view_mode_toggle")
                    ) {
                        Icon(
                            imageVector = if (useGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                            contentDescription = if (useGridView) "Switch to list view" else "Switch to grid view"
                        )
                    }
                }

                if (uiState.isSelectionMode && nodes.isNotEmpty()) {
                    val visiblePaths = remember(nodes) { nodes.map { it.path } }
                    val allVisibleSelected = remember(visiblePaths, uiState.selectedNodes) {
                        visiblePaths.all { it in uiState.selectedNodes }
                    }
                    val selectedBytes = remember(rawNodes, uiState.selectedNodes) {
                        rawNodes.filter { it.path in uiState.selectedNodes }.sumOf { it.bytes }
                    }
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("explorer_batch_summary_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.explorer_batch_selected_summary,
                                    Formatters.formatCount(uiState.selectedNodes.size),
                                    Formatters.formatBytes(selectedBytes)
                                ),
                                style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    val target = !allVisibleSelected
                                    visiblePaths.forEach { path -> onSetNodeSelected(path, target) }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("explorer_select_all_visible_btn")
                            ) {
                                Text(
                                    text = stringResource(
                                        if (allVisibleSelected) R.string.action_clear else R.string.explorer_select_all_visible
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (pinnedFolders.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("explorer_pinned_folders_row")
                    ) {
                        items(pinnedFolders, key = { it.path }) { folder ->
                            val tagColor = Color(folder.colorHex)
                            val isHere = folder.path == uiState.currentPath
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                color = if (isHere) tagColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, if (isHere) tagColor else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                                    .combinedClickable(
                                        onClick = { onNavigateTo(folder.path) },
                                        onLongClick = { colorPickerFolder = folder }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(tagColor)
                                    )
                                    Text(
                                        text = folder.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isHere) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val breadcrumbsBar: @Composable () -> Unit = {
            if (uiState.pathStack.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    items(uiState.pathStack) { path ->
                        val label = if (path in index.roots) "Internal" else path.substringAfterLast('/')
                        val isCurrent = path == uiState.currentPath
                        AssistChip(
                            onClick = { onNavigateToBreadcrumb(path) },
                            label = { Text(label, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal, maxLines = 1) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        val nodeListingPane: @Composable () -> Unit = {
            if (nodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (parsedQuery.isEmpty) "This folder is empty." else stringResource(R.string.explorer_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val folders = remember(nodes) { nodes.filter { it.isDir } }
                val files = remember(nodes) { nodes.filter { !it.isDir } }
                val flatKeys = remember(folders, files) {
                    buildList<String?> {
                        if (folders.isNotEmpty()) {
                            add(null)
                            folders.forEach { add(it.path) }
                        }
                        if (files.isNotEmpty()) {
                            add(null)
                            files.forEach { add(it.path) }
                        }
                    }
                }
                val explorerListState = rememberLazyListState()

                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = explorerListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .dragMultiselect(
                                listState = explorerListState,
                                enabled = true,
                                keyAtListIndex = { idx -> flatKeys.getOrNull(idx) },
                                isSelected = { path -> path in uiState.selectedNodes },
                                onSetSelected = onSetNodeSelected,
                                onTick = { haptics.tap() }
                            ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(bottom = if (uiState.isSelectionMode) 128.dp else Spacing.xxl)
                    ) {
                        if (folders.isNotEmpty()) {
                            stickyHeader(key = "hdr_folders") {
                                SafaiStickyHeader(title = "Folders", count = folders.size)
                            }
                            if (useGridView) {
                                val folderRows = folders.chunked(gridColumns)
                                items(folderRows, key = { row -> "fg_${row.first().path}" }) { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                    ) {
                                        row.forEach { node ->
                                            val isSelected = node.path in uiState.selectedNodes
                                            StorageNodeGridTile(
                                                node = node,
                                                isSelected = isSelected,
                                                showExtensions = settings.explorerShowExtensions,
                                                showFolderSizes = settings.explorerShowFolderSizes,
                                                onClick = {
                                                    if (uiState.isSelectionMode) onToggleNodeSelection(node.path) else onNavigateTo(node.path)
                                                },
                                                onLongClick = { onToggleNodeSelection(node.path) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(gridColumns - row.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            } else {
                                items(folders, key = { it.path }) { node ->
                                    val isSelected = node.path in uiState.selectedNodes
                                    StorageNodeRow(
                                        node = node,
                                        isSelected = isSelected,
                                        showExtensions = settings.explorerShowExtensions,
                                        showFolderSizes = settings.explorerShowFolderSizes,
                                        onClick = {
                                            if (uiState.isSelectionMode) onToggleNodeSelection(node.path) else onNavigateTo(node.path)
                                        },
                                        onLongClick = { onToggleNodeSelection(node.path) }
                                    )
                                }
                            }
                        }

                        if (files.isNotEmpty()) {
                            stickyHeader(key = "hdr_files") {
                                SafaiStickyHeader(title = "Files", count = files.size)
                            }
                            val openFilePreview: (StorageNode) -> Unit = { node ->
                                val ioFile = File(node.path)
                                onSetPreviewingFile(
                                    MediaFile(
                                        path = node.path,
                                        name = node.name,
                                        sizeBytes = node.bytes,
                                        modifiedMs = node.modifiedMs,
                                        category = MediaCategory.OTHER,
                                        extension = ioFile.extension,
                                        mime = null
                                    )
                                )
                            }
                            if (useGridView) {
                                val fileRows = files.chunked(gridColumns)
                                items(fileRows, key = { row -> "fl_${row.first().path}" }) { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                    ) {
                                        row.forEach { node ->
                                            val isSelected = node.path in uiState.selectedNodes
                                            StorageNodeGridTile(
                                                node = node,
                                                isSelected = isSelected,
                                                showExtensions = settings.explorerShowExtensions,
                                                showFolderSizes = settings.explorerShowFolderSizes,
                                                onClick = {
                                                    if (uiState.isSelectionMode) onToggleNodeSelection(node.path) else openFilePreview(node)
                                                },
                                                onLongClick = { onToggleNodeSelection(node.path) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(gridColumns - row.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            } else {
                                items(files, key = { it.path }) { node ->
                                    val isSelected = node.path in uiState.selectedNodes
                                    StorageNodeRow(
                                        node = node,
                                        isSelected = isSelected,
                                        showExtensions = settings.explorerShowExtensions,
                                        showFolderSizes = settings.explorerShowFolderSizes,
                                        onClick = {
                                            if (uiState.isSelectionMode) onToggleNodeSelection(node.path) else openFilePreview(node)
                                        },
                                        onLongClick = { onToggleNodeSelection(node.path) }
                                    )
                                }
                            }
                        }

                        item(key = "folder_access_status_card") {
                            val restrictedEntries = index.folderAccessEntries.filter {
                                it.status == FolderAccessStatus.RESTRICTED_BY_ANDROID ||
                                    it.status == FolderAccessStatus.SAF_GRANTED ||
                                    it.status == FolderAccessStatus.PERMISSION_DENIED
                            }
                            if (restrictedEntries.isNotEmpty() || safGrants.isNotEmpty()) {
                                SafaiCard(
                                    tonal = true,
                                    modifier = Modifier.testTag("storage_folder_access_card")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.w22_folder_access_android_scoped_78936),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            val restrictedCount = restrictedEntries.count {
                                                it.status == FolderAccessStatus.RESTRICTED_BY_ANDROID
                                            }
                                            Text(
                                                text = "$restrictedCount Android-protected folder(s) · ${safGrants.size} SAF grant(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = onLaunchSafPicker,
                                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(stringResource(R.string.w22_authorize_folder_eefac), maxLines = 1)
                                        }
                                    }
                                    Spacer(Modifier.height(Spacing.xxs))
                                    restrictedEntries.take(4).forEach { entry ->
                                        Text(
                                            text = "• ${entry.displayName}: ${entry.status.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (entry.status == FolderAccessStatus.SAF_GRANTED) Success else Warning
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "footer_note") {
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                text = stringResource(R.string.storage_folder_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = Spacing.xs)
                            )
                            Spacer(Modifier.height(Spacing.xl))
                        }
                    }

                    FastScrollThumb(
                        listState = explorerListState,
                        totalItemsCount = flatKeys.size,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }
        }

        TwoPaneSplitLayout(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.md),
            primaryWeight = 0.36f,
            secondaryWeight = 0.64f,
            primaryPane = {
                Column(
                    modifier = Modifier.fillMaxSize().padding(end = Spacing.sm, top = Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    internalSummaryCard()
                    searchAndPinsBar()
                    breadcrumbsBar()
                    if (previewingFile != null) {
                        SafaiCard(tonal = true, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stringResource(R.string.w22_quick_preview_bd82d), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                IconButton(
                                    onClick = { onSetPreviewingFile(null) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                                }
                            }
                            FilePreviewContent(
                                file = previewingFile,
                                onOpen = {
                                    val res = SafeFileActions.openFile(context, File(previewingFile.path), previewingFile.mime, appContainer.diagnosticsLogger, uriString = previewingFile.uri)
                                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                                },
                                onShare = {
                                    val res = SafeFileActions.shareFile(context, File(previewingFile.path), previewingFile.mime, appContainer.diagnosticsLogger, uriString = previewingFile.uri)
                                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                                },
                                onRename = { newName ->
                                    onRenameNode(previewingFile.path, newName, onShowSnackbar)
                                    onSetPreviewingFile(null)
                                },
                                onMoveToTrash = {
                                    onMoveNodeToTrash(previewingFile.path) { summary ->
                                        if (summary.movedCount > 0) onSetPreviewingFile(null)
                                        val msg = formatStorageTrashFeedback(summary, singleLabel = previewingFile.name)
                                        if (summary.movedCount > 0 && summary.trashIds.isNotEmpty()) {
                                            onShowSnackbarWithAction(msg, "Undo") {
                                                onUndoTrash(summary.trashIds) { restored -> onShowSnackbar("Restored $restored item(s)") }
                                            }
                                        } else {
                                            onShowSnackbar(msg)
                                        }
                                    }
                                },
                                onSecureShred = {
                                    coroutineScope.launch {
                                        val res = appContainer.secureShredder.shredFiles(listOf(previewingFile), passes = 2)
                                        if (res.shreddedCount > 0) {
                                            onSetPreviewingFile(null)
                                            appContainer.statsRepository.refresh()
                                            onRequestAnalyze()
                                            onShowSnackbar("Securely shredded ${previewingFile.name}")
                                        } else {
                                            onShowSnackbar(res.failures.firstOrNull() ?: "Could not shred ${previewingFile.name}")
                                        }
                                    }
                                }
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.storage_folder_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            secondaryPane = nodeListingPane,
            compactContent = {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(Spacing.xs))
                    internalSummaryCard()
                    Spacer(Modifier.height(Spacing.xs))
                    searchAndPinsBar()
                    breadcrumbsBar()
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        nodeListingPane()
                    }
                }
            }
        )

        colorPickerFolder?.let { target ->
            GlassDialog(
                onDismissRequest = { colorPickerFolder = null },
                title = stringResource(R.string.explorer_pin_color_title),
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(target.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            FolderColorTag.entries.forEach { tag ->
                                Surface(
                                    onClick = {
                                        onUpdatePinnedFolderColor(target.path, tag.hex)
                                        colorPickerFolder = null
                                    },
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    color = Color(tag.hex),
                                    border = BorderStroke(
                                        width = if (target.colorHex == tag.hex) 3.dp else 1.dp,
                                        color = if (target.colorHex == tag.hex) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier.size(48.dp)
                                ) {}
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onTogglePinFolder(target.path, target.label, target.colorHex)
                            colorPickerFolder = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.explorer_unpin_folder), color = Danger) }
                },
                dismissButton = {
                    TextButton(
                        onClick = { colorPickerFolder = null },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.action_close)) }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StorageNodeRow(
    node: StorageNode,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    showExtensions: Boolean = true,
    showFolderSizes: Boolean = true
) {
    val barWidthFraction by animateFloatAsState(
        targetValue = node.fractionOfParent.coerceIn(0f, 1f),
        label = "storage_bar"
    )
    val displayName = formatExplorerNodeName(node, showExtensions)
    val metaText = if (node.isDir) {
        if (showFolderSizes) "${Formatters.formatBytes(node.bytes)} · ${node.fileCount} files"
        else "${node.fileCount} files"
    } else {
        "${Formatters.formatBytes(node.bytes)} · ${Formatters.formatDate(node.modifiedMs)}"
    }

    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(modifier = Modifier.padding(Spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                IconBadge(
                    icon = if (node.isDir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                    tint = if (node.isDir) CatArchive else CatDocument,
                    size = 40.dp
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = metaText,
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "${(node.fractionOfParent * 100).toInt()}%",
                    style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(Spacing.xs))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barWidthFraction)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StorageNodeGridTile(
    node: StorageNode,
    isSelected: Boolean,
    showExtensions: Boolean,
    showFolderSizes: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayName = formatExplorerNodeName(node, showExtensions)
    val subtitle = if (node.isDir) {
        if (showFolderSizes) Formatters.formatBytes(node.bytes) else "${node.fileCount} files"
    } else {
        Formatters.formatBytes(node.bytes)
    }
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("explorer_grid_tile")
    ) {
        Column(
            modifier = Modifier.padding(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconBadge(
                icon = if (node.isDir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                tint = if (node.isDir) CatArchive else CatDocument,
                size = 36.dp
            )
            Text(
                text = displayName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MonoMetricStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun formatExplorerNodeName(node: StorageNode, showExtensions: Boolean): String {
    if (node.isDir || showExtensions) return node.name
    val dotIdx = node.name.lastIndexOf('.')
    return if (dotIdx > 0) node.name.substring(0, dotIdx) else node.name
}

internal fun filterExplorerNodes(
    rawNodes: List<StorageNode>,
    showHidden: Boolean,
    filter: ExplorerQuickFilter,
    matchesSearch: (StorageNode) -> Boolean
): List<StorageNode> {
    return rawNodes.filter { n ->
        val visibleHidden = showHidden || !n.name.startsWith('.')
        visibleHidden && matchesSearch(n) && explorerNodeMatchesQuickFilter(n, filter)
    }
}

enum class ExplorerQuickFilter(val label: String) {
    ALL("All"),
    OVER_10_MB("> 10 MB"),
    OVER_100_MB("> 100 MB"),
    VIDEOS("Videos"),
    PHOTOS("Photos"),
    APKS("APKs")
}

private val EXPLORER_VIDEO_EXTS = setOf("mp4", "mkv", "mov", "avi", "3gp", "webm")
private val EXPLORER_PHOTO_EXTS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "dng")

internal fun explorerNodeMatchesQuickFilter(node: StorageNode, filter: ExplorerQuickFilter): Boolean {
    if (filter == ExplorerQuickFilter.ALL) return true
    val ext = node.name.substringAfterLast('.', "").lowercase()
    return when (filter) {
        ExplorerQuickFilter.ALL -> true
        ExplorerQuickFilter.OVER_10_MB -> node.bytes >= 10_000_000L
        ExplorerQuickFilter.OVER_100_MB -> node.bytes >= 100_000_000L
        ExplorerQuickFilter.VIDEOS -> !node.isDir && ext in EXPLORER_VIDEO_EXTS
        ExplorerQuickFilter.PHOTOS -> !node.isDir && ext in EXPLORER_PHOTO_EXTS
        ExplorerQuickFilter.APKS -> !node.isDir && ext in setOf("apk", "xapk", "apks")
    }
}

