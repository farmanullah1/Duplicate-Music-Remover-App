package com.example.ui.storage

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import androidx.compose.ui.text.style.TextOverflow
import com.example.ui.theme.GlassTokens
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
                safeCleanupUseCase = c.safeCleanupUseCase,
                recycleBinManager = c.recycleBinManager,
                statsRepository = c.statsRepository,
                fileRepository = c.fileRepository,
                trashUseCase = c.trashUseCase,
                diagnostics = c.diagnosticsLogger,
                computeStorageDiffUseCase = c.computeStorageDiffUseCase,
                folderZipArchiver = c.folderZipArchiver,
                ioDispatcher = c.ioDispatcher,
                stringResolver = c.stringResolver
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

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showConfirmTrashDialog by rememberSaveable { mutableStateOf(false) }
    var showExplorerDrawer by rememberSaveable { mutableStateOf(false) }
    var drawerInitialMoveMode by rememberSaveable { mutableStateOf(false) }
    var guardReport by remember { mutableStateOf<com.example.core.HealthGuardReport?>(null) }
    var previewingFile by remember { mutableStateOf<MediaFile?>(null) }
    val isWide = rememberIsWideLayout()
    var storageMode by remember { mutableStateOf(StorageAccess.mode(context)) }
    var safGrants by remember { mutableStateOf(StorageAccess.persistedSafGrants(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                storageMode = StorageAccess.mode(context)
                safGrants = StorageAccess.persistedSafGrants(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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

    val hasFullAccess = storageMode == StorageAccess.Mode.FULL

    fun openAllFilesSettings() {
        val res = SafeFileActions.openSystemIntent(
            context = context,
            primaryIntent = StorageAccess.allFilesIntent(context),
            fallbackIntent = StorageAccess.appDetailsIntent(context),
            diagnostics = appContainer.diagnosticsLogger,
            errorMessage = "Could not open storage permission settings"
        )
        if (!res.success && res.message != null) onShowSnackbar(res.message)
    }

    fun showTrashFeedback(summary: StorageTrashSummary, singleLabel: String? = null) {
        val msg = formatStorageTrashFeedback(summary, singleLabel)
        if (summary.movedCount > 0 && summary.trashIds.isNotEmpty()) {
            onShowSnackbarWithAction(msg, "Undo") {
                viewModel.undoTrash(summary.trashIds) { restored ->
                    onShowSnackbar("Restored $restored item(s)")
                }
            }
        } else {
            onShowSnackbar(msg)
        }
    }

    fun requestAnalyze() {
        val report = com.example.core.PermissionHealthGuard.inspect(context)
        if (report.level == com.example.core.HealthGuardLevel.READY ||
            report.storageMode == StorageAccess.Mode.MEDIA_ONLY
        ) {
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
        overflowActions = listOf(
            TopBarOverflowAction(
                id = "storage_explorer_drawer",
                label = "File Explorer Drawer",
                icon = Icons.Rounded.FolderOpen,
                onClick = {
                    drawerInitialMoveMode = false
                    showExplorerDrawer = true
                }
            ),
            TopBarOverflowAction(
                id = "storage_compressor",
                label = "Media Compressor",
                icon = Icons.Rounded.Speed,
                onClick = onNavigateToCompressor
            ),
            TopBarOverflowAction(
                id = "storage_sort_size",
                label = "Sort: Size (Largest first)",
                icon = Icons.AutoMirrored.Rounded.Sort,
                onClick = { viewModel.setSort(StorageSort.SIZE) }
            ),
            TopBarOverflowAction(
                id = "storage_sort_name",
                label = "Sort: Name (A-Z)",
                icon = Icons.AutoMirrored.Rounded.Sort,
                onClick = { viewModel.setSort(StorageSort.NAME) }
            ),
            TopBarOverflowAction(
                id = "storage_sort_date",
                label = "Sort: Date (Newest first)",
                icon = Icons.AutoMirrored.Rounded.Sort,
                onClick = { viewModel.setSort(StorageSort.DATE) }
            )
        ),
        actions = {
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                GlassSegmentedControl(
                    options = listOf(
                        0 to "Dashboard",
                        1 to "Treemap",
                        2 to "Explorer"
                    ),
                    selectedId = selectedTab,
                    onSelect = { tab ->
                        selectedTab = tab
                        if (tab > 0 && hasFullAccess && uiState.index == null && !uiState.isAnalyzing) {
                            requestAnalyze()
                        }
                    },
                    modifier = Modifier.testTag("storage_segmented_tabs")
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
                            .padding(horizontal = Spacing.md, vertical = Spacing.xxs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                drawerInitialMoveMode = true
                                showExplorerDrawer = true
                            },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Batch Move", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        OutlinedButton(
                            onClick = {
                                val files = uiState.selectedNodes.map { File(it) }.filter { it.isFile }
                                val res = SafeFileActions.shareFiles(context, files, appContainer.diagnosticsLogger)
                                if (!res.success && res.message != null) onShowSnackbar(res.message)
                            },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Batch Share", maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
            when (selectedTab) {
                0 -> {
                    if (!hasFullAccess) {
                        SafaiCard(
                            tonal = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                                .testTag("storage_scoped_dashboard_banner")
                        ) {
                            Text(
                                text = stringResource(R.string.storage_scoped_banner_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.storage_scoped_banner_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = Spacing.xs),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                FilledTonalButton(
                                    onClick = { safFolderLauncher.launch(null) },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("storage_choose_folder_btn")
                                ) {
                                    Text(stringResource(R.string.storage_choose_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = ::openAllFilesSettings,
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("storage_optional_all_files_btn")
                                ) {
                                    Text(stringResource(R.string.storage_all_files_optional), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    StorageDashboardTabContent(
                        stats = stats,
                        scanHistory = scanHistory,
                        storageDiff = storageDiff,
                        onNavigateToDuplicates = onNavigateToDuplicates,
                        onSwitchToExplorer = {
                            selectedTab = 2
                            if (hasFullAccess && uiState.index == null && !uiState.isAnalyzing) requestAnalyze()
                        },
                        onOpenDrawer = {
                            drawerInitialMoveMode = false
                            showExplorerDrawer = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                1 -> {
                    if (!hasFullAccess && uiState.index == null && !uiState.isAnalyzing) {
                        ScopedStorageExplorerPrompt(
                            safGrantCount = safGrants.size,
                            onChooseFolder = { safFolderLauncher.launch(null) },
                            onGrantAllFiles = ::openAllFilesSettings,
                            onAnalyzeAvailable = ::requestAnalyze,
                            modifier = Modifier.padding(Spacing.md)
                        )
                    } else {
                        StorageTreemapTabContent(
                            uiState = uiState,
                            onRequestAnalyze = ::requestAnalyze,
                            onPreviewFile = { previewingFile = it },
                            onMoveNodeToTrash = { path, onDone ->
                                viewModel.moveNodesToTrashDetailed(listOf(path), onFinished = onDone)
                            },
                            onArchiveFolder = { path, outDir, onDone -> viewModel.archiveNodeToZip(path, outDir, onDone) },
                            onUndoTrash = viewModel::undoTrash,
                            onShowSnackbar = onShowSnackbar,
                            onShowSnackbarWithAction = onShowSnackbarWithAction
                        )
                    }
                }
                else -> {
                    if (!hasFullAccess && uiState.index == null && !uiState.isAnalyzing) {
                        ScopedStorageExplorerPrompt(
                            safGrantCount = safGrants.size,
                            onChooseFolder = { safFolderLauncher.launch(null) },
                            onGrantAllFiles = ::openAllFilesSettings,
                            onAnalyzeAvailable = ::requestAnalyze,
                            modifier = Modifier.padding(Spacing.md)
                        )
                    } else {
                        StorageExplorerTabContent(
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
                            onMoveNodeToTrash = { path, onDone ->
                                viewModel.moveNodesToTrashDetailed(listOf(path), onFinished = onDone)
                            },
                            onUndoTrash = viewModel::undoTrash,
                            onShowSnackbar = onShowSnackbar,
                            onShowSnackbarWithAction = onShowSnackbarWithAction
                        )
                    }
                }
            }
        }

        if (showConfirmTrashDialog) {
            val selectedNodes = uiState.index?.listing(uiState.currentPath, StorageSort.SIZE)?.filter { it.path in uiState.selectedNodes } ?: emptyList()
            val totalBytes = selectedNodes.sumOf { it.bytes }
            GlassDialog(
                onDismissRequest = { showConfirmTrashDialog = false },
                icon = Icons.Rounded.DeleteSweep,
                title = "Move to Recycle Bin?",
                text = {
                    Text("Move ${uiState.selectedNodes.size} selected item(s) (${Formatters.formatBytes(totalBytes)}) to the Recycle Bin? You can restore them anytime within 30 days.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showConfirmTrashDialog = false
                            viewModel.moveSelectedToTrashDetailed { summary ->
                                showTrashFeedback(summary)
                            }
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = "Move ${uiState.selectedNodes.size} selected items to Recycle Bin"
                            }
                            .testTag("storage_confirm_trash_btn"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) { Text("Move to Trash") }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showConfirmTrashDialog = false },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Cancel") }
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
                    val res = SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, uriString = file.uri)
                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                },
                onShare = {
                    val res = SafeFileActions.shareFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, uriString = file.uri)
                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                },
                onRename = { newName -> viewModel.renameNode(file.path, newName, onShowSnackbar) },
                onMoveToTrash = {
                    viewModel.moveNodesToTrashDetailed(listOf(file.path)) { summary ->
                        showTrashFeedback(summary, singleLabel = file.name)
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
            File(uiState.currentPath)
        } else {
            StorageAccess.primaryExternalRoot(context) ?: context.filesDir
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
                viewModel.moveNodesToTrashDetailed(paths) { summary ->
                    showTrashFeedback(summary)
                }
            },
            onOpenFile = { ioFile ->
                val res = SafeFileActions.openFile(context, ioFile, null, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            }
        )
    }
}

internal fun formatStorageTrashFeedback(summary: StorageTrashSummary, singleLabel: String? = null): String {
    if (summary.isDuplicateOperation) return "Cleanup request already processed"
    if (summary.movedCount > 0) {
        val base = if (singleLabel != null && summary.movedCount == 1) {
            "Moved $singleLabel to Recycle Bin"
        } else {
            "Moved ${summary.movedCount} item(s) to Recycle Bin"
        }
        val notes = buildList {
            if (summary.blockedProtectedCount > 0) add("${summary.blockedProtectedCount} protected skipped")
            if (summary.skippedGroupGuardCount > 0) add("${summary.skippedGroupGuardCount} duplicate keeper(s) kept")
            if (summary.failedCount > 0) add("${summary.failedCount} failed")
        }
        return if (notes.isEmpty()) base else "$base · ${notes.joinToString(", ")}"
    }
    return when {
        summary.blockedProtectedCount > 0 ->
            "Blocked: ${summary.blockedProtectedCount} item(s) in protected folders"
        summary.skippedGroupGuardCount > 0 ->
            "Kept at least one copy in a duplicate group"
        summary.firstFailure != null ->
            summary.firstFailure
        else ->
            "No items were moved to Recycle Bin"
    }
}

@Composable
private fun ScopedStorageExplorerPrompt(
    safGrantCount: Int,
    onChooseFolder: () -> Unit,
    onGrantAllFiles: () -> Unit,
    onAnalyzeAvailable: () -> Unit,
    modifier: Modifier = Modifier
) {
    SafaiCard(
        tonal = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("storage_explorer_scoped_prompt")
    ) {
        Text(
            text = stringResource(R.string.storage_explorer_scoped_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.storage_explorer_scoped_desc, safGrantCount),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Spacing.sm))
        PrimaryButton(
            text = stringResource(R.string.storage_choose_folder),
            onClick = onChooseFolder,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("storage_explorer_pick_folder_btn")
        )
        Spacer(Modifier.height(Spacing.xs))
        FilledTonalButton(
            onClick = onAnalyzeAvailable,
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("storage_explorer_analyze_available_btn")
        ) {
            Text(stringResource(R.string.storage_analyze_available))
        }
        Spacer(Modifier.height(Spacing.xs))
        OutlinedButton(
            onClick = onGrantAllFiles,
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("storage_explorer_all_files_optional_btn")
        ) {
            Text(stringResource(R.string.storage_all_files_optional))
        }
    }
}
