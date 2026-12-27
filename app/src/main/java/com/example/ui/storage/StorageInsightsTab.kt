package com.example.ui.storage

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.CleanupSummaryFormatter
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.core.StorageVolumeSnapshot
import com.example.core.StorageVolumeStats
import com.example.data.cleaner.ZipArchiveResult
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.data.storage.StorageNode
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.StorageGrowthDiff
import com.example.ui.components.AppStorageFootprintCard
import com.example.ui.components.EmptyState
import com.example.ui.components.IconBadge
import com.example.ui.components.SafaiCard
import com.example.ui.components.StorageForecastCard
import com.example.ui.components.StorageGrowthDiffCard
import com.example.ui.components.StorageVisualizationDashboard
import com.example.ui.components.TreemapStorageHeatmap
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
import java.io.File

@Composable
internal fun StorageDashboardTabContent(
    stats: HomeStats?,
    scanHistory: List<ScanSessionEntity>,
    storageDiff: StorageGrowthDiff?,
    onNavigateToDuplicates: ((String?) -> Unit)?,
    onSwitchToExplorer: () -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fallbackVolume by produceState(
        initialValue = StorageVolumeSnapshot(0L, 0L),
        key1 = stats == null
    ) {
        if (stats == null) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                StorageVolumeStats.readExternalOrFallback()
            }
        }
    }
    val totalBytes = stats?.totalBytes ?: fallbackVolume.totalBytes
    val freeBytes = stats?.freeBytes ?: fallbackVolume.freeBytes
    val categoryTotals = stats?.categoryTotals ?: emptyMap()
    val categoryTotalBytes = remember(categoryTotals) { categoryTotals.mapValues { it.value.bytes } }

    val explorerQuickCard: @Composable () -> Unit = {
        SafaiCard(tonal = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.storage_explorer_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.storage_explorer_card_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = onSwitchToExplorer,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.storage_explorer_btn), maxLines = 1)
                    }
                    TextButton(
                        onClick = onOpenDrawer,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.storage_drawer_btn), maxLines = 1)
                    }
                }
            }
        }
    }

    TwoPaneSplitLayout(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.md),
        primaryWeight = 0.52f,
        secondaryWeight = 0.48f,
        primaryPane = {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(end = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
            ) {
                item {
                    StorageVisualizationDashboard(
                        totalBytes = totalBytes,
                        freeBytes = freeBytes,
                        categoryTotals = categoryTotals,
                        onInspectCategory = { cat ->
                            onNavigateToDuplicates?.invoke(cat.name)
                        }
                    )
                }
                item {
                    StorageForecastCard(
                        totalBytes = totalBytes,
                        freeBytes = freeBytes,
                        sessions = scanHistory,
                        storageDiff = storageDiff,
                        categoryTotals = categoryTotalBytes
                    )
                }
            }
        },
        secondaryPane = {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
            ) {
                item { AppStorageFootprintCard() }
                item { StorageGrowthDiffCard(diff = storageDiff, compact = false) }
                item { explorerQuickCard() }
            }
        },
        compactContent = {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
            ) {
                item {
                    StorageVisualizationDashboard(
                        totalBytes = totalBytes,
                        freeBytes = freeBytes,
                        categoryTotals = categoryTotals,
                        onInspectCategory = { cat ->
                            onNavigateToDuplicates?.invoke(cat.name)
                        }
                    )
                }
                item { StorageGrowthDiffCard(diff = storageDiff, compact = true) }
                item {
                    StorageForecastCard(
                        totalBytes = totalBytes,
                        freeBytes = freeBytes,
                        sessions = scanHistory,
                        storageDiff = storageDiff,
                        categoryTotals = categoryTotalBytes
                    )
                }
                item { AppStorageFootprintCard() }
                item { explorerQuickCard() }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StorageTreemapTabContent(
    uiState: StorageUiState,
    onRequestAnalyze: () -> Unit,
    onPreviewFile: (MediaFile) -> Unit,
    onMoveNodeToTrash: (String, (StorageTrashSummary) -> Unit) -> Unit,
    onArchiveFolder: (String, File, (ZipArchiveResult) -> Unit) -> Unit,
    onUndoTrash: (List<Long>, (Int) -> Unit) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedNode by remember(uiState.index) { mutableStateOf<StorageNode?>(null) }
    var pendingDrillPath by remember { mutableStateOf<String?>(null) }

    val openNodePreview: (StorageNode) -> Unit = { node ->
        val ioFile = File(node.path)
        onPreviewFile(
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

    val deleteNode: (StorageNode) -> Unit = { node ->
        onMoveNodeToTrash(node.path) { summary ->
            val msg = CleanupSummaryFormatter.format(
                counts = CleanupSummaryFormatter.Counts(
                    stagedToTrash = summary.movedCount,
                    skippedProtected = summary.blockedProtectedCount,
                    skippedKeepers = summary.skippedGroupGuardCount,
                    failed = summary.failedCount,
                    isDuplicateOperation = summary.isDuplicateOperation
                ),
                singleLabel = node.name,
                firstFailure = summary.firstFailure
            )
            if (summary.movedCount > 0 && summary.trashIds.isNotEmpty()) {
                selectedNode = null
                onShowSnackbarWithAction(msg, context.getString(R.string.action_undo)) {
                    onUndoTrash(summary.trashIds) { restored ->
                        onShowSnackbar(context.getString(R.string.storage_treemap_restored_snack, restored))
                    }
                }
            } else {
                onShowSnackbar(msg)
            }
        }
    }

    val archiveNode: (StorageNode) -> Unit = { node ->
        val outDir = File(
            StorageAccess.downloadsDirectory(context) ?: context.filesDir,
            "Safai_Archives"
        )
        onArchiveFolder(node.path, outDir) { res ->
            if (res.archivedCount > 0) {
                val msg = context.getString(
                    R.string.storage_treemap_archived_snack,
                    res.archivedCount,
                    res.archiveFile?.name ?: "archive.zip"
                )
                if (res.trashIds.isNotEmpty()) {
                    onShowSnackbarWithAction(msg, context.getString(R.string.action_undo)) {
                        onUndoTrash(res.trashIds) { restored ->
                            onShowSnackbar(context.getString(R.string.storage_treemap_restored_orig_snack, restored))
                        }
                    }
                } else {
                    onShowSnackbar(msg)
                }
            } else {
                onShowSnackbar(res.error ?: context.getString(R.string.storage_treemap_archived_none))
            }
        }
    }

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
                text = stringResource(R.string.storage_treemap_analyzing),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    } else if (uiState.index == null) {
        EmptyState(
            icon = Icons.Rounded.GridView,
            title = stringResource(R.string.storage_treemap_empty_title),
            message = stringResource(R.string.storage_treemap_empty_body),
            actionLabel = stringResource(R.string.storage_treemap_empty_action),
            onAction = onRequestAnalyze,
            modifier = modifier.fillMaxSize()
        )
    } else {
        TwoPaneSplitLayout(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.md),
            primaryWeight = 0.60f,
            secondaryWeight = 0.40f,
            primaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(end = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
                ) {
                    item {
                        TreemapStorageHeatmap(
                            index = uiState.index,
                            onOpenFile = openNodePreview,
                            onDeleteFile = deleteNode,
                            onArchiveFolder = archiveNode,
                            onNodeSelected = { node -> selectedNode = node },
                            useInlineInspector = true,
                            externalDrillPath = pendingDrillPath,
                            onExternalDrillConsumed = { pendingDrillPath = null }
                        )
                    }
                }
            },
            secondaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
                ) {
                    item {
                        val node = selectedNode
                        SafaiCard(tonal = true, modifier = Modifier.fillMaxWidth().testTag("treemap_inline_inspector")) {
                            if (node == null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    IconBadge(Icons.Rounded.GridView, MaterialTheme.colorScheme.primary)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = stringResource(R.string.storage_treemap_inspector_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = stringResource(R.string.storage_treemap_inspector_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                    ) {
                                        IconBadge(
                                            icon = if (node.isDir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = node.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = stringResource(R.string.storage_treemap_inspector_size, Formatters.formatBytes(node.bytes)),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (node.isDir) {
                                            stringResource(R.string.storage_treemap_inspector_type_dir, node.fileCount)
                                        } else {
                                            stringResource(R.string.storage_treemap_inspector_type_file)
                                        },
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = stringResource(R.string.storage_treemap_inspector_path, node.path),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.height(Spacing.xs))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                                    ) {
                                        if (node.isDir) {
                                            OutlinedButton(
                                                onClick = { pendingDrillPath = node.path },
                                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.storage_treemap_drill_in_btn), maxLines = 1)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { openNodePreview(node) },
                                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.storage_treemap_preview_btn), maxLines = 1)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { archiveNode(node) },
                                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.storage_treemap_archive_btn), maxLines = 1)
                                        }
                                        Button(
                                            onClick = { deleteNode(node) },
                                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Danger,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(stringResource(R.string.storage_treemap_recycle_btn), maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            compactContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
                ) {
                    item {
                        TreemapStorageHeatmap(
                            index = uiState.index,
                            onOpenFile = openNodePreview,
                            onDeleteFile = deleteNode,
                            onArchiveFolder = archiveNode
                        )
                    }
                }
            }
        )
    }
}
