package com.example.ui.storage

import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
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
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.data.storage.StorageNode
import com.example.data.storage.StorageSort
import com.example.data.storage.listing
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    onNavigateToCompressor: () -> Unit = {},
    onNavigateToDuplicates: ((String?) -> Unit)? = null,
    onNavigateBack: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: StorageViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            StorageViewModel(
                storageAnalyzer = c.storageAnalyzer,
                recycleBinManager = c.recycleBinManager,
                statsRepository = c.statsRepository,
                fileRepository = c.fileRepository,
                trashUseCase = c.trashUseCase,
                diagnostics = c.diagnosticsLogger,
                computeStorageDiffUseCase = c.computeStorageDiffUseCase,
                folderZipArchiver = c.folderZipArchiver
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    val storageDiff by viewModel.storageDiff.collectAsStateWithLifecycle()
    val haptics = rememberSafaiHaptics()
    val coroutineScope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showConfirmTrashDialog by remember { mutableStateOf(false) }
    var showExplorerDrawer by remember { mutableStateOf(false) }
    var drawerInitialMoveMode by remember { mutableStateOf(false) }
    var guardReport by remember { mutableStateOf<com.example.core.HealthGuardReport?>(null) }
    var previewingFile by remember { mutableStateOf<com.example.domain.model.MediaFile?>(null) }
    val isWide = rememberIsWideLayout()

    val hasFullAccess = StorageAccess.mode(context) == StorageAccess.Mode.FULL

    fun requestAnalyze() {
        val report = com.example.core.PermissionHealthGuard.inspect(context)
        if (report.level == com.example.core.HealthGuardLevel.READY) {
            viewModel.analyze()
        } else {
            guardReport = report
        }
    }

    BackHandler(enabled = selectedTab > 0 || uiState.pathStack.size > 1) {
        if (uiState.pathStack.size > 1) {
            viewModel.navigateUp()
        } else if (selectedTab > 0) {
            selectedTab = 0
        }
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.storage_title),
        subtitle = if (uiState.analyzedFilesCount > 0) "${uiState.analyzedFilesCount} files indexed" else null,
        onNavigateBack = onNavigateBack,
        actions = {
            IconButton(
                onClick = {
                    drawerInitialMoveMode = false
                    showExplorerDrawer = true
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Open File Explorer Drawer", tint = MaterialTheme.colorScheme.onSurface)
            }

            IconButton(
                onClick = onNavigateToCompressor,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Speed, contentDescription = "Media Compressor", tint = MaterialTheme.colorScheme.primary)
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
                        text = { Text("Size (Largest first)") },
                        onClick = {
                            viewModel.setSort(StorageSort.SIZE)
                            showSortMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Name (A-Z)") },
                        onClick = {
                            viewModel.setSort(StorageSort.NAME)
                            showSortMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Date (Newest first)") },
                        onClick = {
                            viewModel.setSort(StorageSort.DATE)
                            showSortMenu = false
                        }
                    )
                }
            }

            IconButton(
                onClick = { requestAnalyze() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
            }
        },
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            requestAnalyze()
        },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        topContent = {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Dashboard", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Rounded.PieChart, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        if (uiState.index == null && !uiState.isAnalyzing) {
                            requestAnalyze()
                        }
                    },
                    text = { Text("Treemap", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        if (uiState.index == null && !uiState.isAnalyzing) {
                            requestAnalyze()
                        }
                    },
                    text = { Text("Explorer", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }
        },
        bottomBar = {
            if (uiState.isSelectionMode) {
                val selectedNodes = uiState.index?.listing(uiState.currentPath, StorageSort.SIZE)?.filter { it.path in uiState.selectedNodes } ?: emptyList()
                val totalBytes = selectedNodes.sumOf { it.bytes }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                drawerInitialMoveMode = true
                                showExplorerDrawer = true
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) {
                            Text("Batch Move")
                        }
                        OutlinedButton(
                            onClick = {
                                val files = uiState.selectedNodes.map { java.io.File(it) }.filter { it.isFile }
                                val res = com.example.core.SafeFileActions.shareFiles(context, files, appContainer.diagnosticsLogger)
                                if (!res.success && res.message != null) onShowSnackbar(res.message)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) {
                            Text("Batch Share")
                        }
                    }
                    SelectionBottomBar(
                        count = uiState.selectedNodes.size,
                        size = totalBytes,
                        onClear = { viewModel.clearSelection() },
                        onDelete = { showConfirmTrashDialog = true },
                        label = "To Trash"
                    )
                }
            }
        },
        modifier = modifier.safaiKeyboardShortcuts(
            onSelectAll = {
                if (selectedTab == 2) {
                    val nodes = uiState.index?.listing(uiState.currentPath, uiState.sort) ?: emptyList()
                    if (nodes.isNotEmpty()) {
                        viewModel.selectAllInCurrentPath(nodes.map { it.path })
                    }
                }
            },
            onDeleteSelection = {
                if (uiState.isSelectionMode && uiState.selectedNodes.isNotEmpty()) {
                    showConfirmTrashDialog = true
                }
            },
            onEscape = {
                if (uiState.isSelectionMode) {
                    viewModel.clearSelection()
                }
            },
            isTextInputActive = { previewingFile != null }
        )
    ) { contentModifier ->
        Column(modifier = contentModifier) {
            if (!hasFullAccess) {
                PermissionCard(
                    title = stringResource(R.string.perm_all_files_title),
                    text = "Storage Analyzer needs All Files Access to calculate folder sizes and reveal what is occupying disk space.",
                    buttonLabel = stringResource(R.string.perm_all_files_button),
                    onClick = {
                        val res = com.example.core.SafeFileActions.openSystemIntent(
                            context = context,
                            primaryIntent = StorageAccess.allFilesIntent(context),
                            fallbackIntent = StorageAccess.appDetailsIntent(context),
                            diagnostics = appContainer.diagnosticsLogger,
                            errorMessage = "Could not open storage permission settings"
                        )
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    },
                    modifier = Modifier.padding(Spacing.md)
                )
            } else if (selectedTab == 0) {
                val statFs = remember { StatFs(Environment.getExternalStorageDirectory().path) }
                val totalBytes = stats?.totalBytes ?: statFs.totalBytes
                val freeBytes = stats?.freeBytes ?: statFs.availableBytes
                val categoryTotals = stats?.categoryTotals ?: emptyMap()

                val explorerQuickCard: @Composable () -> Unit = {
                    SafaiCard(tonal = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Folder-by-Folder Explorer",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Examine disk usage folder-by-folder to locate large hidden files and app caches.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(
                                    onClick = {
                                        selectedTab = 2
                                        if (uiState.index == null && !uiState.isAnalyzing) {
                                            requestAnalyze()
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Explore")
                                }
                                TextButton(
                                    onClick = {
                                        drawerInitialMoveMode = false
                                        showExplorerDrawer = true
                                    }
                                ) {
                                    Text("Drawer")
                                }
                            }
                        }
                    }
                }

                TwoPaneSplitLayout(
                    modifier = Modifier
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
            } else if (selectedTab == 1) {
                if (uiState.isAnalyzing) {
                    Column(
                        modifier = Modifier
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
                                onAction = { requestAnalyze() },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                                contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xl)
                            ) {
                                item {
                                    TreemapStorageHeatmap(
                                        index = uiState.index,
                                        onOpenFile = { node ->
                                            val ioFile = java.io.File(node.path)
                                            previewingFile = com.example.domain.model.MediaFile(
                                                path = node.path,
                                                name = node.name,
                                                sizeBytes = node.bytes,
                                                modifiedMs = node.modifiedMs,
                                                category = com.example.domain.model.MediaCategory.OTHER,
                                                extension = ioFile.extension,
                                                mime = null
                                            )
                                        },
                                        onDeleteFile = { node ->
                                            viewModel.moveNodesToTrashWithIds(listOf(node.path)) { count, ids ->
                                                if (count > 0 && ids.isNotEmpty()) {
                                                    onShowSnackbarWithAction("Moved ${node.name} to Recycle Bin", "Undo") {
                                                        viewModel.undoTrash(ids) { restored ->
                                                            onShowSnackbar("Restored $restored item(s)")
                                                        }
                                                    }
                                                } else {
                                                    onShowSnackbar("Moved ${node.name} to Recycle Bin")
                                                }
                                            }
                                        },
                                        onArchiveFolder = { node ->
                                            val outDir = java.io.File(
                                                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                                                "Safai_Archives"
                                            )
                                            viewModel.archiveNodeToZip(node.path, outDir) { res ->
                                                if (res.archivedCount > 0) {
                                                    val msg = "Archived ${res.archivedCount} file(s) -> ${res.archiveFile?.name ?: "archive.zip"}"
                                                    if (res.trashIds.isNotEmpty()) {
                                                        onShowSnackbarWithAction(msg, "Undo") {
                                                            viewModel.undoTrash(res.trashIds) { restored ->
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
            } else if (uiState.isAnalyzing) {
                Column(
                    modifier = Modifier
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
                    onAction = { requestAnalyze() },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val index = uiState.index!!
                val statFs = StatFs(Environment.getExternalStorageDirectory().path)
                val totalBytes = statFs.totalBytes
                val freeBytes = statFs.availableBytes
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
                                    onClick = { viewModel.navigateToBreadcrumb(path) },
                                    label = { Text(label, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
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
                                        onSetSelected = { path, sel -> viewModel.setNodeSelected(path, sel) },
                                        onTick = { haptics.tap() }
                                    ),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                                contentPadding = PaddingValues(bottom = if (uiState.isSelectionMode) 80.dp else Spacing.md)
                            ) {
                                if (folders.isNotEmpty()) {
                                    stickyHeader(key = "hdr_folders") {
                                        SafaiStickyHeader(
                                            title = "Folders",
                                            count = folders.size
                                        )
                                    }
                                    items(folders, key = { it.path }) { node ->
                                        val isSelected = node.path in uiState.selectedNodes
                                        StorageNodeRow(
                                            node = node,
                                            isSelected = isSelected,
                                            onSelect = { viewModel.toggleNodeSelection(node.path) },
                                            onClick = {
                                                if (uiState.isSelectionMode) {
                                                    viewModel.toggleNodeSelection(node.path)
                                                } else {
                                                    viewModel.navigateTo(node.path)
                                                }
                                            },
                                            onLongClick = {
                                                viewModel.toggleNodeSelection(node.path)
                                            }
                                        )
                                    }
                                }

                                if (files.isNotEmpty()) {
                                    stickyHeader(key = "hdr_files") {
                                        SafaiStickyHeader(
                                            title = "Files",
                                            count = files.size
                                        )
                                    }
                                    items(files, key = { it.path }) { node ->
                                        val isSelected = node.path in uiState.selectedNodes
                                        StorageNodeRow(
                                            node = node,
                                            isSelected = isSelected,
                                            onSelect = { viewModel.toggleNodeSelection(node.path) },
                                            onClick = {
                                                if (uiState.isSelectionMode) {
                                                    viewModel.toggleNodeSelection(node.path)
                                                } else {
                                                    val ioFile = java.io.File(node.path)
                                                    previewingFile = com.example.domain.model.MediaFile(
                                                        path = node.path,
                                                        name = node.name,
                                                        sizeBytes = node.bytes,
                                                        modifiedMs = node.modifiedMs,
                                                        category = com.example.domain.model.MediaCategory.OTHER,
                                                        extension = ioFile.extension,
                                                        mime = null
                                                    )
                                                }
                                            },
                                            onLongClick = {
                                                viewModel.toggleNodeSelection(node.path)
                                            }
                                        )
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
                    modifier = Modifier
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
                            val activePreview = previewingFile
                            if (activePreview != null) {
                                SafaiCard(tonal = true, modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Quick Preview",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = { previewingFile = null },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                                        }
                                    }
                                    FilePreviewContent(
                                        file = activePreview,
                                        onOpen = {
                                            val res = com.example.core.SafeFileActions.openFile(context, java.io.File(activePreview.path), activePreview.mime, appContainer.diagnosticsLogger)
                                            if (!res.success && res.message != null) onShowSnackbar(res.message)
                                        },
                                        onShare = {
                                            val res = com.example.core.SafeFileActions.shareFile(context, java.io.File(activePreview.path), activePreview.mime, appContainer.diagnosticsLogger)
                                            if (!res.success && res.message != null) onShowSnackbar(res.message)
                                        },
                                        onRename = { newName ->
                                            viewModel.renameNode(activePreview.path, newName, onShowSnackbar)
                                            previewingFile = null
                                        },
                                        onMoveToTrash = {
                                            viewModel.moveNodesToTrashWithIds(listOf(activePreview.path)) { count, ids ->
                                                previewingFile = null
                                                if (count > 0 && ids.isNotEmpty()) {
                                                    onShowSnackbarWithAction("Moved ${activePreview.name} to Recycle Bin", "Undo") {
                                                        viewModel.undoTrash(ids) { restored ->
                                                            onShowSnackbar("Restored $restored item(s)")
                                                        }
                                                    }
                                                } else {
                                                    onShowSnackbar("Moved ${activePreview.name} to Recycle Bin")
                                                }
                                            }
                                        },
                                        onSecureShred = {
                                            coroutineScope.launch {
                                                val res = appContainer.secureShredder.shredFiles(listOf(activePreview), passes = 2)
                                                if (res.shreddedCount > 0) {
                                                    previewingFile = null
                                                    appContainer.statsRepository.refresh()
                                                    viewModel.analyze()
                                                    onShowSnackbar("Securely shredded ${activePreview.name}")
                                                } else {
                                                    onShowSnackbar(res.failures.firstOrNull() ?: "Could not shred ${activePreview.name}")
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

        if (showConfirmTrashDialog) {
            val selectedNodes = uiState.index?.listing(uiState.currentPath, StorageSort.SIZE)?.filter { it.path in uiState.selectedNodes } ?: emptyList()
            val totalBytes = selectedNodes.sumOf { it.bytes }
            AlertDialog(
                onDismissRequest = { showConfirmTrashDialog = false },
                icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Move to Recycle Bin?") },
                text = {
                    Text(
                        "Move ${uiState.selectedNodes.size} selected item(s) (${Formatters.formatBytes(totalBytes)}) to the Recycle Bin? You can restore them anytime within 30 days."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showConfirmTrashDialog = false
                            viewModel.moveSelectedToTrashWithIds { count, ids ->
                                val msg = "Moved $count item(s) to Recycle Bin"
                                if (ids.isNotEmpty()) {
                                    onShowSnackbarWithAction(msg, "Undo") {
                                        viewModel.undoTrash(ids) { restored ->
                                            onShowSnackbar("Restored $restored item(s)")
                                        }
                                    }
                                } else {
                                    onShowSnackbar(msg)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Move to Trash")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmTrashDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }

    guardReport?.let { report ->
        PreScanGuardDialog(
            report = report,
            onGrantStorage = {
                guardReport = null
                val res = com.example.core.SafeFileActions.openSystemIntent(
                    context = context,
                    primaryIntent = StorageAccess.allFilesIntent(context),
                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                    diagnostics = appContainer.diagnosticsLogger,
                    errorMessage = "Could not open storage permission settings"
                )
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onContinueAnyway = {
                guardReport = null
                viewModel.analyze()
            },
            onDismiss = { guardReport = null }
        )
    }

    if (!(isWide && selectedTab == 2)) {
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
                viewModel.renameNode(file.path, newName, onShowSnackbar)
            },
            onMoveToTrash = {
                viewModel.moveNodesToTrashWithIds(listOf(file.path)) { count, ids ->
                    if (count > 0 && ids.isNotEmpty()) {
                        onShowSnackbarWithAction("Moved ${file.name} to Recycle Bin", "Undo") {
                            viewModel.undoTrash(ids) { restored ->
                                onShowSnackbar("Restored $restored item(s)")
                            }
                        }
                    } else {
                        onShowSnackbar("Moved ${file.name} to Recycle Bin")
                    }
                }
            },
            onSecureShred = {
                coroutineScope.launch {
                    val res = appContainer.secureShredder.shredFiles(listOf(file), passes = 2)
                    if (res.shreddedCount > 0) {
                        appContainer.statsRepository.refresh()
                        viewModel.analyze()
                        onShowSnackbar("Securely shredded ${file.name}")
                    } else {
                        onShowSnackbar(res.failures.firstOrNull() ?: "Could not shred ${file.name}")
                    }
                }
            }
        )
        }
    }

    if (showExplorerDrawer) {
        val startDir = if (uiState.currentPath.isNotBlank()) {
            java.io.File(uiState.currentPath)
        } else {
            Environment.getExternalStorageDirectory()
        }
        FileExplorerDrawer(
            initialDirectory = startDir,
            preselectedPaths = uiState.selectedNodes,
            initialMoveMode = drawerInitialMoveMode,
            onDismiss = {
                showExplorerDrawer = false
                drawerInitialMoveMode = false
            },
            onShareFiles = { files ->
                val res = com.example.core.SafeFileActions.shareFiles(context, files, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onMoveFiles = { paths, targetDir ->
                viewModel.moveFilesToDirectory(paths, targetDir) { result ->
                    val movedCount = result.movedPairs.size
                    if (movedCount > 0) {
                        onShowSnackbarWithAction(
                            "Moved $movedCount file(s) to ${targetDir.name}",
                            "Undo"
                        ) {
                            viewModel.undoMove(result.movedPairs) { restored ->
                                onShowSnackbar("Restored $restored file(s) back")
                            }
                        }
                    } else if (result.failed.isNotEmpty()) {
                        onShowSnackbar(result.failed.first())
                    }
                }
            },
            onTrashPaths = { paths ->
                viewModel.moveNodesToTrashWithIds(paths) { count, ids ->
                    if (count > 0 && ids.isNotEmpty()) {
                        onShowSnackbarWithAction("Moved $count item(s) to Recycle Bin", "Undo") {
                            viewModel.undoTrash(ids) { restored ->
                                onShowSnackbar("Restored $restored item(s)")
                            }
                        }
                    }
                }
            },
            onOpenFile = { ioFile ->
                val res = com.example.core.SafeFileActions.openFile(context, ioFile, null, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StorageNodeRow(
    node: StorageNode,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val barWidthFraction by animateFloatAsState(
        targetValue = node.fractionOfParent.coerceIn(0f, 1f),
        label = "storage_bar"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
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

            // Proportional Bar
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
