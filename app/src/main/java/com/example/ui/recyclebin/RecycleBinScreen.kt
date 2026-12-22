package com.example.ui.recyclebin

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.data.db.RecycleBinEntity
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun RecycleBinScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenHistory: (() -> Unit)? = null,
    onOpenDiagnostics: () -> Unit = {},
    viewModel: RecycleBinViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            RecycleBinViewModel(
                recycleBinDao = c.database.recycleBinDao(),
                recycleBinManager = c.recycleBinManager,
                settingsRepository = c.settingsRepository,
                diagnostics = c.diagnosticsLogger,
                safeCleanupUseCase = c.safeCleanupUseCase,
                stringResolver = c.stringResolver
            )
        })
    }
) {
    val appContainer = LocalAppContainer.current
    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(
        initialValue = com.example.data.settings.AppSettings()
    )
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    var showEmptyConfirm by rememberSaveable { mutableStateOf(false) }
    var showDeleteForeverConfirm by rememberSaveable { mutableStateOf(false) }
    var pendingExportIdsCsv by rememberSaveable { mutableStateOf<String?>(null) }

    val zipExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val pendingExportIds = pendingExportIdsCsv
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            ?.takeIf { it.isNotEmpty() }
        if (uri != null) {
            viewModel.exportToZip(uri, pendingExportIds) { count, bytes ->
                if (count > 0) {
                    onShowSnackbar("Archived $count file(s) (${Formatters.formatBytes(bytes)}) to ZIP")
                } else {
                    onShowSnackbar("Failed to export Recycle Bin archive")
                }
            }
        }
        pendingExportIdsCsv = null
    }

    BackHandler(onBack = onNavigateBack)

    SafaiScreenScaffold(
        title = stringResource(R.string.recycle_bin_title),
        subtitle = if (uiState.totalCount > 0) "${uiState.totalCount} files · ${Formatters.formatBytes(uiState.totalBytes)}" else null,
        onNavigateBack = onNavigateBack,
        overflowActions = buildList {
            if (onOpenHistory != null) {
                add(
                    TopBarOverflowAction(
                        id = "recycle_bin_history",
                        label = "Cleanup Timeline",
                        icon = Icons.Rounded.History,
                        onClick = onOpenHistory
                    )
                )
            }
            if (uiState.items.isNotEmpty()) {
                add(
                    TopBarOverflowAction(
                        id = "export_recycle_zip",
                        label = if (uiState.isExporting) "Exporting ZIP…" else "Export ZIP Archive",
                        icon = Icons.Rounded.FolderZip,
                        enabled = !uiState.isExporting,
                        onClick = {
                            pendingExportIdsCsv = if (uiState.isSelectionMode) {
                                uiState.selectedIds.joinToString(",")
                            } else {
                                null
                            }
                            zipExportLauncher.launch("safai_recycle_bin_${System.currentTimeMillis()}.zip")
                        }
                    )
                )
                add(
                    TopBarOverflowAction(
                        id = "empty_recycle_bin",
                        label = "Empty Recycle Bin",
                        icon = Icons.Rounded.DeleteForever,
                        isDestructive = true,
                        onClick = { showEmptyConfirm = true }
                    )
                )
            }
        },
        actions = {
            if (uiState.isExporting) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = Spacing.xs)
                        .size(20.dp),
                    strokeWidth = 2.dp
                )
            }
        },
        error = errorState,
        onRetryError = { viewModel.clearError() },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier
    ) { contentModifier ->
        Box(modifier = contentModifier) {
            if (uiState.items.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.DeleteOutline,
                    illustrationRes = R.drawable.img_empty_clean,
                    title = stringResource(R.string.recycle_bin_empty_title),
                    message = stringResource(R.string.recycle_bin_empty_desc),
                    actionLabel = "Back to Home",
                    onAction = onNavigateBack,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val catOptions = remember(uiState.items) {
                    buildList<QuickFilterOption<MediaCategory?>> {
                        add(QuickFilterOption(null, "All", uiState.items.size))
                        listOf(
                            MediaCategory.IMAGE to "Photos",
                            MediaCategory.AUDIO to "Audio",
                            MediaCategory.VIDEO to "Videos",
                            MediaCategory.DOCUMENT to "Docs",
                            MediaCategory.APK to "APKs"
                        ).forEach { (cat, label) ->
                            val c = uiState.items.count { it.category == cat.name }
                            if (c > 0 || uiState.selectedCategory == cat) {
                                add(QuickFilterOption(cat, label, c))
                            }
                        }
                    }
                }

                val controlsPaneContent: @Composable () -> Unit = {
                    SafaiCard(tonal = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${uiState.totalCount} files · ${Formatters.formatBytes(uiState.totalBytes)}",
                                    style = MonoMetricStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Auto-deleted after ${uiState.retentionDays} days",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconBadge(
                                icon = Icons.Rounded.DeleteOutline,
                                tint = Danger,
                                size = 48.dp
                            )
                        }
                    }

                    UnifiedFilterBar(
                        options = catOptions,
                        selectedId = uiState.selectedCategory,
                        onSelect = { viewModel.setCategoryFilter(it) },
                        showReset = uiState.selectedCategory != null,
                        onReset = { viewModel.resetFilters() }
                    )

                    SmartTipBanner(
                        visible = "tip_recycle_zip" !in settings.dismissedTips,
                        title = "Safety Backup · Export ZIP",
                        message = "Tap the ZIP folder icon above to archive trashed files before permanently freeing space.",
                        onDismiss = {
                            coroutineScope.launch {
                                appContainer.settingsRepository.update {
                                    it.copy(dismissedTips = it.dismissedTips + "tip_recycle_zip")
                                }
                            }
                        }
                    )

                    if (uiState.isSelectionMode) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Text(
                                text = "${uiState.selectedIds.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.restore(uiState.selectedIds.toList()) { res ->
                                            val extra = buildList {
                                                if (res.renamedConflicts > 0) add("${res.renamedConflicts} renamed")
                                                if (res.skippedConflicts > 0) add("${res.skippedConflicts} skipped")
                                                if (res.failed > 0) add("${res.failed} failed")
                                            }.joinToString(", ")
                                            val suffix = if (extra.isNotEmpty()) " ($extra)" else ""
                                            onShowSnackbar("Restored ${res.restored} file(s)$suffix")
                                        }
                                    },
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(Sizes.iconSm))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore", maxLines = 1)
                                }

                                val deleteSelectedCd = stringResource(
                                    R.string.recycle_bin_delete_selected_cd,
                                    uiState.selectedIds.size
                                )
                                DangerButton(
                                    text = "Delete Forever",
                                    onClick = {
                                        showDeleteForeverConfirm = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .semantics { contentDescription = deleteSelectedCd }
                                        .testTag("recycle_bin_delete_forever_btn")
                                )
                            }
                        }
                    }
                }

                val listPaneContent: @Composable () -> Unit = {
                    if (uiState.filteredItems.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.FilterListOff,
                            title = "No Items in Category",
                            message = "No trashed files match this category filter.",
                            actionLabel = "Reset Filter",
                            onAction = { viewModel.resetFilters() },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                            contentPadding = PaddingValues(bottom = Spacing.xxl)
                        ) {
                            items(uiState.filteredItems, key = { it.id }) { item ->
                                val isSelected = item.id in uiState.selectedIds
                                RecycleBinItemRow(
                                    item = item,
                                    retentionDays = uiState.retentionDays,
                                    isSelected = isSelected,
                                    isSelectionMode = uiState.isSelectionMode,
                                    onSelect = { viewModel.toggleSelection(item.id) },
                                    onRestore = {
                                        viewModel.restore(listOf(item.id)) {
                                            onShowSnackbar("Restored ${item.name}")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                TwoPaneSplitLayout(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = Spacing.md),
                    primaryWeight = 0.38f,
                    secondaryWeight = 0.62f,
                    primaryPane = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(end = Spacing.sm, bottom = Spacing.xl),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Spacer(Modifier.height(Spacing.xxs))
                            controlsPaneContent()
                        }
                    },
                    secondaryPane = listPaneContent,
                    compactContent = {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Spacer(Modifier.height(Spacing.xxs))
                            controlsPaneContent()
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                listPaneContent()
                            }
                        }
                    }
                )
            }
        }
    }

    if (showDeleteForeverConfirm) {
        GlassDialog(
            onDismissRequest = { showDeleteForeverConfirm = false },
            icon = Icons.Rounded.DeleteForever,
            title = "Delete Files Permanently?",
            text = {
                Text(
                    "Are you sure you want to permanently delete ${uiState.selectedIds.size} selected file(s)? This action cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteForeverConfirm = false
                        viewModel.deletePermanent(uiState.selectedIds.toList()) {
                            onShowSnackbar("Deleted selected files permanently")
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("recycle_bin_confirm_delete_btn")
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteForeverConfirm = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showEmptyConfirm) {
        GlassDialog(
            onDismissRequest = { showEmptyConfirm = false },
            icon = Icons.Rounded.DeleteForever,
            title = "Empty Recycle Bin?",
            text = {
                Text(
                    "Permanently delete all ${uiState.totalCount} files (${Formatters.formatBytes(uiState.totalBytes)})? This action cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEmptyConfirm = false
                        viewModel.emptyBin {
                            onShowSnackbar("Recycle Bin emptied")
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("recycle_bin_confirm_empty_btn")
                ) {
                    Text("Empty Bin Permanently")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEmptyConfirm = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecycleBinItemRow(
    item: RecycleBinEntity,
    retentionDays: Int,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onSelect: () -> Unit,
    onRestore: () -> Unit
) {
    val daysAgo = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - item.deletedAt).toInt()
    val daysLeft = (retentionDays - daysAgo).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .combinedClickable(
                onClick = { if (isSelectionMode) onSelect() },
                onLongClick = onSelect
            )
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (isSelectionMode) {
                val selectCd = stringResource(R.string.recycle_bin_select_item_cd, item.name)
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onSelect() },
                    modifier = Modifier.semantics { contentDescription = selectCd }
                )
            }

            val cat = runCatching { MediaCategory.valueOf(item.category) }.getOrDefault(MediaCategory.OTHER)
            val mockMediaFile = MediaFile(
                path = item.trashPath,
                name = item.name,
                sizeBytes = item.sizeBytes,
                modifiedMs = item.deletedAt,
                category = cat,
                mime = item.mime,
                extension = item.name.substringAfterLast('.', "")
            )

            ThumbnailImage(file = mockMediaFile, size = 52.dp)

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.originalPath.substringBeforeLast('/'),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatBytes(item.sizeBytes)} · $daysLeft days left",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (daysLeft <= 3) Warning else MaterialTheme.colorScheme.primary
                )
            }

            if (!isSelectionMode) {
                IconButton(onClick = onRestore, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.RestoreFromTrash,
                        contentDescription = stringResource(R.string.recycle_bin_restore_item_cd, item.name),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
