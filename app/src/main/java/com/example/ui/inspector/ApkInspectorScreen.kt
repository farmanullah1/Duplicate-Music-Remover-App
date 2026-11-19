package com.example.ui.inspector

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.inspector.ApkInspectItem
import com.example.data.inspector.OldDownloadItem
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@Composable
fun ApkInspectorScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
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
                diagnostics = c.diagnosticsLogger
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val haptics = rememberSafaiHaptics()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val selectedPaths by viewModel.selectedPaths.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    var showTrashConfirm by remember { mutableStateOf(false) }
    var guardReport by remember { mutableStateOf<HealthGuardReport?>(null) }

    fun requestRefresh() {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) {
            viewModel.refresh()
        } else {
            guardReport = report
        }
    }

    BackHandler { onNavigateBack() }

    SafaiScreenScaffold(
        title = stringResource(R.string.apk_inspector_title),
        subtitle = snapshot?.let { snap -> "${snap.apks.size} APKs · ${snap.oldDownloads.size} old downloads" },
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
                SelectionBottomBar(
                    count = selectedPaths.size,
                    size = allSelectedBytes,
                    onClear = { viewModel.clearSelection() },
                    onDelete = { showTrashConfirm = true },
                    label = "To Trash"
                )
            }
        } else null,
        modifier = modifier
    ) { contentModifier ->
        Box(modifier = contentModifier) {
            val snap = snapshot
            val apks = snap?.apks.orEmpty()
            val oldDownloads = snap?.oldDownloads.orEmpty()

            val visibleApks = remember(apks, filter) {
                when (filter) {
                    ApkInspectorFilter.ALL -> apks
                    ApkInspectorFilter.DUPLICATE_VERSIONS -> apks.filter { it.isSupersededDuplicate }
                    ApkInspectorFilter.CORRUPT -> apks.filter { it.isCorrupt }
                    ApkInspectorFilter.OLD_DOWNLOADS -> emptyList()
                }
            }
            val visibleDownloads = remember(oldDownloads, filter) {
                when (filter) {
                    ApkInspectorFilter.ALL, ApkInspectorFilter.OLD_DOWNLOADS -> oldDownloads
                    else -> emptyList()
                }
            }

            if (isLoading && snap == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Inspecting package archives & Downloads…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val filterOptions = remember(apks, oldDownloads) {
                    listOf(
                        QuickFilterOption(ApkInspectorFilter.ALL, "All", apks.size + oldDownloads.size),
                        QuickFilterOption(ApkInspectorFilter.DUPLICATE_VERSIONS, "Old APKs", apks.count { it.isSupersededDuplicate }),
                        QuickFilterOption(ApkInspectorFilter.CORRUPT, "Corrupt", apks.count { it.isCorrupt }),
                        QuickFilterOption(ApkInspectorFilter.OLD_DOWNLOADS, "Old Downloads", oldDownloads.size)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    // Summary Hero Card
                    if (snap != null && (apks.isNotEmpty() || oldDownloads.isNotEmpty())) {
                        SafaiCard(tonal = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Installers & Downloads",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatBytes(snap.totalReclaimableBytes),
                                        style = MonoMetricStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (snap.duplicateApkBytes > 0L) {
                                        Text(
                                            text = "${Formatters.formatBytes(snap.duplicateApkBytes)} in older or corrupt APKs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Warning
                                        )
                                    }
                                }
                                val autoCount = apks.count { it.isSupersededDuplicate || it.isCorrupt }
                                if (autoCount > 0) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptics.snap()
                                            viewModel.selectAllSupersededAndCorrupt()
                                            onShowSnackbar("Selected $autoCount old or corrupt APK installers")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("apk_auto_select_btn")
                                    ) {
                                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Pick Old ($autoCount)")
                                    }
                                }
                            }
                            Spacer(Modifier.height(Spacing.xs))
                            SafetyBadgeChip(
                                text = "Archive inspection only · Selected files go to Recycle Bin",
                                tint = Success
                            )
                        }
                    }

                    UnifiedFilterBar(
                        options = filterOptions,
                        selectedId = filter,
                        onSelect = { viewModel.setFilter(it) },
                        showReset = filter != ApkInspectorFilter.ALL,
                        onReset = { viewModel.resetFilter() }
                    )

                    if (visibleApks.isEmpty() && visibleDownloads.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.InstallMobile,
                            illustrationRes = R.drawable.img_empty_clean,
                            title = "Nothing to Clean Here",
                            message = if (apks.isEmpty() && oldDownloads.isEmpty()) {
                                "No leftover APK installers or stale downloads were found in your storage."
                            } else {
                                "No files match the selected filter."
                            },
                            actionLabel = "Scan Again",
                            onAction = { viewModel.refresh() },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                            contentPadding = PaddingValues(bottom = Spacing.lg)
                        ) {
                            if (visibleApks.isNotEmpty()) {
                                item {
                                    SectionHeader(title = "APK Installers (${visibleApks.size})")
                                }
                                items(visibleApks, key = { "apk_${it.path}" }) { item ->
                                    ApkInspectRow(
                                        item = item,
                                        selected = item.path in selectedPaths,
                                        onToggle = {
                                            haptics.tap()
                                            viewModel.toggleSelection(item.path)
                                        }
                                    )
                                }
                            }

                            if (visibleDownloads.isNotEmpty()) {
                                item {
                                    Spacer(Modifier.height(Spacing.xs))
                                    SectionHeader(title = "Stale Downloads (${visibleDownloads.size})")
                                }
                                items(visibleDownloads, key = { "dl_${it.path}" }) { item ->
                                    OldDownloadRow(
                                        item = item,
                                        selected = item.path in selectedPaths,
                                        onToggle = {
                                            haptics.tap()
                                            viewModel.toggleSelection(item.path)
                                        },
                                        onOpen = {
                                            val outcome = SafeFileActions.openFile(
                                                context = context,
                                                file = File(item.path),
                                                mime = "*/*",
                                                diagnostics = appContainer.diagnosticsLogger
                                            )
                                            if (!outcome.success && outcome.message != null) {
                                                onShowSnackbar(outcome.message)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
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
        val count = selectedPaths.size
        AlertDialog(
            onDismissRequest = { showTrashConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Danger) },
            title = { Text("Move $count Installer/Download Files?") },
            text = {
                Text("Selected APK installers and old downloads will be moved to your 30-day Recycle Bin so you can restore them anytime.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTrashConfirm = false
                        viewModel.trashSelected { onShowSnackbar(it) }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Move to Recycle Bin")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTrashConfirm = false }) {
                    Text("Cancel")
                }
            }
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
}

@Composable
private fun ApkInspectRow(
    item: ApkInspectItem,
    selected: Boolean,
    onToggle: () -> Unit
) {
    val iconBitmap = remember(item.path) {
        runCatching { item.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
            .testTag("apk_item_${item.fileName}")
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })

            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = item.appLabel,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                IconBadge(
                    icon = Icons.Rounded.Android,
                    tint = if (item.isCorrupt) Danger else CatApk,
                    size = 44.dp
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.appLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (!item.versionName.isNullOrBlank()) append("v${item.versionName} · ")
                        append("${Formatters.formatBytes(item.sizeBytes)} · ${item.ageDays}d old")
                    },
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    when {
                        item.isCorrupt -> SafetyBadgeChip(
                            text = "Corrupt Archive",
                            icon = Icons.Rounded.BrokenImage,
                            tint = Danger
                        )
                        item.isSupersededDuplicate -> SafetyBadgeChip(
                            text = "Older Duplicate Version",
                            icon = Icons.Rounded.History,
                            tint = Warning
                        )
                        else -> SafetyBadgeChip(
                            text = item.packageName ?: item.fileName,
                            icon = Icons.Rounded.VerifiedUser,
                            tint = CatApk
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OldDownloadRow(
    item: OldDownloadItem,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
            IconBadge(icon = Icons.Rounded.FolderZip, tint = CatArchive, size = 44.dp)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.extension} · ${Formatters.formatBytes(item.sizeBytes)} · ${item.ageDays}d unused",
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onOpen, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open file")
            }
        }
    }
}
