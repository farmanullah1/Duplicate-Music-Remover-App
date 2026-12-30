package com.example.ui.inspector

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ApkInspectorScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ApkInspectorViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            ApkInspectorViewModel(
                inspector = c.apkAndDownloadInspector,
                settingsRepository = c.settingsRepository,
                trashUseCase = c.trashUseCase,
                statsRepository = c.statsRepository,
                diagnostics = c.diagnosticsLogger,
                vaultRepository = c.vaultRepository,
                cleanupHistoryRepository = c.cleanupHistoryRepository,
                safeCleanupUseCase = c.safeCleanupUseCase
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val haptics = rememberSafaiHaptics()
    val isWide = rememberIsWideLayout()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val ageFilter by viewModel.ageFilter.collectAsStateWithLifecycle()
    val selectedPaths by viewModel.selectedPaths.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    var showTrashConfirm by remember { mutableStateOf(false) }
    var guardReport by remember { mutableStateOf<HealthGuardReport?>(null) }
    var focusedFile by remember { mutableStateOf<MediaFile?>(null) }
    var showPreviewSheet by remember { mutableStateOf(false) }

    fun requestRefresh() {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) {
            viewModel.refresh()
        } else {
            guardReport = report
        }
    }

    BackHandler(enabled = selectedPaths.isNotEmpty()) {
        viewModel.clearSelection()
    }

    val snap = snapshot
    val apks = snap?.apks.orEmpty()
    val oldDownloads = snap?.oldDownloads.orEmpty()

    val visibleApks = remember(apks, filter, ageFilter) {
        val base = when (filter) {
            ApkInspectorFilter.ALL -> apks
            ApkInspectorFilter.DUPLICATE_VERSIONS -> apks.filter { it.isSupersededDuplicate }
            ApkInspectorFilter.ALREADY_INSTALLED -> apks.filter {
                it.installRelation == com.example.data.inspector.ApkInstallRelation.SAME_VERSION ||
                    it.installRelation == com.example.data.inspector.ApkInstallRelation.OLDER_THAN_INSTALLED
            }
            ApkInspectorFilter.HIGH_RISK -> apks.filter { it.riskLevel == com.example.data.inspector.ApkRiskLevel.HIGH }
            ApkInspectorFilter.CORRUPT -> apks.filter { it.isCorrupt }
            ApkInspectorFilter.OLD_DOWNLOADS,
            ApkInspectorFilter.ARCHIVES,
            ApkInspectorFilter.DUPLICATE_DOWNLOADS -> emptyList()
        }
        base.filter { it.ageDays >= ageFilter.minDays }
    }
    val visibleDownloads = remember(oldDownloads, filter, ageFilter) {
        val base = when (filter) {
            ApkInspectorFilter.ALL, ApkInspectorFilter.OLD_DOWNLOADS -> oldDownloads
            ApkInspectorFilter.ARCHIVES -> oldDownloads.filter { it.isArchive }
            ApkInspectorFilter.DUPLICATE_DOWNLOADS -> oldDownloads.filter { it.isDuplicateDownload }
            else -> emptyList()
        }
        base.filter { it.ageDays >= ageFilter.minDays }
    }
    val visibleAllPaths = remember(visibleApks, visibleDownloads) {
        visibleApks.map { it.path } + visibleDownloads.map { it.path }
    }

    LaunchedEffect(visibleApks, visibleDownloads) {
        val allVisible = visibleApks.map { it.toMediaFile() } + visibleDownloads.map { it.toMediaFile() }
        if (focusedFile == null || allVisible.none { it.path == focusedFile?.path }) {
            focusedFile = allVisible.firstOrNull()
        }
    }

    SafaiScreenScaffold(
        title = "Downloads & Archives",
        subtitle = snapshot?.let { s -> "${s.apks.size} APKs · ${s.oldDownloads.size} downloads & archives" },
        onNavigateBack = onNavigateBack,
        actions = {
            IconButton(
                onClick = {
                    haptics.tap()
                    requestRefresh()
                },
                enabled = !isLoading,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("apk_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Rescan APKs and downloads")
            }
        },
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            requestRefresh()
        },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        bottomBar = if (selectedPaths.isNotEmpty()) {
            {
                val allSelectedBytes = remember(snapshot, selectedPaths) {
                    val snapNow = snapshot ?: return@remember 0L
                    val apkBytes = snapNow.apks.filter { it.path in selectedPaths }.sumOf { it.sizeBytes }
                    val dlBytes = snapNow.oldDownloads.filter { it.path in selectedPaths }.sumOf { it.sizeBytes }
                    apkBytes + dlBytes
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md),
                        horizontalArrangement = Arrangement.End
                    ) {
                        FilledTonalButton(
                            onClick = {
                                haptics.confirm()
                                viewModel.lockSelectedInVault { onShowSnackbar(it) }
                            },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("downloads_lock_vault_btn")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Move to Private Vault (${selectedPaths.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    SelectionBottomBar(
                        count = selectedPaths.size,
                        size = allSelectedBytes,
                        onClear = { viewModel.clearSelection() },
                        onDelete = { showTrashConfirm = true },
                        label = "To Trash"
                    )
                }
            }
        } else null,
        modifier = modifier.safaiKeyboardShortcuts(
            onSelectAll = {
                if (visibleAllPaths.isNotEmpty()) {
                    viewModel.selectAllVisible(visibleAllPaths)
                }
            },
            onDeleteSelection = {
                if (selectedPaths.isNotEmpty()) {
                    showTrashConfirm = true
                }
            },
            onEscape = {
                if (showPreviewSheet) {
                    showPreviewSheet = false
                } else if (selectedPaths.isNotEmpty()) {
                    viewModel.clearSelection()
                }
            }
        )
    ) { contentModifier ->
        Box(modifier = contentModifier) {
            if (isLoading && snap == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.w22_inspecting_downloads_archive_d0653),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val filterOptions = remember(apks, oldDownloads) {
                    listOf(
                        QuickFilterOption(ApkInspectorFilter.ALL, "All", apks.size + oldDownloads.size),
                        QuickFilterOption(ApkInspectorFilter.OLD_DOWNLOADS, "Downloads", oldDownloads.size),
                        QuickFilterOption(ApkInspectorFilter.ARCHIVES, "Archives", oldDownloads.count { it.isArchive }),
                        QuickFilterOption(ApkInspectorFilter.DUPLICATE_DOWNLOADS, "Duplicates", oldDownloads.count { it.isDuplicateDownload }),
                        QuickFilterOption(ApkInspectorFilter.DUPLICATE_VERSIONS, "Old APKs", apks.count { it.isSupersededDuplicate }),
                        QuickFilterOption(ApkInspectorFilter.ALREADY_INSTALLED, "Installed", apks.count {
                            it.installRelation == com.example.data.inspector.ApkInstallRelation.SAME_VERSION ||
                                it.installRelation == com.example.data.inspector.ApkInstallRelation.OLDER_THAN_INSTALLED
                        }),
                        QuickFilterOption(ApkInspectorFilter.HIGH_RISK, "High Risk", apks.count {
                            it.riskLevel == com.example.data.inspector.ApkRiskLevel.HIGH
                        }),
                        QuickFilterOption(ApkInspectorFilter.CORRUPT, "Corrupt", apks.count { it.isCorrupt })
                    )
                }
                val ageOptions = remember {
                    DownloadAgeFilter.entries.map { QuickFilterOption(it, it.label) }
                }

                val summaryHero: @Composable () -> Unit = {
                    if (snap != null && (apks.isNotEmpty() || oldDownloads.isNotEmpty())) {
                        val autoCount = apks.count { it.isSupersededDuplicate || it.isCorrupt } +
                            oldDownloads.count { it.isDuplicateDownload }
                        ApkSummaryHero(
                            snapshot = snap,
                            autoCount = autoCount,
                            onPickSafe = {
                                haptics.snap()
                                viewModel.selectAllSupersededAndCorrupt()
                                onShowSnackbar("Selected $autoCount duplicate/old installer & download items")
                            }
                        )
                    }
                }
                val cacheWatchCard: @Composable () -> Unit = {
                    AppCacheWatchCompactCard(
                        onShowSnackbar = onShowSnackbar,
                        diagnostics = appContainer.diagnosticsLogger
                    )
                }

                val listPane: @Composable () -> Unit = {
                    if (visibleApks.isEmpty() && visibleDownloads.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.InstallMobile,
                            illustrationRes = R.drawable.img_empty_history,
                            title = "Nothing to Clean Here",
                            message = if (apks.isEmpty() && oldDownloads.isEmpty()) {
                                "No leftover APK installers or stale downloads were found in your storage."
                            } else {
                                "No files match the selected filter."
                            },
                            actionLabel = "Scan Again",
                            onAction = { viewModel.refresh() },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val listState = rememberLazyListState()
                        val flatKeys = remember(visibleApks, visibleDownloads) {
                            buildList<String?> {
                                if (visibleApks.isNotEmpty()) {
                                    add(null)
                                    visibleApks.forEach { add(it.path) }
                                }
                                if (visibleDownloads.isNotEmpty()) {
                                    add(null)
                                    visibleDownloads.forEach { add(it.path) }
                                }
                            }
                        }
                        fun handleIgnoreFolder(filePath: String) {
                            val folderPath = File(filePath).parent ?: return
                            val folderLabel = File(folderPath).name.ifBlank { folderPath }
                            viewModel.ignoreFolder(folderPath) {
                                onShowSnackbarWithAction(
                                    "Ignored \"$folderLabel\" from future scans",
                                    "Undo"
                                ) {
                                    viewModel.undoIgnoreFolder(folderPath)
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .dragMultiselect(
                                        listState = listState,
                                        keyAtListIndex = { idx -> flatKeys.getOrNull(idx) },
                                        isSelected = { key -> key in selectedPaths },
                                        onSetSelected = { key, selected -> viewModel.setSelected(key, selected) },
                                        onTick = { haptics.tap() }
                                    ),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                                contentPadding = PaddingValues(
                                    bottom = if (selectedPaths.isNotEmpty()) 136.dp else Spacing.xxl
                                )
                            ) {
                                if (visibleApks.isNotEmpty()) {
                                    stickyHeader(key = "header_apks") {
                                        SafaiStickyHeader(
                                            title = "APK Installers",
                                            count = visibleApks.size
                                        )
                                    }
                                    items(visibleApks, key = { "apk_${it.path}" }) { item ->
                                        ApkInspectRow(
                                            item = item,
                                            selected = item.path in selectedPaths,
                                            onToggle = {
                                                haptics.tap()
                                                viewModel.toggleSelection(item.path)
                                            },
                                            onPreview = {
                                                focusedFile = item.toMediaFile()
                                                if (!isWide) showPreviewSheet = true
                                            },
                                            onIgnoreFolder = { handleIgnoreFolder(item.path) }
                                        )
                                    }
                                }

                                if (visibleDownloads.isNotEmpty()) {
                                    stickyHeader(key = "header_downloads") {
                                        SafaiStickyHeader(
                                            title = "Downloads & Archives",
                                            count = visibleDownloads.size
                                        )
                                    }
                                    items(visibleDownloads, key = { "dl_${it.path}" }) { item ->
                                        OldDownloadRow(
                                            item = item,
                                            selected = item.path in selectedPaths,
                                            onToggle = {
                                                haptics.tap()
                                                viewModel.toggleSelection(item.path)
                                            },
                                            onIgnoreFolder = { handleIgnoreFolder(item.path) },
                                            onPreview = {
                                                focusedFile = item.toMediaFile()
                                                if (!isWide) showPreviewSheet = true
                                            }
                                        )
                                    }
                                }
                            }
                            FastScrollThumb(
                                listState = listState,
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
                    primaryWeight = 0.40f,
                    secondaryWeight = 0.60f,
                    primaryPane = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(end = Spacing.sm, bottom = Spacing.xl),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            summaryHero()
                            cacheWatchCard()
                            UnifiedFilterBar(
                                options = filterOptions,
                                selectedId = filter,
                                onSelect = { viewModel.setFilter(it) },
                                showReset = filter != ApkInspectorFilter.ALL || ageFilter != DownloadAgeFilter.ANY,
                                onReset = { viewModel.resetFilter() }
                            )
                            UnifiedFilterBar(
                                options = ageOptions,
                                selectedId = ageFilter,
                                onSelect = { viewModel.setAgeFilter(it) },
                                showReset = ageFilter != DownloadAgeFilter.ANY,
                                onReset = { viewModel.setAgeFilter(DownloadAgeFilter.ANY) }
                            )
                            focusedFile?.let { file ->
                                SafaiCard(tonal = false, modifier = Modifier.testTag("downloads_tablet_preview_pane")) {
                                    FilePreviewContent(
                                        file = file,
                                        onOpen = {
                                            val outcome = SafeFileActions.openFile(context, File(file.path), file.mime ?: "*/*", appContainer.diagnosticsLogger, uriString = file.uri)
                                            if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
                                        },
                                        onShare = {
                                            val outcome = SafeFileActions.shareFiles(context, listOf(File(file.path)), appContainer.diagnosticsLogger)
                                            if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
                                        },
                                        onLockInVault = {
                                            viewModel.setSelected(file.path, true)
                                            viewModel.lockSelectedInVault { onShowSnackbar(it) }
                                        },
                                        onMoveToTrash = {
                                            viewModel.setSelected(file.path, true)
                                            showTrashConfirm = true
                                        }
                                    )
                                }
                            }
                        }
                    },
                    secondaryPane = listPane,
                    compactContent = {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            summaryHero()
                            cacheWatchCard()
                            UnifiedFilterBar(
                                options = filterOptions,
                                selectedId = filter,
                                onSelect = { viewModel.setFilter(it) },
                                showReset = filter != ApkInspectorFilter.ALL || ageFilter != DownloadAgeFilter.ANY,
                                onReset = { viewModel.resetFilter() }
                            )
                            UnifiedFilterBar(
                                options = ageOptions,
                                selectedId = ageFilter,
                                onSelect = { viewModel.setAgeFilter(it) },
                                showReset = ageFilter != DownloadAgeFilter.ANY,
                                onReset = { viewModel.setAgeFilter(DownloadAgeFilter.ANY) }
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                listPane()
                            }
                        }
                    }
                )
            }

            if (isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    if (showTrashConfirm) {
        ApkTrashConfirmDialog(
            count = selectedPaths.size,
            onConfirm = {
                showTrashConfirm = false
                viewModel.trashSelected { onShowSnackbar(it) }
            },
            onDismiss = { showTrashConfirm = false }
        )
    }

    guardReport?.let { report ->
        PreScanGuardDialog(
            report = report,
            onGrantStorage = {
                guardReport = null
                val outcome = SafeFileActions.openSystemIntent(
                    context = context,
                    primaryIntent = StorageAccess.allFilesIntent(context),
                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                    diagnostics = appContainer.diagnosticsLogger
                )
                if (!outcome.success && outcome.message != null) {
                    onShowSnackbar(outcome.message)
                }
            },
            onContinueAnyway = {
                guardReport = null
                viewModel.refresh()
            },
            onDismiss = { guardReport = null }
        )
    }

    summary?.let { s ->
        CleanupSummaryMilestoneSheet(
            freedThisRunBytes = s.freedBytes,
            filesCleanedCount = s.count,
            totalFreedBytes = s.totalFreedBytes,
            unlockedMilestone = s.unlockedMilestone,
            onDismiss = { viewModel.dismissSummary() }
        )
    }

    val previewFile = focusedFile
    if (showPreviewSheet && previewFile != null) {
        val file = previewFile
        FilePreviewSheet(
            file = file,
            onDismiss = { showPreviewSheet = false },
            onOpen = {
                val outcome = SafeFileActions.openFile(context, File(file.path), file.mime ?: "*/*", appContainer.diagnosticsLogger, uriString = file.uri)
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            },
            onShare = {
                val outcome = SafeFileActions.shareFiles(context, listOf(File(file.path)), appContainer.diagnosticsLogger)
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            },
            onLockInVault = {
                viewModel.setSelected(file.path, true)
                viewModel.lockSelectedInVault { onShowSnackbar(it) }
            },
            onMoveToTrash = {
                viewModel.setSelected(file.path, true)
                showTrashConfirm = true
            }
        )
    }
}
