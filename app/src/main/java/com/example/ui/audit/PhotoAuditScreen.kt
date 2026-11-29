package com.example.ui.audit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import androidx.compose.foundation.clickable
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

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
                burstShotDetector = c.burstShotDetector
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
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    var guardReport by remember { mutableStateOf<HealthGuardReport?>(null) }
    var showCompareSheet by remember { mutableStateOf(false) }
    var showOcrSearch by remember { mutableStateOf(false) }
    var isOcrSearchFocused by remember { mutableStateOf(false) }
    var showBurstSheet by remember { mutableStateOf(false) }
    var previewCandidate by remember { mutableStateOf<AuditCandidate?>(null) }
    val isWide = rememberIsWideLayout()

    fun requestReload() {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) {
            viewModel.loadCandidates()
        } else {
            guardReport = report
        }
    }

    val commitWithUndo: () -> Unit = {
        viewModel.commitStagedTrash(
            onError = { onShowSnackbar(it) },
            onTrashed = { count, freed, ids ->
                if (ids.isNotEmpty()) {
                    onShowSnackbarWithAction(
                        "Moved $count photo(s) (${Formatters.formatBytes(freed)}) to Recycle Bin",
                        "Undo"
                    ) {
                        viewModel.undoCommittedTrash(ids) { restoredMsg ->
                            onShowSnackbar(restoredMsg)
                        }
                    }
                }
            }
        )
    }

    BackHandler {
        if (showBurstSheet) {
            showBurstSheet = false
        } else {
            onNavigateBack()
        }
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.photo_audit_title),
        subtitle = "${deck.size} left · $keptCount kept",
        onNavigateBack = onNavigateBack,
        actions = {
            if (burstClusters.isNotEmpty()) {
                IconButton(
                    onClick = {
                        haptics.tap()
                        showBurstSheet = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("audit_burst_picker_btn")
                ) {
                    BadgedBox(
                        badge = {
                            Badge { Text("${burstClusters.size}") }
                        }
                    ) {
                        Icon(Icons.Rounded.BurstMode, contentDescription = "Burst Shot Auto-Picker")
                    }
                }
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    showOcrSearch = !showOcrSearch
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("audit_ocr_search_toggle")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search OCR text")
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    viewModel.runOfflineOcrIndex { indexed ->
                        onShowSnackbar(
                            if (indexed > 0) "Indexed offline text from $indexed screenshot(s)"
                            else "All screenshots in queue are already OCR-indexed"
                        )
                    }
                },
                enabled = !isLoading && ocrProgress == null,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("audit_ocr_index_btn")
            ) {
                Icon(Icons.Rounded.DocumentScanner, contentDescription = "Index screenshot & receipt text offline")
            }
            IconButton(
                onClick = {
                    haptics.tap()
                    viewModel.inspectExifForDeck()
                },
                enabled = !isLoading && !isExifBusy,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("audit_exif_privacy_btn")
            ) {
                Icon(Icons.Rounded.PrivacyTip, contentDescription = "Inspect & strip EXIF/GPS")
            }
            if (deck.size >= 2 && !isWide) {
                IconButton(
                    onClick = {
                        haptics.tap()
                        showCompareSheet = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("audit_compare_btn")
                ) {
                    Icon(Icons.Rounded.Compare, contentDescription = "Compare current & next photo")
                }
            }
            if (canUndo) {
                IconButton(
                    onClick = {
                        haptics.tap()
                        viewModel.undoLast()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("audit_undo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo last swipe")
                }
            }
        },
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            requestReload()
        },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier.safaiKeyboardShortcuts(
            onFind = { showOcrSearch = true },
            onEscape = {
                when {
                    showBurstSheet -> showBurstSheet = false
                    showOcrSearch || ocrSearchQuery.isNotBlank() -> {
                        viewModel.setOcrSearchQuery("")
                        showOcrSearch = false
                    }
                }
            },
            isTextInputActive = { isOcrSearchFocused }
        )
    ) { contentModifier ->
        val top = deck.firstOrNull()
        val next = deck.getOrNull(1)
        TwoPaneSplitLayout(
            modifier = contentModifier,
            primaryWeight = 0.54f,
            secondaryWeight = 0.46f,
            primaryPane = {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Spacer(Modifier.height(Spacing.xxs))
                    PhotoAuditFilterAndStageBar(
                        filter = filter,
                        deckCount = deck.size,
                        indexedOcrCount = indexedOcrCount,
                        ocrProgress = ocrProgress,
                        showOcrSearch = showOcrSearch || ocrSearchQuery.isNotBlank(),
                        ocrSearchQuery = ocrSearchQuery,
                        onOcrSearchChange = { viewModel.setOcrSearchQuery(it) },
                        onOcrFocusChanged = { isOcrSearchFocused = it },
                        burstClustersCount = burstClusters.size,
                        burstReclaimableBytes = burstClusters.sumOf { it.totalReclaimableBytes },
                        onOpenBurstPicker = { showBurstSheet = true },
                        onSelectFilter = { viewModel.setFilter(it) },
                        onResetFilter = { viewModel.resetFilter() },
                        onStageAllFlagged = {
                            haptics.snap()
                            viewModel.stageAllFlagged { count ->
                                onShowSnackbar(
                                    if (count > 0) "Staged $count flagged shot(s) for Recycle Bin"
                                    else "No blurry, dark, or receipt shots left in view"
                                )
                            }
                        }
                    )
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        } else if (top != null) {
                            AuditCardView(
                                candidate = top,
                                modifier = Modifier
                                    .fillMaxSize(0.94f)
                                    .clickable { previewCandidate = top }
                            )
                        } else {
                            EmptyState(
                                icon = Icons.Rounded.AutoAwesome,
                                title = "Deck Complete",
                                message = "Review your staged items on the right pane.",
                                illustrationRes = R.drawable.img_photo_audit
                            )
                        }
                    }
                    if (top != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.md),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            OutlinedButton(onClick = { viewModel.swipeTop(SwipeDecision.TRASH) { onShowSnackbar(it) } }) {
                                Text("Trash")
                            }
                            FilledTonalButton(onClick = { viewModel.swipeTop(SwipeDecision.VAULT) { onShowSnackbar(it) } }) {
                                Text("Vault")
                            }
                            Button(onClick = { viewModel.swipeTop(SwipeDecision.KEEP) { onShowSnackbar(it) } }) {
                                Text("Keep")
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
                                val res = SafeFileActions.openFile(context, java.io.File(f.path), f.mime, appContainer.diagnosticsLogger)
                                if (!res.success && res.message != null) onShowSnackbar(res.message)
                            }
                        )
                    }
                    SafaiCard(tonal = true) {
                        Text("Audit Queue Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = "${stagedTrash.size} staged (${Formatters.formatBytes(stagedTrash.sumOf { it.file.sizeBytes })}) · $keptCount kept",
                            style = MonoMetricStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (stagedTrash.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.sm))
                            PrimaryButton(
                                text = "Move ${stagedTrash.size} to Recycle Bin",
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
            PhotoAuditFilterAndStageBar(
                filter = filter,
                deckCount = deck.size,
                indexedOcrCount = indexedOcrCount,
                ocrProgress = ocrProgress,
                showOcrSearch = showOcrSearch || ocrSearchQuery.isNotBlank(),
                ocrSearchQuery = ocrSearchQuery,
                onOcrSearchChange = { viewModel.setOcrSearchQuery(it) },
                onOcrFocusChanged = { isOcrSearchFocused = it },
                burstClustersCount = burstClusters.size,
                burstReclaimableBytes = burstClusters.sumOf { it.totalReclaimableBytes },
                onOpenBurstPicker = { showBurstSheet = true },
                onSelectFilter = { viewModel.setFilter(it) },
                onResetFilter = { viewModel.resetFilter() },
                onStageAllFlagged = {
                    haptics.snap()
                    viewModel.stageAllFlagged { count ->
                        onShowSnackbar(
                            if (count > 0) "Staged $count flagged shot(s) for Recycle Bin"
                            else "No blurry, dark, or receipt shots left in view"
                        )
                    }
                }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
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
                                text = "Scoring photo sharpness & exposure…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    deck.isEmpty() -> {
                        EmptyState(
                            icon = Icons.Rounded.AutoAwesome,
                            title = if (stagedTrash.isNotEmpty()) "Deck Reviewed!" else "No Photos in Queue",
                            message = if (stagedTrash.isNotEmpty()) {
                                "${stagedTrash.size} photos (${Formatters.formatBytes(stagedTrash.sumOf { it.file.sizeBytes })}) staged for Recycle Bin."
                            } else {
                                "Run a scan or switch to All Photos above to audit more shots."
                            },
                            actionLabel = if (stagedTrash.isNotEmpty()) "Move ${stagedTrash.size} to Trash" else "Scan Storage",
                            onAction = {
                                if (stagedTrash.isNotEmpty()) {
                                    commitWithUndo()
                                } else {
                                    onNavigateToScan()
                                }
                            },
                            illustrationRes = R.drawable.img_photo_audit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        val top = deck.first()
                        val next = deck.getOrNull(1)

                        // Depth card underneath
                        if (next != null) {
                            AuditCardView(
                                candidate = next,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(0.88f)
                                    .graphicsLayer {
                                        scaleX = 0.94f
                                        scaleY = 0.94f
                                        translationY = 22f
                                    }
                                    .alpha(0.65f)
                            )
                        }

                        // Active draggable card
                        key(top.file.path) {
                            val offsetX = remember { Animatable(0f) }
                            val offsetY = remember { Animatable(0f) }
                            var snappedSide by remember { mutableStateOf<SwipeDecision?>(null) }

                            val dragThresholdX = 240f
                            val dragThresholdY = -200f

                            val triggerSwipe: (SwipeDecision) -> Unit = { decision ->
                                scope.launch {
                                    if (!reduce) {
                                        when (decision) {
                                            SwipeDecision.KEEP -> offsetX.animateTo(900f, tween(200))
                                            SwipeDecision.TRASH -> offsetX.animateTo(-900f, tween(200))
                                            SwipeDecision.VAULT -> offsetY.animateTo(-900f, tween(200))
                                        }
                                    }
                                    if (decision == SwipeDecision.TRASH) haptics.warning() else haptics.confirm()
                                    viewModel.swipeTop(decision) { onShowSnackbar(it) }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(0.92f)
                                    .offset {
                                        IntOffset(
                                            offsetX.value.roundToInt(),
                                            offsetY.value.roundToInt()
                                        )
                                    }
                                    .graphicsLayer {
                                        rotationZ = (offsetX.value / 28f).coerceIn(-16f, 16f)
                                    }
                                    .pointerInput(top.file.path) {
                                        detectDragGestures(
                                            onDragEnd = {
                                                val x = offsetX.value
                                                val y = offsetY.value
                                                when {
                                                    x > dragThresholdX -> triggerSwipe(SwipeDecision.KEEP)
                                                    x < -dragThresholdX -> triggerSwipe(SwipeDecision.TRASH)
                                                    y < dragThresholdY -> triggerSwipe(SwipeDecision.VAULT)
                                                    else -> scope.launch {
                                                        offsetX.animateTo(0f, Motion.springBouncy())
                                                        offsetY.animateTo(0f, Motion.springBouncy())
                                                        snappedSide = null
                                                    }
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                scope.launch {
                                                    val nx = offsetX.value + dragAmount.x
                                                    val ny = offsetY.value + dragAmount.y
                                                    offsetX.snapTo(nx)
                                                    offsetY.snapTo(ny)
                                                    val candidateSide = when {
                                                        nx > dragThresholdX -> SwipeDecision.KEEP
                                                        nx < -dragThresholdX -> SwipeDecision.TRASH
                                                        ny < dragThresholdY -> SwipeDecision.VAULT
                                                        else -> null
                                                    }
                                                    if (candidateSide != null && candidateSide != snappedSide) {
                                                        haptics.snap()
                                                    }
                                                    snappedSide = candidateSide
                                                }
                                            }
                                        )
                                    }
                                    .clickable { previewCandidate = top }
                                    .testTag("photo_audit_active_card")
                            ) {
                                AuditCardView(
                                    candidate = top,
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Swipe Stamp Overlays
                                val keepAlpha = (offsetX.value / dragThresholdX).coerceIn(0f, 1f)
                                val trashAlpha = (-offsetX.value / dragThresholdX).coerceIn(0f, 1f)
                                val vaultAlpha = (-offsetY.value / abs(dragThresholdY)).coerceIn(0f, 1f)

                                if (keepAlpha > 0.1f) {
                                    SwipeStampBadge(
                                        label = "KEEP",
                                        color = Success,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(Spacing.lg)
                                            .alpha(keepAlpha)
                                    )
                                }
                                if (trashAlpha > 0.1f) {
                                    SwipeStampBadge(
                                        label = "TRASH",
                                        color = Danger,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(Spacing.lg)
                                            .alpha(trashAlpha)
                                    )
                                }
                                if (vaultAlpha > 0.15f && keepAlpha < 0.4f && trashAlpha < 0.4f) {
                                    SwipeStampBadge(
                                        label = "PRIVATE VAULT",
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 100.dp)
                                            .alpha(vaultAlpha)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Action Controls & Staged Commit Bar
            if (deck.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.xs),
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
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Move to Trash", modifier = Modifier.size(28.dp))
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
                        Icon(Icons.Rounded.Lock, contentDescription = "Lock in Private Vault")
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
                        Icon(Icons.Rounded.FavoriteBorder, contentDescription = "Keep Photo", modifier = Modifier.size(28.dp))
                    }
                }
            }

            if (stagedTrash.isNotEmpty()) {
                val stagedBytes = stagedTrash.sumOf { it.file.sizeBytes }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.sm)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "${stagedTrash.size} staged for Trash",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = Formatters.formatBytes(stagedBytes),
                                style = MonoMetricStyle.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = commitWithUndo,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("audit_commit_btn")
                        ) {
                            Text("Trash Selected")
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

    if (showCompareSheet && deck.size >= 2) {
        AlertDialog(
            onDismissRequest = { showCompareSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Before / After Shot Compare", fontWeight = FontWeight.Bold) },
            text = {
                ImageCurtainComparison(
                    fileA = deck[0].file,
                    fileB = deck[1].file,
                    onOpenFile = { f ->
                        val res = SafeFileActions.openFile(context, java.io.File(f.path), f.mime, appContainer.diagnosticsLogger)
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { showCompareSheet = false }) { Text("Done") }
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
                viewModel.loadCandidates()
            },
            onDismiss = { guardReport = null }
        )
    }

    if (finishSummary != null) {
        val summary = finishSummary!!
        CleanupSummaryMilestoneSheet(
            freedThisRunBytes = summary.freedBytes,
            filesCleanedCount = summary.trashedCount,
            totalFreedBytes = summary.totalFreedBytes,
            unlockedMilestone = summary.unlockedMilestone,
            onDismiss = { viewModel.dismissFinishSummary() }
        )
    }

    exifAuditResults?.let { infos ->
        val gpsCount = infos.count { it.hasGps }
        val cameraCount = infos.count { it.hasCameraInfo }
        AlertDialog(
            onDismissRequest = { viewModel.clearExifInspection() },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Photo EXIF & GPS Privacy", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        text = "Scope: $exifScopeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (infos.isEmpty()) {
                        Text(
                            "No GPS location or sensitive camera EXIF metadata found in this photo scope.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Text(
                            "${infos.size} photo(s) contain embedded metadata ($gpsCount with GPS coordinates, $cameraCount with camera/device tags).",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Stripping removes GPS, timestamps & camera serial numbers while keeping pixel quality & orientation intact. Originals are backed up to Recycle Bin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!exifScopeLabel.startsWith("All Scanned") && viewModel.totalScannedCount > 60) {
                        OutlinedButton(
                            onClick = { viewModel.inspectExifForAllScanned() },
                            enabled = !isExifBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exif_scan_all_btn")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Audit All Scanned Photos (${viewModel.totalScannedCount})")
                        }
                    }
                }
            },
            confirmButton = {
                if (infos.isNotEmpty()) {
                    Button(
                        onClick = {
                            val targetPaths = infos.map { it.path }
                            viewModel.stripExifBatch(targetPaths) { res ->
                                if (res.processedCount > 0 && res.backupTrashIds.isNotEmpty()) {
                                    onShowSnackbarWithAction(
                                        "Stripped ${res.strippedTagsCount} EXIF tags from ${res.processedCount} photo(s)",
                                        "Restore Originals"
                                    ) {
                                        viewModel.undoExifBackupRestore(res.backupTrashIds) { onShowSnackbar(it) }
                                    }
                                } else {
                                    onShowSnackbar("Stripped ${res.strippedTagsCount} EXIF tags from ${res.processedCount} photo(s)")
                                }
                            }
                        },
                        modifier = Modifier.testTag("exif_strip_confirm_btn")
                    ) {
                        Text("Strip Metadata (${infos.size})")
                    }
                } else {
                    TextButton(onClick = { viewModel.clearExifInspection() }) {
                        Text("OK")
                    }
                }
            },
            dismissButton = {
                if (infos.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearExifInspection() }) {
                        Text("Cancel")
                    }
                }
            }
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
                            "Kept ${cluster.bestShot.file.name} · Trashed $trashed burst frame(s) (${Formatters.formatBytes(freed)})",
                            "Undo"
                        ) {
                            viewModel.undoCommittedTrash(ids) { onShowSnackbar(it) }
                        }
                    } else {
                        onShowSnackbar("Kept sharpest frame in burst group")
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
                val res = SafeFileActions.openFile(context, java.io.File(cand.file.path), cand.file.mime, appContainer.diagnosticsLogger)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onShare = {
                val res = SafeFileActions.shareFiles(context, listOf(java.io.File(cand.file.path)), appContainer.diagnosticsLogger)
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
                }
            },
            onSecureShred = {
                scope.launch {
                    val res = appContainer.secureShredder.shredFiles(listOf(cand.file), passes = 2)
                    if (res.shreddedCount > 0) {
                        appContainer.statsRepository.refresh()
                        viewModel.loadCandidates()
                        onShowSnackbar("Securely shredded ${cand.file.name}")
                    } else {
                        onShowSnackbar(res.failures.firstOrNull() ?: "Could not shred ${cand.file.name}")
                    }
                }
            }
        )
    }
}

@Composable
private fun AuditCardView(
    candidate: AuditCandidate,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = candidate.file.uri ?: candidate.file.path,
                contentDescription = candidate.file.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                        )
                    )
                    .padding(Spacing.md)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isCorrupt = candidate.corruptReason != null
                    val isRisk = isCorrupt || candidate.isReceiptOrDoc ||
                        candidate.quality?.isBlurry == true ||
                        candidate.quality?.isDark == true ||
                        candidate.isOldScreenshot
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SafetyBadgeChip(
                            text = candidate.issueTag,
                            icon = when {
                                isCorrupt -> Icons.Rounded.BrokenImage
                                candidate.isReceiptOrDoc -> Icons.AutoMirrored.Rounded.ReceiptLong
                                isRisk -> Icons.Rounded.AutoFixHigh
                                else -> Icons.Rounded.Verified
                            },
                            tint = when {
                                isCorrupt -> Danger
                                isRisk -> Warning
                                else -> Success
                            }
                        )
                        if (candidate.ocrTags.isNotEmpty()) {
                            SafetyBadgeChip(
                                text = "OCR · ${candidate.ocrTags.first()}",
                                icon = Icons.Rounded.DocumentScanner,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (!candidate.ocrText.isNullOrBlank()) {
                        Text(
                            text = candidate.ocrText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = candidate.file.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = Formatters.formatBytes(candidate.file.sizeBytes),
                            style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "${candidate.ageDays}d old · Sharpness ${candidate.quality?.sharpnessScore ?: 0}%",
                            style = MonoMetricStyle.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeStampBadge(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.22f),
        border = BorderStroke(2.dp, color)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
internal fun PhotoAuditFilterAndStageBar(
    filter: AuditFilter,
    deckCount: Int,
    indexedOcrCount: Int = 0,
    ocrProgress: com.example.data.quality.OcrIndexProgress? = null,
    showOcrSearch: Boolean = false,
    ocrSearchQuery: String = "",
    onOcrSearchChange: (String) -> Unit = {},
    onOcrFocusChanged: (Boolean) -> Unit = {},
    burstClustersCount: Int = 0,
    burstReclaimableBytes: Long = 0L,
    onOpenBurstPicker: () -> Unit = {},
    onSelectFilter: (AuditFilter) -> Unit,
    onResetFilter: () -> Unit,
    onStageAllFlagged: () -> Unit
) {
    UnifiedFilterBar(
        options = AuditFilter.entries.map { QuickFilterOption(it, it.label) },
        selectedId = filter,
        onSelect = onSelectFilter,
        showReset = filter != AuditFilter.FLAGGED || ocrSearchQuery.isNotBlank(),
        onReset = onResetFilter
    )
    if (burstClustersCount > 0) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenBurstPicker)
                .semantics(mergeDescendants = true) {}
                .testTag("audit_burst_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BurstMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$burstClustersCount camera burst group(s) · Save ${Formatters.formatBytes(burstReclaimableBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Pick Best",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    if (ocrProgress != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LinearProgressIndicator(
                progress = {
                    if (ocrProgress.totalPending > 0) {
                        ocrProgress.indexedNow.toFloat() / ocrProgress.totalPending.toFloat()
                    } else 0f
                },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
            )
            Text(
                text = "Indexing offline OCR text (${ocrProgress.indexedNow}/${ocrProgress.totalPending})…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
    if (showOcrSearch) {
        OutlinedTextField(
            value = ocrSearchQuery,
            onValueChange = onOcrSearchChange,
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (ocrSearchQuery.isNotEmpty()) {
                    IconButton(onClick = { onOcrSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            placeholder = { Text("Search receipts, OTPs, or screenshot text ($indexedOcrCount indexed)") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onOcrFocusChanged(it.isFocused) }
                .testTag("audit_ocr_search_input")
        )
    }
    if (deckCount > 0) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$deckCount in ${filter.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onStageAllFlagged,
                modifier = Modifier.testTag("audit_stage_flagged_btn")
            ) {
                Text("Stage All Flagged")
            }
        }
    }
}

@Composable
internal fun BurstShotPickerDialog(
    clusters: List<com.example.data.quality.BurstShotCluster>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onKeepBestAndTrashRest: (com.example.data.quality.BurstShotCluster) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("burst_picker_sheet"),
        icon = {
            Icon(
                imageVector = Icons.Rounded.BurstMode,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Burst Shot Auto-Picker", fontWeight = FontWeight.Bold) },
        text = {
            if (clusters.isEmpty()) {
                Text(
                    text = "No rapid-fire camera burst groups remain.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.heightIn(max = 380.dp)
                ) {
                    items(clusters, key = { it.burstGroupKey }) { cluster ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {}
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${cluster.allMembers.size} shots in ${cluster.folderName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = cluster.bestShot.badgeReason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    SafetyBadgeChip(
                                        text = "Save ${Formatters.formatBytes(cluster.totalReclaimableBytes)}",
                                        tint = Success
                                    )
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    items(cluster.allMembers, key = { it.file.path }) { member ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.width(68.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(64.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            ) {
                                                AsyncImage(
                                                    model = member.file.uri ?: member.file.path,
                                                    contentDescription = member.file.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (member.isBestShot) {
                                                    Surface(
                                                        color = Success,
                                                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                                                        modifier = Modifier.align(Alignment.TopStart)
                                                    ) {
                                                        Text(
                                                            text = "BEST",
                                                            style = MonoMetricStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "${member.sharpnessScore}%",
                                                style = MonoMetricStyle.copy(fontSize = 10.sp),
                                                color = if (member.isBestShot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = { onKeepBestAndTrashRest(cluster) },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("burst_clean_btn_${cluster.burstGroupKey}")
                                ) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Keep Best & Trash ${cluster.candidatesToTrash.size}")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("burst_picker_done_btn")
            ) {
                Text("Done")
            }
        }
    )
}
