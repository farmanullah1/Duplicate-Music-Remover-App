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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.FolderAccessStatus
import com.example.core.Formatters
import com.example.core.PersistedSafGrant
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.core.StorageVolumeSnapshot
import com.example.core.StorageVolumeStats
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

@OptIn(ExperimentalFoundationApi::class)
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
    modifier: Modifier = Modifier
) {
    val haptics = rememberSafaiHaptics()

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
                text = "Analyzing storage directory sizes…",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = "${uiState.analyzedFilesCount} files indexed",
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
        val nodes = index.listing(uiState.currentPath, uiState.sort)

        val internalSummaryCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Internal Storage",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${Formatters.formatBytes(totalBytes - freeBytes)} used of ${Formatters.formatBytes(totalBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${Formatters.formatBytes(freeBytes)} free",
                        style = MonoMetricStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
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
                    Text("This folder is empty.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            items(folders, key = { it.path }) { node ->
                                val isSelected = node.path in uiState.selectedNodes
                                StorageNodeRow(
                                    node = node,
                                    isSelected = isSelected,
                                    onClick = {
                                        if (uiState.isSelectionMode) onToggleNodeSelection(node.path) else onNavigateTo(node.path)
                                    },
                                    onLongClick = { onToggleNodeSelection(node.path) }
                                )
                            }
                        }

                        if (files.isNotEmpty()) {
                            stickyHeader(key = "hdr_files") {
                                SafaiStickyHeader(title = "Files", count = files.size)
                            }
                            items(files, key = { it.path }) { node ->
                                val isSelected = node.path in uiState.selectedNodes
                                StorageNodeRow(
                                    node = node,
                                    isSelected = isSelected,
                                    onClick = {
                                        if (uiState.isSelectionMode) {
                                            onToggleNodeSelection(node.path)
                                        } else {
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
                                    },
                                    onLongClick = { onToggleNodeSelection(node.path) }
                                )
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
                                                text = "Folder Access & Android Scoped Limits",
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
                                            Text("Authorize Folder", maxLines = 1)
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
                    breadcrumbsBar()
                    if (previewingFile != null) {
                        SafaiCard(tonal = true, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Quick Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
                    breadcrumbsBar()
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        nodeListingPane()
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StorageNodeRow(
    node: StorageNode,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val barWidthFraction by animateFloatAsState(
        targetValue = node.fractionOfParent.coerceIn(0f, 1f),
        label = "storage_bar"
    )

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
                        text = node.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (node.isDir) "${Formatters.formatBytes(node.bytes)} · ${node.fileCount} files"
                        else "${Formatters.formatBytes(node.bytes)} · ${Formatters.formatDate(node.modifiedMs)}",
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
