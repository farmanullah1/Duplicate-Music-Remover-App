package com.example.ui.audit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.CleanupSummaryMilestoneSheet
import com.example.ui.components.EmptyState
import com.example.ui.components.FilePreviewSheet
import com.example.ui.components.ImageCurtainComparison
import com.example.ui.components.KeyboardShortcutsDialog
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.TopBarOverflowAction
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.rememberIsWideLayout
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.rememberSafaiHaptics
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PhotoAuditScreen(
    onNavigateBack: () -> Unit,
    onNavigateToScan: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    onOpenDiagnostics: () -> Unit = {},
    viewModel: PhotoAuditViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            PhotoAuditViewModel(
                scannedFileDao = c.database.scannedFileDao(),
                imageQualityDao = c.database.imageQualityDao(),
                settingsRepository = c.settingsRepository,
                trashUseCase = c.trashUseCase,
                vaultRepository = c.vaultRepository,
                statsRepository = c.statsRepository,
                diagnostics = c.diagnosticsLogger,
                exifPrivacyStripper = c.exifPrivacyStripper,
                screenshotOcrIndexer = c.screenshotOcrIndexer,
                screenshotOcrDao = c.database.screenshotOcrDao(),
                cleanupHistoryRepository = c.cleanupHistoryRepository,
                burstShotDetector = c.burstShotDetector,
                safeCleanupUseCase = c.safeCleanupUseCase,
                appContext = c.context
            )
        })
    }
) {
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val deck by viewModel.deck.collectAsStateWithLifecycle()
    val stagedTrash by viewModel.stagedTrash.collectAsStateWithLifecycle()
    val keptCount by viewModel.keptCount.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val finishSummary by viewModel.finishSummary.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val exifAuditResults by viewModel.exifAuditResults.collectAsStateWithLifecycle()
    val isExifBusy by viewModel.isExifBusy.collectAsStateWithLifecycle()
    val exifScopeLabel by viewModel.exifScopeLabel.collectAsStateWithLifecycle()
    val ocrSearchQuery by viewModel.ocrSearchQuery.collectAsStateWithLifecycle()
    val ocrProgress by viewModel.ocrProgress.collectAsStateWithLifecycle()
    val indexedOcrCount by viewModel.indexedOcrCount.collectAsStateWithLifecycle()
    val burstClusters by viewModel.burstClusters.collectAsStateWithLifecycle()
    val isBurstBusy by viewModel.isBurstBusy.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val haptics = rememberSafaiHaptics()
    val scope = rememberCoroutineScope()
    var guardReport by remember { mutableStateOf<HealthGuardReport?>(null) }
    var showCompareSheet by remember { mutableStateOf(false) }
    var showOcrSearch by remember { mutableStateOf(false) }
    var isOcrSearchFocused by remember { mutableStateOf(false) }
    var showBurstSheet by remember { mutableStateOf(false) }
    var showShortcutsDialog by remember { mutableStateOf(false) }
    val defaultCleanViewMode = com.example.ui.theme.LocalCleanViewMode.current
    var batchGridMode by rememberSaveable { mutableStateOf(defaultCleanViewMode == com.example.data.settings.CleanViewMode.GRID) }
    var batchSelectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var previewCandidate by remember { mutableStateOf<AuditCandidate?>(null) }
    val isWide = rememberIsWideLayout()

    LaunchedEffect(deck) {
        if (batchSelectedPaths.isNotEmpty()) {
            val validPaths = deck.map { it.file.path }.toSet()
            val pruned = batchSelectedPaths.intersect(validPaths)
            if (pruned.size != batchSelectedPaths.size) {
                batchSelectedPaths = pruned
            }
        }
    }

    fun requestReload() {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) viewModel.loadCandidates() else guardReport = report
    }

    val undoLabel = stringResource(R.string.dup_undo_label)
    val commitWithUndo: () -> Unit = {
        viewModel.commitStagedTrash(
            onError = onShowSnackbar,
            onTrashed = { count, freed, ids ->
                if (ids.isNotEmpty()) {
                    onShowSnackbarWithAction(
                        context.getString(R.string.photo_audit_moved_snack, count, Formatters.formatBytes(freed)),
                        undoLabel
                    ) { viewModel.undoCommittedTrash(ids) { onShowSnackbar(it) } }
                }
            }
        )
    }

    val stageBatchSelection: () -> Unit = {
        if (batchSelectedPaths.isNotEmpty()) {
            haptics.warning()
            val targets = batchSelectedPaths
            batchSelectedPaths = emptySet()
            viewModel.stageCandidates(targets) { count ->
                if (count > 0) {
                    onShowSnackbar(context.getString(R.string.photo_audit_grid_staged_snack, count))
                }
            }
        }
    }

    BackHandler {
        when {
            showShortcutsDialog -> showShortcutsDialog = false
            showBurstSheet -> showBurstSheet = false
            batchGridMode && batchSelectedPaths.isNotEmpty() -> batchSelectedPaths = emptySet()
            else -> onNavigateBack()
        }
    }

    val burstPickerLabel = stringResource(R.string.photo_audit_burst_picker, burstClusters.size)
    val ocrActionLabel = stringResource(
        if (showOcrSearch) R.string.photo_audit_ocr_hide else R.string.photo_audit_ocr_show
    )
    val ocrIndexLabel = stringResource(R.string.photo_audit_ocr_index)
    val exifStripLabel = stringResource(R.string.photo_audit_exif_strip)
    val compareNextLabel = stringResource(R.string.photo_audit_compare_next)
    val shortcutsLabel = stringResource(R.string.shortcuts_dialog_title)
    val undoCd = stringResource(R.string.photo_audit_undo_cd)

    SafaiScreenScaffold(
        title = stringResource(R.string.photo_audit_title),
        subtitle = stringResource(R.string.photo_audit_subtitle, deck.size, keptCount),
        onNavigateBack = onNavigateBack,
        overflowActions = buildList {
            if (burstClusters.isNotEmpty()) {
                add(
                    TopBarOverflowAction(
                        id = "audit_burst_picker",
                        label = burstPickerLabel,
                        icon = Icons.Rounded.BurstMode,
                        onClick = { haptics.tap(); showBurstSheet = true }
                    )
                )
            }
            add(
                TopBarOverflowAction(
                    id = "audit_ocr_search",
                    label = ocrActionLabel,
                    icon = Icons.Rounded.Search,
                    onClick = { haptics.tap(); showOcrSearch = !showOcrSearch }
                )
            )
            add(
                TopBarOverflowAction(
                    id = "audit_ocr_index",
                    label = ocrIndexLabel,
                    icon = Icons.Rounded.DocumentScanner,
                    enabled = !isLoading && ocrProgress == null,
                    onClick = {
                        haptics.tap()
                        viewModel.runOfflineOcrIndex { indexed ->
                            onShowSnackbar(
                                if (indexed > 0) context.getString(R.string.photo_audit_ocr_indexed_snack, indexed)
                                else context.getString(R.string.photo_audit_ocr_already_indexed)
                            )
                        }
                    }
                )
            )
            add(
                TopBarOverflowAction(
                    id = "audit_exif_privacy",
                    label = exifStripLabel,
                    icon = Icons.Rounded.PrivacyTip,
                    enabled = !isLoading && !isExifBusy,
                    onClick = { haptics.tap(); viewModel.inspectExifForDeck() }
                )
            )
            if (!batchGridMode && deck.size >= 2 && !isWide) {
                add(
                    TopBarOverflowAction(
                        id = "audit_compare",
                        label = compareNextLabel,
                        icon = Icons.Rounded.Compare,
                        onClick = { haptics.tap(); showCompareSheet = true }
                    )
                )
            }
            add(
                TopBarOverflowAction(
                    id = "audit_keyboard_shortcuts",
                    label = shortcutsLabel,
                    icon = Icons.Rounded.Keyboard,
                    onClick = { haptics.tap(); showShortcutsDialog = true }
                )
            )
        },
        actions = {
            if (canUndo) {
                IconButton(
                    onClick = { haptics.tap(); viewModel.undoLast() },
                    modifier = Modifier.size(48.dp).testTag("audit_undo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = undoCd)
                }
            }
        },
        error = errorState,
        onRetryError = { viewModel.clearError(); requestReload() },
        onDismissError = viewModel::clearError,
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier.safaiKeyboardShortcuts(
            onFind = { showOcrSearch = true },
            onSelectAll = if (batchGridMode && deck.isNotEmpty()) {
                { batchSelectedPaths = deck.map { it.file.path }.toSet() }
            } else null,
            onUndo = if (canUndo) {
                { haptics.tap(); viewModel.undoLast() }
            } else null,
            onDeleteSelection = if (batchGridMode && batchSelectedPaths.isNotEmpty()) {
                stageBatchSelection
            } else null,
            onEscape = {
                when {
                    showShortcutsDialog -> showShortcutsDialog = false
                    showBurstSheet -> showBurstSheet = false
                    batchGridMode && batchSelectedPaths.isNotEmpty() -> batchSelectedPaths = emptySet()
                    showOcrSearch || ocrSearchQuery.isNotBlank() -> {
                        viewModel.setOcrSearchQuery("")
                        showOcrSearch = false
                    }
                }
            },
            onShowShortcuts = { showShortcutsDialog = true },
            isTextInputActive = { isOcrSearchFocused }
        )
    ) { contentModifier ->
        val top = deck.firstOrNull()
        val next = deck.getOrNull(1)
        val modeToggleCd = stringResource(R.string.photo_audit_mode_toggle_cd)
        val renderFilterAndModeBar: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                PhotoAuditFilterAndStageBar(
                    filter = filter,
                    deckCount = deck.size,
                    indexedOcrCount = indexedOcrCount,
                    ocrProgress = ocrProgress,
                    showOcrSearch = showOcrSearch || ocrSearchQuery.isNotBlank(),
                    ocrSearchQuery = ocrSearchQuery,
                    onOcrSearchChange = viewModel::setOcrSearchQuery,
                    onOcrFocusChanged = { isOcrSearchFocused = it },
                    burstClustersCount = burstClusters.size,
                    burstReclaimableBytes = burstClusters.sumOf { it.totalReclaimableBytes },
                    onOpenBurstPicker = { showBurstSheet = true },
                    onSelectFilter = viewModel::setFilter,
                    onResetFilter = viewModel::resetFilter,
                    onStageAllFlagged = {
                        haptics.snap()
                        viewModel.stageAllFlagged { count ->
                            onShowSnackbar(
                                if (count > 0) context.getString(R.string.photo_audit_staged_flagged_snack, count)
                                else context.getString(R.string.photo_audit_no_flagged_snack)
                            )
                        }
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = modeToggleCd },
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    FilterChip(
                        selected = !batchGridMode,
                        onClick = {
                            haptics.tap()
                            batchGridMode = false
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Style, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(stringResource(R.string.photo_audit_mode_deck), maxLines = 1) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("audit_mode_deck_chip")
                    )
                    FilterChip(
                        selected = batchGridMode,
                        onClick = {
                            haptics.tap()
                            batchGridMode = true
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(stringResource(R.string.photo_audit_mode_grid), maxLines = 1) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("audit_mode_grid_chip")
                    )
                }
            }
        }

        val renderBatchGrid: @Composable (Modifier) -> Unit = { gridModifier ->
            PhotoAuditBatchGrid(
                candidates = deck,
                selectedPaths = batchSelectedPaths,
                onToggleSelect = { path ->
                    haptics.tap()
                    batchSelectedPaths = if (path in batchSelectedPaths) {
                        batchSelectedPaths - path
                    } else {
                        batchSelectedPaths + path
                    }
                },
                onSelectPaths = { paths ->
                    batchSelectedPaths = batchSelectedPaths + paths
                },
                onDragSelectTick = { haptics.tap() },
                onSelectAll = {
                    haptics.tap()
                    batchSelectedPaths = deck.map { it.file.path }.toSet()
                },
                onClearSelection = {
                    haptics.tap()
                    batchSelectedPaths = emptySet()
                },
                onStageSelected = stageBatchSelection,
                onInspectCandidate = { previewCandidate = it },
                modifier = gridModifier
            )
        }

        TwoPaneSplitLayout(
            modifier = contentModifier,
            primaryWeight = 0.56f,
            secondaryWeight = 0.44f,
            primaryPane = {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Spacer(Modifier.height(Spacing.xxs))
                    renderFilterAndModeBar()
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isLoading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            batchGridMode -> renderBatchGrid(Modifier.fillMaxSize())
                            top != null -> AuditCardView(
                                candidate = top,
                                modifier = Modifier.fillMaxSize(0.94f).clickable { previewCandidate = top }
                            )
                            else -> EmptyState(
                                icon = Icons.Rounded.AutoAwesome,
                                title = stringResource(R.string.photo_audit_deck_complete_title),
                                message = stringResource(R.string.photo_audit_deck_complete_body),
                                illustrationRes = R.drawable.img_photo_audit
                            )
                        }
                    }
                    if (!batchGridMode && top != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.swipeTop(SwipeDecision.TRASH) { onShowSnackbar(it) } },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.photo_audit_trash_btn), maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = { viewModel.swipeTop(SwipeDecision.VAULT) { onShowSnackbar(it) } },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.photo_audit_vault_btn), maxLines = 1)
                            }
                            Button(
                                onClick = { viewModel.swipeTop(SwipeDecision.KEEP) { onShowSnackbar(it) } },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.photo_audit_keep_btn), maxLines = 1)
                            }
                        }
                    }
                }
            },
            secondaryPane = {
                Column(
                    modifier = Modifier.fillMaxSize().padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    if (top != null && next != null) {
                        ImageCurtainComparison(
                            fileA = top.file,
                            fileB = next.file,
                            onOpenFile = { f ->
                                val res = SafeFileActions.openFile(context, File(f.path), f.mime, appContainer.diagnosticsLogger, uriString = f.uri)
                                if (!res.success && res.message != null) onShowSnackbar(res.message)
                            }
                        )
                    }
                    SafaiCard(tonal = true) {
                        Text(
                            text = stringResource(R.string.photo_audit_summary_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = stringResource(
                                R.string.photo_audit_staged_counts,
                                stagedTrash.size,
                                Formatters.formatBytes(stagedTrash.sumOf { it.file.sizeBytes }),
                                keptCount
                            ),
                            style = MonoMetricStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (stagedTrash.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.sm))
                            PrimaryButton(
                                text = stringResource(R.string.photo_audit_move_to_bin, stagedTrash.size),
                                onClick = commitWithUndo,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            compactContent = {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Spacer(Modifier.height(Spacing.xxs))
                    renderFilterAndModeBar()
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isLoading -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = stringResource(R.string.photo_audit_scoring_progress),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            batchGridMode -> renderBatchGrid(Modifier.fillMaxSize())
                            deck.isEmpty() -> {
                                EmptyState(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = stringResource(
                                        if (stagedTrash.isNotEmpty()) R.string.photo_audit_deck_reviewed_title
                                        else R.string.photo_audit_queue_empty_title
                                    ),
                                    message = if (stagedTrash.isNotEmpty()) {
                                        stringResource(
                                            R.string.photo_audit_staged_summary,
                                            stagedTrash.size,
                                            Formatters.formatBytes(stagedTrash.sumOf { it.file.sizeBytes })
                                        )
                                    } else {
                                        stringResource(R.string.photo_audit_queue_empty_body)
                                    },
                                    actionLabel = if (stagedTrash.isNotEmpty()) {
                                        stringResource(R.string.photo_audit_move_n_to_trash, stagedTrash.size)
                                    } else {
                                        stringResource(R.string.photo_audit_scan_storage)
                                    },
                                    onAction = {
                                        if (stagedTrash.isNotEmpty()) commitWithUndo() else onNavigateToScan()
                                    },
                                    illustrationRes = R.drawable.img_photo_audit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                SwipeableAuditCardStack(
                                    top = deck.first(),
                                    next = deck.getOrNull(1),
                                    haptics = haptics,
                                    onSwipeDecision = { decision ->
                                        viewModel.swipeTop(decision) { onShowSnackbar(it) }
                                    },
                                    onPreviewCandidate = { previewCandidate = it }
                                )
                            }
                        }
                    }

                    if (!batchGridMode && deck.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    haptics.warning()
                                    viewModel.swipeTop(SwipeDecision.TRASH) { onShowSnackbar(it) }
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Danger.copy(alpha = 0.16f),
                                    contentColor = Danger
                                ),
                                modifier = Modifier.size(60.dp).testTag("audit_trash_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.photo_audit_trash_cd),
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            FilledTonalIconButton(
                                onClick = {
                                    haptics.confirm()
                                    viewModel.swipeTop(SwipeDecision.VAULT) { onShowSnackbar(it) }
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.size(52.dp).testTag("audit_vault_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = stringResource(R.string.photo_audit_vault_cd)
                                )
                            }

                            FilledTonalIconButton(
                                onClick = {
                                    haptics.confirm()
                                    viewModel.swipeTop(SwipeDecision.KEEP) { onShowSnackbar(it) }
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Success.copy(alpha = 0.18f),
                                    contentColor = Success
                                ),
                                modifier = Modifier.size(60.dp).testTag("audit_keep_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.FavoriteBorder,
                                    contentDescription = stringResource(R.string.photo_audit_keep_cd),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    if (stagedTrash.isNotEmpty()) {
                        val stagedBytes = stagedTrash.sumOf { it.file.sizeBytes }
                        Surface(
                            shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.photo_audit_staged_for_trash, stagedTrash.size),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = Formatters.formatBytes(stagedBytes),
                                        style = MonoMetricStyle.copy(fontSize = 12.sp),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = commitWithUndo,
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_commit_btn")
                                ) {
                                    Text(stringResource(R.string.photo_audit_trash_selected), maxLines = 1)
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.height(Spacing.sm))
                    }
                }
            }
        )
    }

    if (showShortcutsDialog) {
        KeyboardShortcutsDialog(onDismiss = { showShortcutsDialog = false })
    }

    if (showCompareSheet && deck.size >= 2) {
        PhotoAuditCompareDialog(
            context = context,
            diagnostics = appContainer.diagnosticsLogger,
            first = deck[0],
            second = deck[1],
            onShowSnackbar = onShowSnackbar,
            onDismiss = { showCompareSheet = false }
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
                if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            },
            onContinueAnyway = { guardReport = null; viewModel.loadCandidates() },
            onDismiss = { guardReport = null }
        )
    }

    finishSummary?.let { summary ->
        CleanupSummaryMilestoneSheet(
            freedThisRunBytes = summary.freedBytes,
            filesCleanedCount = summary.trashedCount,
            totalFreedBytes = summary.totalFreedBytes,
            unlockedMilestone = summary.unlockedMilestone,
            onDismiss = viewModel::dismissFinishSummary
        )
    }

    exifAuditResults?.let { infos ->
        ExifPrivacyAuditDialog(
            infos = infos,
            exifScopeLabel = exifScopeLabel,
            totalScannedCount = viewModel.totalScannedCount,
            isExifBusy = isExifBusy,
            onAuditAllScanned = viewModel::inspectExifForAllScanned,
            onStripMetadata = { targetPaths ->
                viewModel.stripExifBatch(targetPaths) { res ->
                    if (res.processedCount > 0 && res.backupTrashIds.isNotEmpty()) {
                        onShowSnackbarWithAction(
                            context.getString(R.string.photo_audit_exif_stripped_snack, res.strippedTagsCount, res.processedCount),
                            context.getString(R.string.photo_audit_restore_originals)
                        ) { viewModel.undoExifBackupRestore(res.backupTrashIds) { onShowSnackbar(it) } }
                    } else {
                        onShowSnackbar(
                            context.getString(R.string.photo_audit_exif_stripped_snack, res.strippedTagsCount, res.processedCount)
                        )
                    }
                }
            },
            onDismiss = viewModel::clearExifInspection
        )
    }

    if (showBurstSheet) {
        BurstShotPickerDialog(
            clusters = burstClusters,
            isBusy = isBurstBusy,
            onDismiss = { showBurstSheet = false },
            onKeepBestAndTrashRest = { cluster ->
                haptics.warning()
                viewModel.keepBestAndTrashRest(cluster) { trashed, freed, ids, err ->
                    if (err != null && trashed == 0) {
                        onShowSnackbar(err)
                    } else if (ids.isNotEmpty()) {
                        onShowSnackbarWithAction(
                            context.getString(
                                R.string.photo_audit_burst_trashed_snack,
                                cluster.bestShot.file.name,
                                trashed,
                                Formatters.formatBytes(freed)
                            ),
                            undoLabel
                        ) { viewModel.undoCommittedTrash(ids) { onShowSnackbar(it) } }
                    } else {
                        onShowSnackbar(context.getString(R.string.photo_audit_burst_kept_sharpest))
                    }
                }
            }
        )
    }

    previewCandidate?.let { cand ->
        FilePreviewSheet(
            file = cand.file,
            ocrTextSnippet = cand.ocrText,
            ocrTags = cand.ocrTags,
            corruptReason = cand.corruptReason?.label,
            onDismiss = { previewCandidate = null },
            onOpen = {
                val res = SafeFileActions.openFile(context, File(cand.file.path), cand.file.mime, appContainer.diagnosticsLogger, uriString = cand.file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onShare = {
                val res = SafeFileActions.shareFile(context, File(cand.file.path), cand.file.mime, appContainer.diagnosticsLogger, uriString = cand.file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onLockInVault = {
                if (deck.firstOrNull()?.file?.path == cand.file.path) {
                    viewModel.swipeTop(SwipeDecision.VAULT) { onShowSnackbar(it) }
                }
            },
            onMoveToTrash = {
                if (deck.firstOrNull()?.file?.path == cand.file.path) {
                    viewModel.swipeTop(SwipeDecision.TRASH) { onShowSnackbar(it) }
                } else {
                    viewModel.stageCandidates(setOf(cand.file.path)) { count ->
                        if (count > 0) {
                            onShowSnackbar(context.getString(R.string.photo_audit_grid_staged_snack, count))
                        }
                    }
                }
            },
            onSecureShred = {
                scope.launch {
                    val res = appContainer.secureShredder.shredFiles(listOf(cand.file), passes = 2)
                    if (res.shreddedCount > 0) {
                        appContainer.statsRepository.refresh()
                        viewModel.loadCandidates()
                        onShowSnackbar(context.getString(R.string.photo_audit_shredded_snack, cand.file.name))
                    } else {
                        onShowSnackbar(
                            res.failures.firstOrNull()
                                ?: context.getString(R.string.photo_audit_shred_failed_snack, cand.file.name)
                        )
                    }
                }
            }
        )
    }
}
