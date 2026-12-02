package com.example.ui.storage

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.storage.StorageSort
import com.example.data.storage.listing
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.Spacing
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    onNavigateToCompressor: () -> Unit = {},
    onNavigateToDuplicates: ((String?) -> Unit)? = null,
    onNavigateBack: (() -> Unit)? = null,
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
    val coroutineScope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showConfirmTrashDialog by remember { mutableStateOf(false) }
    var showExplorerDrawer by remember { mutableStateOf(false) }
    var drawerInitialMoveMode by remember { mutableStateOf(false) }
    var guardReport by remember { mutableStateOf<com.example.core.HealthGuardReport?>(null) }
    var previewingFile by remember { mutableStateOf<MediaFile?>(null) }
    val isWide = rememberIsWideLayout()
    var safGrants by remember { mutableStateOf(StorageAccess.persistedSafGrants(context)) }

    val safFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val ok = StorageAccess.persistTreeGrant(context, uri)
            safGrants = StorageAccess.persistedSafGrants(context)
            onShowSnackbar(
                if (ok) "Folder permission saved for ${StorageAccess.describeTreeUri(uri)}"
                else "Could not persist folder permission"
            )
            if (ok) viewModel.analyze()
        }
    }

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
                        if (uiState.index == null && !uiState.isAnalyzing) requestAnalyze()
                    },
                    text = { Text("Treemap", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        if (uiState.index == null && !uiState.isAnalyzing) requestAnalyze()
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
                        ) { Text("Batch Move") }
                        OutlinedButton(
                            onClick = {
                                val files = uiState.selectedNodes.map { File(it) }.filter { it.isFile }
                                val res = SafeFileActions.shareFiles(context, files, appContainer.diagnosticsLogger)
                                if (!res.success && res.message != null) onShowSnackbar(res.message)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("Batch Share") }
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
                    if (nodes.isNotEmpty()) viewModel.selectAllInCurrentPath(nodes.map { it.path })
                }
            },
            onDeleteSelection = {
                if (uiState.isSelectionMode && uiState.selectedNodes.isNotEmpty()) showConfirmTrashDialog = true
            },
            onEscape = {
                if (uiState.isSelectionMode) viewModel.clearSelection()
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
                        val res = SafeFileActions.openSystemIntent(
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
            } else {
                when (selectedTab) {
                    0 -> StorageDashboardTabContent(
                        stats = stats,
                        scanHistory = scanHistory,
                        storageDiff = storageDiff,
                        onNavigateToDuplicates = onNavigateToDuplicates,
                        onSwitchToExplorer = {
                            selectedTab = 2
                            if (uiState.index == null && !uiState.isAnalyzing) requestAnalyze()
                        },
                        onOpenDrawer = {
                            drawerInitialMoveMode = false
                            showExplorerDrawer = true
                        }
                    )
                    1 -> StorageTreemapTabContent(
                        uiState = uiState,
                        onRequestAnalyze = ::requestAnalyze,
                        onPreviewFile = { previewingFile = it },
                        onMoveNodeToTrash = { path, onDone -> viewModel.moveNodesToTrashWithIds(listOf(path), onDone) },
                        onArchiveFolder = { path, outDir, onDone -> viewModel.archiveNodeToZip(path, outDir, onDone) },
                        onUndoTrash = viewModel::undoTrash,
                        onShowSnackbar = onShowSnackbar,
                        onShowSnackbarWithAction = onShowSnackbarWithAction
                    )
                    else -> StorageExplorerTabContent(
                        context = context,
                        appContainer = appContainer,
                        coroutineScope = coroutineScope,
                        uiState = uiState,
                        safGrants = safGrants,
                        previewingFile = previewingFile,
                        onSetPreviewingFile = { previewingFile = it },
                        onRequestAnalyze = ::requestAnalyze,
                        onLaunchSafPicker = { safFolderLauncher.launch(null) },
                        onNavigateTo = viewModel::navigateTo,
                        onNavigateToBreadcrumb = viewModel::navigateToBreadcrumb,
                        onToggleNodeSelection = viewModel::toggleNodeSelection,
                        onSetNodeSelected = viewModel::setNodeSelected,
                        onRenameNode = viewModel::renameNode,
                        onMoveNodeToTrash = { path, onDone -> viewModel.moveNodesToTrashWithIds(listOf(path), onDone) },
                        onUndoTrash = viewModel::undoTrash,
                        onShowSnackbar = onShowSnackbar,
                        onShowSnackbarWithAction = onShowSnackbarWithAction
                    )
                }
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
                    Text("Move ${uiState.selectedNodes.size} selected item(s) (${Formatters.formatBytes(totalBytes)}) to the Recycle Bin? You can restore them anytime within 30 days.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showConfirmTrashDialog = false
                            viewModel.moveSelectedToTrashWithIds { count, ids ->
                                val msg = "Moved $count item(s) to Recycle Bin"
                                if (ids.isNotEmpty()) {
                                    onShowSnackbarWithAction(msg, "Undo") {
                                        viewModel.undoTrash(ids) { restored -> onShowSnackbar("Restored $restored item(s)") }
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
                    ) { Text("Move to Trash") }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmTrashDialog = false }) { Text("Cancel") }
                }
            )
        }
    }

    guardReport?.let { report ->
        PreScanGuardDialog(
            report = report,
            onGrantStorage = {
                guardReport = null
                val res = SafeFileActions.openSystemIntent(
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
                    val res = SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                },
                onShare = {
                    val res = SafeFileActions.shareFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                },
                onRename = { newName -> viewModel.renameNode(file.path, newName, onShowSnackbar) },
                onMoveToTrash = {
                    viewModel.moveNodesToTrashWithIds(listOf(file.path)) { count, ids ->
                        if (count > 0 && ids.isNotEmpty()) {
                            onShowSnackbarWithAction("Moved ${file.name} to Recycle Bin", "Undo") {
                                viewModel.undoTrash(ids) { restored -> onShowSnackbar("Restored $restored item(s)") }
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
        val startDir = if (uiState.currentPath.isNotBlank()) File(uiState.currentPath) else Environment.getExternalStorageDirectory()
        FileExplorerDrawer(
            initialDirectory = startDir,
            preselectedPaths = uiState.selectedNodes,
            initialMoveMode = drawerInitialMoveMode,
            onDismiss = {
                showExplorerDrawer = false
                drawerInitialMoveMode = false
            },
            onShareFiles = { files ->
                val res = SafeFileActions.shareFiles(context, files, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onMoveFiles = { paths, targetDir ->
                viewModel.moveFilesToDirectory(paths, targetDir) { result ->
                    val movedCount = result.movedPairs.size
                    if (movedCount > 0) {
                        onShowSnackbarWithAction("Moved $movedCount file(s) to ${targetDir.name}", "Undo") {
                            viewModel.undoMove(result.movedPairs) { restored -> onShowSnackbar("Restored $restored file(s) back") }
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
                            viewModel.undoTrash(ids) { restored -> onShowSnackbar("Restored $restored item(s)") }
                        }
                    }
                }
            },
            onOpenFile = { ioFile ->
                val res = SafeFileActions.openFile(context, ioFile, null, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            }
        )
    }
}
