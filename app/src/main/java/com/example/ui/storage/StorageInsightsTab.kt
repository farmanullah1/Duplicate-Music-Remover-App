package com.example.ui.storage

import android.os.Environment
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.StorageAccess
import com.example.core.StorageVolumeSnapshot
import com.example.core.StorageVolumeStats
import com.example.data.cleaner.ZipArchiveResult
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.StorageGrowthDiff
import com.example.ui.components.AppStorageFootprintCard
import com.example.ui.components.EmptyState
import com.example.ui.components.SafaiCard
import com.example.ui.components.StorageForecastCard
import com.example.ui.components.StorageGrowthDiffCard
import com.example.ui.components.StorageVisualizationDashboard
import com.example.ui.components.TreemapStorageHeatmap
import com.example.ui.components.TwoPaneSplitLayout
import androidx.compose.ui.text.style.TextOverflow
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

    val explorerQuickCard: @Composable () -> Unit = {
        SafaiCard(tonal = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Folder-by-Folder Explorer",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Examine disk usage folder-by-folder to locate large hidden files and app caches.",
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
                        Text("Explore", maxLines = 1)
                    }
                    TextButton(
                        onClick = onOpenDrawer,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Drawer", maxLines = 1)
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
                        sessions = scanHistory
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
                        sessions = scanHistory
                    )
                }
                item { AppStorageFootprintCard() }
                item { explorerQuickCard() }
            }
        }
    )
}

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
                text = "Analyzing storage for treemap heatmap…",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    } else if (uiState.index == null) {
        EmptyState(
            icon = Icons.Rounded.GridView,
            title = "Analyze Your Storage",
            message = "Generate an interactive treemap heatmap of large folders and media files.",
            actionLabel = "Analyze Storage",
            onAction = onRequestAnalyze,
            modifier = modifier.fillMaxSize()
        )
    } else {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
        ) {
            item {
                TreemapStorageHeatmap(
                    index = uiState.index,
                    onOpenFile = { node ->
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
                    },
                    onDeleteFile = { node ->
                        onMoveNodeToTrash(node.path) { summary ->
                            val msg = formatStorageTrashFeedback(summary, singleLabel = node.name)
                            if (summary.movedCount > 0 && summary.trashIds.isNotEmpty()) {
                                onShowSnackbarWithAction(msg, "Undo") {
                                    onUndoTrash(summary.trashIds) { restored ->
                                        onShowSnackbar("Restored $restored item(s)")
                                    }
                                }
                            } else {
                                onShowSnackbar(msg)
                            }
                        }
                    },
                    onArchiveFolder = { node ->
                        val outDir = File(
                            StorageAccess.downloadsDirectory(context) ?: context.filesDir,
                            "Safai_Archives"
                        )
                        onArchiveFolder(node.path, outDir) { res ->
                            if (res.archivedCount > 0) {
                                val msg = "Archived ${res.archivedCount} file(s) -> ${res.archiveFile?.name ?: "archive.zip"}"
                                if (res.trashIds.isNotEmpty()) {
                                    onShowSnackbarWithAction(msg, "Undo") {
                                        onUndoTrash(res.trashIds) { restored ->
                                            onShowSnackbar("Restored $restored original file(s)")
                                        }
                                    }
                                } else {
                                    onShowSnackbar(msg)
                                }
                            } else {
                                onShowSnackbar(res.error ?: "No files archived")
                            }
                        }
                    }
                )
            }
        }
    }
}
