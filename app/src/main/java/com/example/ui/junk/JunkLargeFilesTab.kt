package com.example.ui.junk

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.LazyPagingItems
import com.example.R
import com.example.core.Formatters
import com.example.data.db.ScannedFileEntity
import com.example.domain.model.JunkItem
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun JunkLargeFilesTabContent(
    largeFiles: List<JunkItem>,
    pagedLargeFiles: LazyPagingItems<ScannedFileEntity>,
    selectedLargeFiles: Set<String>,
    largeThresholdMb: Int,
    defaultThresholdMb: Int,
    onSelectThreshold: (Int) -> Unit,
    onToggleLargeFileSelection: (String) -> Unit,
    onSetLargeFileSelected: (String, Boolean) -> Unit,
    onSetLargeFilesSelected: (List<String>, Boolean) -> Unit,
    onSelectAllLargeFiles: (List<String>) -> Unit,
    onClearSelectedLargeFiles: () -> Unit,
    onIgnoreFolder: (String, () -> Unit) -> Unit,
    onUndoIgnoreFolder: (String) -> Unit,
    onPreviewFile: (MediaFile) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberSafaiHaptics()
    var groupLargeByFolder by remember { mutableStateOf(true) }
    val thresholdOptions = remember {
        listOf(
            QuickFilterOption(50, "50 MB+"),
            QuickFilterOption(100, "100 MB+"),
            QuickFilterOption(500, "500 MB+"),
            QuickFilterOption(1024, "1 GB+")
        )
    }

    val largeFilesListPane: @Composable () -> Unit = {
        val usePaged = !groupLargeByFolder && pagedLargeFiles.itemCount > 0
        val hasAny = usePaged || largeFiles.isNotEmpty()
        if (!hasAny) {
            EmptyState(
                icon = Icons.Rounded.Storage,
                illustrationRes = R.drawable.img_empty_junk,
                title = "No large files found",
                message = "No files larger than $largeThresholdMb MB found on storage.",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val listState = rememberLazyListState()
            val groupedByFolder = remember(largeFiles, usePaged) {
                if (usePaged) emptyMap()
                else largeFiles.groupBy { item ->
                    File(item.path).parentFile?.name?.ifBlank { "Storage" } ?: "Storage"
                }
            }
            val orderedNonPagedPaths = remember(groupedByFolder) {
                groupedByFolder.values.flatten().map { it.path }
            }
            val indexToPathNonPaged = remember(groupedByFolder) {
                buildList<String?> {
                    groupedByFolder.forEach { (_, itemsInFolder) ->
                        add(null)
                        itemsInFolder.forEach { add(it.path) }
                    }
                }
            }
            val totalVisibleCount = if (usePaged) pagedLargeFiles.itemCount else largeFiles.size

            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = groupLargeByFolder,
                        onClick = { groupLargeByFolder = true },
                        label = { Text(stringResource(R.string.w22_by_folder_99c37), fontSize = 11.sp, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(groupLargeByFolder),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("junk_large_group_folder_chip")
                    )
                    FilterChip(
                        selected = !groupLargeByFolder,
                        onClick = { groupLargeByFolder = false },
                        label = { Text(stringResource(R.string.w22_by_size_e67fa), fontSize = 11.sp, maxLines = 1) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(!groupLargeByFolder),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("junk_large_group_size_chip")
                    )
                }

                if (selectedLargeFiles.isNotEmpty()) {
                    val currentOrderedPaths = remember(usePaged, orderedNonPagedPaths, pagedLargeFiles.itemCount) {
                        if (usePaged) {
                            (0 until pagedLargeFiles.itemCount).mapNotNull { pagedLargeFiles.peek(it)?.path }
                        } else {
                            orderedNonPagedPaths
                        }
                    }
                    val anchorBounds = remember(selectedLargeFiles, currentOrderedPaths) {
                        val idxs = currentOrderedPaths.mapIndexedNotNull { idx, p ->
                            if (p in selectedLargeFiles) idx to p else null
                        }
                        if (idxs.size >= 2) idxs.first().second to idxs.last().second else null
                    }
                    RangeSelectionBar(
                        selectedCount = selectedLargeFiles.size,
                        onSelectRange = anchorBounds?.let { (fromPath, toPath) ->
                            {
                                val slice = selectPathRange(currentOrderedPaths, fromPath, toPath)
                                onSelectAllLargeFiles(slice.toList())
                            }
                        },
                        onSelectAll = { onSelectAllLargeFiles(currentOrderedPaths) },
                        onClear = onClearSelectedLargeFiles
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .rangeDragSelectable(
                                listState = listState,
                                enabled = totalVisibleCount > 0,
                                keyAtListIndex = { idx ->
                                    if (usePaged) {
                                        val dataIdx = idx - 1
                                        if (dataIdx < 0) null else pagedLargeFiles.peek(dataIdx)?.path
                                    } else {
                                        indexToPathNonPaged.getOrNull(idx)
                                    }
                                },
                                isSelected = { path -> path in selectedLargeFiles },
                                onSetSelected = onSetLargeFileSelected,
                                onTick = { haptics.tap() }
                            ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(bottom = if (selectedLargeFiles.isNotEmpty()) 96.dp else Spacing.xxl)
                    ) {
                        if (usePaged) {
                            val pagedPaths = (0 until pagedLargeFiles.itemCount).mapNotNull { pagedLargeFiles.peek(it)?.path }
                            val pagedTotalBytes = (0 until pagedLargeFiles.itemCount).sumOf { pagedLargeFiles.peek(it)?.sizeBytes ?: 0L }
                            stickyHeader(key = "hdr_large_files") {
                                StickyFolderHeader(
                                    folderTitle = "Indexed Large Files",
                                    itemCount = totalVisibleCount,
                                    totalBytes = pagedTotalBytes,
                                    selectedCount = pagedPaths.count { it in selectedLargeFiles },
                                    onToggleSelectFolder = {
                                        val allSel = pagedPaths.isNotEmpty() && pagedPaths.all { it in selectedLargeFiles }
                                        onSetLargeFilesSelected(pagedPaths, !allSel)
                                    }
                                )
                            }
                            items(
                                count = pagedLargeFiles.itemCount,
                                key = { idx -> pagedLargeFiles.peek(idx)?.path ?: "lf_$idx" }
                            ) { idx ->
                                val entity = pagedLargeFiles[idx] ?: return@items
                                val parentFolder = entity.path.substringBeforeLast('/')
                                LargeFileItemCard(
                                    path = entity.path,
                                    name = entity.name,
                                    parentFolder = parentFolder,
                                    sizeBytes = entity.sizeBytes,
                                    modifiedMs = entity.modifiedMs,
                                    isSelected = entity.path in selectedLargeFiles,
                                    onToggle = { onToggleLargeFileSelection(entity.path) },
                                    onIgnoreFolder = { folder ->
                                        onIgnoreFolder(folder) {
                                            onShowSnackbarWithAction("Protected folder ${File(folder).name}", "Undo") {
                                                onUndoIgnoreFolder(folder)
                                            }
                                        }
                                    },
                                    onInspect = {
                                        onPreviewFile(
                                            MediaFile(
                                                path = entity.path,
                                                name = entity.name,
                                                sizeBytes = entity.sizeBytes,
                                                modifiedMs = entity.modifiedMs,
                                                category = MediaCategory.OTHER,
                                                extension = entity.extension,
                                                mime = entity.mime
                                            )
                                        )
                                    }
                                )
                            }
                        } else {
                            groupedByFolder.forEach { (folderTitle, folderItems) ->
                                val folderPaths = folderItems.map { it.path }
                                val folderSelectedCount = folderPaths.count { it in selectedLargeFiles }
                                stickyHeader(key = "hdr_large_folder_$folderTitle") {
                                    StickyFolderHeader(
                                        folderTitle = folderTitle,
                                        itemCount = folderItems.size,
                                        totalBytes = folderItems.sumOf { it.sizeBytes },
                                        selectedCount = folderSelectedCount,
                                        onToggleSelectFolder = {
                                            val selectAll = folderSelectedCount < folderPaths.size
                                            onSetLargeFilesSelected(folderPaths, selectAll)
                                        }
                                    )
                                }
                                items(folderItems, key = { it.path }) { item ->
                                    val ioFile = File(item.path)
                                    val parentFolder = item.path.substringBeforeLast('/')
                                    LargeFileItemCard(
                                        path = item.path,
                                        name = ioFile.name,
                                        parentFolder = parentFolder,
                                        sizeBytes = item.sizeBytes,
                                        modifiedMs = item.modifiedMs,
                                        isSelected = item.path in selectedLargeFiles,
                                        onToggle = { onToggleLargeFileSelection(item.path) },
                                        onIgnoreFolder = { folder ->
                                            onIgnoreFolder(folder) {
                                                onShowSnackbarWithAction("Protected folder ${File(folder).name}", "Undo") {
                                                    onUndoIgnoreFolder(folder)
                                                }
                                            }
                                        },
                                        onInspect = {
                                            onPreviewFile(
                                                MediaFile(
                                                    path = item.path,
                                                    name = ioFile.name,
                                                    sizeBytes = item.sizeBytes,
                                                    modifiedMs = item.modifiedMs,
                                                    category = MediaCategory.OTHER,
                                                    extension = ioFile.extension,
                                                    mime = null
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    FastScrollThumb(
                        listState = listState,
                        totalItemsCount = totalVisibleCount + groupedByFolder.size + 1,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = Spacing.sm, top = Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                SafaiCard(tonal = true) {
                    Text(stringResource(R.string.w22_large_files_filter_d1446), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${largeFiles.size} file(s) · ${Formatters.formatBytes(largeFiles.sumOf { it.sizeBytes })}",
                        style = MonoMetricStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                UnifiedFilterBar(
                    options = thresholdOptions,
                    selectedId = largeThresholdMb,
                    onSelect = onSelectThreshold,
                    showReset = largeThresholdMb != defaultThresholdMb,
                    onReset = { onSelectThreshold(defaultThresholdMb) }
                )
            }
        },
        secondaryPane = largeFilesListPane,
        compactContent = {
            Column(modifier = Modifier.fillMaxSize()) {
                UnifiedFilterBar(
                    options = thresholdOptions,
                    selectedId = largeThresholdMb,
                    onSelect = onSelectThreshold,
                    showReset = largeThresholdMb != defaultThresholdMb,
                    onReset = { onSelectThreshold(defaultThresholdMb) },
                    modifier = Modifier.padding(vertical = Spacing.xs)
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    largeFilesListPane()
                }
            }
        }
    )
}

@Composable
private fun LargeFileItemCard(
    path: String,
    name: String,
    parentFolder: String,
    sizeBytes: Long,
    modifiedMs: Long,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onIgnoreFolder: (String) -> Unit,
    onInspect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Checkbox(checked = isSelected, onCheckedChange = { onToggle() })

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = parentFolder,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatBytes(sizeBytes)} · ${Formatters.formatDate(modifiedMs)}",
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (parentFolder.isNotBlank()) {
                OneTapIgnoreFolderButton(
                    folderPath = parentFolder,
                    compact = true,
                    onIgnoreFolder = onIgnoreFolder
                )
            }

            IconButton(
                onClick = onInspect,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = "Inspect file $path")
            }
        }
    }
}
