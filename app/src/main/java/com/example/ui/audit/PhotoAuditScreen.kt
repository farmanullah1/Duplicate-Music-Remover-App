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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
                diagnostics = c.diagnosticsLogger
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

    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val haptics = rememberSafaiHaptics()
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    var guardReport by remember { mutableStateOf<HealthGuardReport?>(null) }

    fun requestReload() {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) {
            viewModel.loadCandidates()
        } else {
            guardReport = report
        }
    }

    BackHandler { onNavigateBack() }

    SafaiScreenScaffold(
        title = stringResource(R.string.photo_audit_title),
        subtitle = "${deck.size} left · $keptCount kept",
        onNavigateBack = onNavigateBack,
        actions = {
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
        modifier = modifier
    ) { contentModifier ->
        Column(
            modifier = contentModifier.padding(horizontal = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Spacer(Modifier.height(Spacing.xxs))
            UnifiedFilterBar(
                options = AuditFilter.entries.map { QuickFilterOption(it, it.label) },
                selectedId = filter,
                onSelect = { viewModel.setFilter(it) },
                showReset = filter != AuditFilter.FLAGGED,
                onReset = { viewModel.resetFilter() }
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
                                    viewModel.commitStagedTrash { onShowSnackbar(it) }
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
                            onClick = { viewModel.commitStagedTrash { onShowSnackbar(it) } },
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
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                        )
                    )
                    .padding(Spacing.md)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isRisk = candidate.quality?.isBlurry == true || candidate.quality?.isDark == true || candidate.isOldScreenshot
                    SafetyBadgeChip(
                        text = candidate.issueTag,
                        icon = if (isRisk) Icons.Rounded.AutoFixHigh else Icons.Rounded.Verified,
                        tint = if (isRisk) Warning else Success
                    )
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
                            text = "${candidate.ageDays} days old · Sharpness ${candidate.quality?.sharpnessScore ?: 0}%",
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
