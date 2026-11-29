package com.example.ui.duplicates

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.core.Formatters
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CompareScreen(
    groupId: Long,
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenDiagnostics: () -> Unit = {},
    viewModel: CompareViewModel = run {
        val c = LocalAppContainer.current
        viewModel(key = "compare_$groupId", factory = viewModelFactory {
            CompareViewModel(
                context = c.context,
                fileRepository = c.fileRepository,
                trashUseCase = c.trashUseCase,
                targetGroupId = groupId,
                diagnostics = c.diagnosticsLogger
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val group = uiState.currentGroup

    val coordinator = viewModel.playerCoordinator
    val playerState by coordinator.state.collectAsStateWithLifecycle()

    var fileForTagEdit by remember { mutableStateOf<MediaFile?>(null) }
    var showConfirmCleanDialog by remember { mutableStateOf(false) }
    var showBatchAudioMetadataDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            coordinator.pause()
        }
    }

    BackHandler(onBack = onNavigateBack)

    val count = uiState.groups.size
    val current = if (count > 0) uiState.currentIndex + 1 else 0

    SafaiScreenScaffold(
        title = "Compare Copies",
        subtitle = if (count > 0) "Group $current of $count" else null,
        onNavigateBack = onNavigateBack,
        actions = {
            if (uiState.groups.size > 1) {
                IconButton(
                    onClick = { viewModel.selectGroupIndex(uiState.currentIndex - 1) },
                    enabled = uiState.currentIndex > 0,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous group")
                }
                IconButton(
                    onClick = { viewModel.selectGroupIndex(uiState.currentIndex + 1) },
                    enabled = uiState.currentIndex < uiState.groups.size - 1,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next group")
                }
            }
        },
        error = errorState,
        onRetryError = { viewModel.clearError() },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier
    ) { contentModifier ->
        if (group == null) {
            Box(
                modifier = contentModifier,
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No duplicate group to compare",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            @Composable
            fun PreviewSection() {
                // Match Header Card
                SafaiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            CategoryBadge(group.category)
                            Column {
                                Text(
                                    text = when (group.matchType) {
                                        MatchType.EXACT_CONTENT -> "100% Exact Byte Match"
                                        MatchType.SIMILAR_IMAGE -> "Similar photo ${(group.score * 100).toInt()}%"
                                        MatchType.SIMILAR_VIDEO -> "Similar video ${(group.score * 100).toInt()}%"
                                        MatchType.SIMILAR_DOCUMENT -> "Similar doc ${(group.score * 100).toInt()}%"
                                        MatchType.SAME_AUDIO_TAGS -> "Same song tags"
                                        MatchType.NAME_VARIATION -> "Name variation"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${group.files.size} copies · ${Formatters.formatBytes(group.reclaimableBytes)} can be freed",
                                    style = MonoMetricStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        ConfidenceBadge(group.score)
                    }
                }

                // Waveform Variance Badge (for Audio)
                if (group.category == MediaCategory.AUDIO && group.files.size >= 2) {
                    val fileA = group.files[0].file
                    val fileB = group.files[1].file
                    WaveformDifferenceBadge(fileA = fileA, fileB = fileB)
                }

                // Category-Specific Preview
                when (group.category) {
                    MediaCategory.AUDIO -> {
                        AudioComparePreview(
                            files = group.files.map { it.file },
                            playerState = playerState,
                            onSelectIndex = { coordinator.select(it, keepPosition = true) },
                            onSwitchTrack = { coordinator.switchTrack(it) },
                            onTogglePlay = { coordinator.toggle() },
                            onSeek = { coordinator.seek(it) },
                            onSetLoopWindow = { sec -> coordinator.setLoopWindowFromCurrent(sec) },
                            onClearLoop = { coordinator.clearLoop() },
                            onEditTags = { fileForTagEdit = it }
                        )
                    }
                    MediaCategory.IMAGE -> {
                        if (group.files.size >= 2) {
                            ImageCurtainComparison(
                                fileA = group.files[0].file,
                                fileB = group.files[1].file,
                                onOpenFile = { file ->
                                    val res = com.example.core.SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                                }
                            )
                        } else {
                            ImageComparePreview(
                                files = group.files.map { it.file },
                                onOpenFile = { file ->
                                    val res = com.example.core.SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                                }
                            )
                        }
                    }
                    MediaCategory.VIDEO -> {
                        if (group.files.size >= 2) {
                            VideoComparePlayer(
                                fileA = group.files[0].file,
                                fileB = group.files[1].file,
                                onOpenFile = { file ->
                                    val res = com.example.core.SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                                }
                            )
                        } else {
                            VideoComparePreview(
                                files = group.files.map { it.file },
                                onOpenFile = { file ->
                                    val res = com.example.core.SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                                }
                            )
                        }
                    }
                    MediaCategory.DOCUMENT, MediaCategory.ARCHIVE, MediaCategory.APK, MediaCategory.OTHER -> {
                        DocComparePreview(
                            files = group.files.map { it.file },
                            onOpenFile = { file ->
                                val res = com.example.core.SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger)
                                if (!res.success && res.message != null) onShowSnackbar(res.message)
                            }
                        )
                    }
                }
            }

            @Composable
            fun DecisionSection() {
                // Comparison Matrix
                ComparisonMatrixCard(
                    group = group,
                    onCopyPath = { path ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("File Path", path))
                        onShowSnackbar("Path copied to clipboard")
                    },
                    onEditTags = { file -> fileForTagEdit = file }
                )

                // Actions Card
                SafaiCard(tonal = true) {
                    Text(
                        text = "Decide Keep or Remove",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    SafetyBadgeChip(text = "Moves safely to 30-day Recycle Bin")
                    Spacer(Modifier.height(Spacing.sm))

                    group.files.forEach { member ->
                        val isKeep = uiState.fileKeepOverrides[member.file.path] ?: member.recommendedKeep
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = member.file.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            KeepRemoveToggle(
                                isKeep = isKeep,
                                onToggle = {
                                    val ok = viewModel.toggleFileKeep(member.file.path)
                                    if (!ok) onShowSnackbar("At least one file must be kept")
                                }
                            )
                        }
                    }

                    if (group.category == MediaCategory.AUDIO) {
                        Spacer(Modifier.height(Spacing.xs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            AssistChip(
                                onClick = { showBatchAudioMetadataDialog = true },
                                label = { Text("Batch ID3 Tags (All Copies)") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.EditNote,
                                        contentDescription = null,
                                        tint = CatAudio,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }

                    if (group.category == MediaCategory.IMAGE && group.files.size >= 2) {
                        if (!uiState.aiRationale.isNullOrBlank()) {
                            Spacer(Modifier.height(Spacing.xs))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = uiState.aiRationale!!,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            AssistChip(
                                onClick = {
                                    viewModel.aiPickBestForCurrentGroup(appContainer.geminiAdvisorService) { msg ->
                                        onShowSnackbar(msg)
                                    }
                                },
                                enabled = !uiState.aiPicking,
                                label = { Text(if (uiState.aiPicking) "Analyzing…" else "AI Pick Best Shot") },
                                leadingIcon = {
                                    if (uiState.aiPicking) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("compare_ai_pick_best_btn")
                            )
                        }
                    }

                    Spacer(Modifier.height(Spacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.markNotDuplicate {
                                    onShowSnackbar("Marked as not duplicate")
                                    onNavigateBack()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Not a duplicate")
                        }

                        DangerButton(
                            text = "Clean REMOVE",
                            onClick = {
                                showConfirmCleanDialog = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            TwoPaneSplitLayout(
                modifier = contentModifier,
                primaryWeight = 0.50f,
                secondaryWeight = 0.50f,
                primaryPane = {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = Spacing.md)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        PreviewSection()
                        Spacer(Modifier.height(Spacing.xl))
                    }
                },
                secondaryPane = {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = Spacing.sm)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        DecisionSection()
                        Spacer(Modifier.height(Spacing.xl))
                    }
                },
                compactContent = {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = Spacing.md)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        PreviewSection()
                        DecisionSection()
                        Spacer(Modifier.height(Spacing.xl))
                    }
                }
            )
        }
    }

    if (showConfirmCleanDialog && group != null) {
        val overrides = uiState.fileKeepOverrides
        val filesToRemove = group.files.filter { m ->
            !(overrides[m.file.path] ?: m.recommendedKeep)
        }
        val bytesToFree = filesToRemove.sumOf { it.file.sizeBytes }
        AlertDialog(
            onDismissRequest = { showConfirmCleanDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Move to Recycle Bin?") },
            text = {
                Text(
                    "Are you sure you want to move " + filesToRemove.size + " file(s) (" +
                        Formatters.formatBytes(bytesToFree) +
                        ") to the Recycle Bin? You can restore them anytime within 30 days."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmCleanDialog = false
                        coordinator.pause()
                        viewModel.cleanGroup { batch ->
                            if (batch.succeeded.isNotEmpty()) {
                                onShowSnackbar("Moved ${batch.succeeded.size} file(s) to Recycle Bin")
                                onNavigateBack()
                            } else {
                                onShowSnackbar(batch.failed.firstOrNull() ?: "Could not remove files")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Clean Files")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmCleanDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Tag Editor Dialog
    if (fileForTagEdit != null) {
        MetadataEditorDialog(
            mediaFile = fileForTagEdit!!,
            onSave = { path, title, artist, album ->
                viewModel.updateMetadata(path, title, artist, album) {
                    onShowSnackbar("Updated tags for ${fileForTagEdit!!.name}")
                }
                fileForTagEdit = null
            },
            onDismiss = { fileForTagEdit = null }
        )
    }

    // Batch ID3 Metadata Editor Dialog
    if (showBatchAudioMetadataDialog && group != null) {
        val audioFiles = group.files.map { it.file }
        BatchAudioMetadataEditorDialog(
            selectedFiles = audioFiles,
            onSaveBatch = { updates ->
                viewModel.updateBatchFullAudioMetadata(updates) {
                    onShowSnackbar("Updated ID3 metadata (Title, Artist, Album, Year) for ${updates.size} entries")
                }
                showBatchAudioMetadataDialog = false
            },
            onDismiss = { showBatchAudioMetadataDialog = false },
            onAiSuggestTags = { files -> appContainer.geminiAdvisorService.suggestAudioTagsBatch(files) }
        )
    }
}

@Composable
private fun AudioComparePreview(
    files: List<MediaFile>,
    playerState: PlayerCoordinator.UiState,
    onSelectIndex: (Int) -> Unit,
    onSwitchTrack: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSetLoopWindow: (Int) -> Unit,
    onClearLoop: () -> Unit,
    onEditTags: (MediaFile) -> Unit
) {
    val activeFile = files.getOrNull(playerState.activeIndex) ?: files.firstOrNull()
    val fileA = files.getOrNull(0)
    val fileB = files.getOrNull(1)

    SafaiCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("Dual AB-Loop Audio Comparison", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            if (activeFile != null) {
                TextButton(
                    onClick = { onEditTags(activeFile) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit Tags", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))

        // Instant A / B Switch Buttons with Live Indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            files.forEachIndexed { index, file ->
                val isSelected = playerState.activeIndex == index
                val label = ('A' + index).toString()
                val trackColor = if (index == 0) MaterialTheme.colorScheme.primary else CatAudio
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSwitchTrack(index) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) trackColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.5.dp, if (isSelected) trackColor else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.sm),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(if (isSelected) trackColor else MaterialTheme.colorScheme.outline, CircleShape)
                            )
                            Text(
                                text = "Track $label (${file.extension.uppercase()})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) trackColor else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${file.bitrateKbps ?: 0} kbps · ${Formatters.formatBytes(file.sizeBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.xs))

        var audioDisplayMode by remember { mutableIntStateOf(0) } // 0: Waveform, 1: Spectrogram

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            FilterChip(
                selected = audioDisplayMode == 0,
                onClick = { audioDisplayMode = 0 },
                label = { Text("Waveform Timeline", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp)) },
                colors = safaiFilterChipColors(),
                border = safaiFilterChipBorder(audioDisplayMode == 0),
                shape = RoundedCornerShape(8.dp)
            )
            FilterChip(
                selected = audioDisplayMode == 1,
                onClick = { audioDisplayMode = 1 },
                label = { Text("Spectrogram & Frequency Cutoff", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.Equalizer, contentDescription = null, modifier = Modifier.size(14.dp)) },
                colors = safaiFilterChipColors(),
                border = safaiFilterChipBorder(audioDisplayMode == 1),
                shape = RoundedCornerShape(8.dp)
            )
        }

        Spacer(Modifier.height(Spacing.xs))

        if (audioDisplayMode == 0) {
            // Dual Synchronized Waveform Display (Stacked A & B with Unified Playhead)
            if (fileA != null && fileB != null) {
                DualSynchronizedWaveformScrubber(
                    fileA = fileA,
                    fileB = fileB,
                    activeTrackIndex = playerState.activeIndex,
                    progressMs = playerState.positionMs,
                    durationMs = playerState.durationMs.coerceAtLeast(fileA.durationMs ?: 1000L),
                    isPlaying = playerState.isPlaying,
                    loopEnabled = playerState.loopEnabled,
                    loopStartMs = playerState.loopStartMs,
                    loopEndMs = playerState.loopEndMs,
                    onSeek = onSeek,
                    onSelectTrack = onSwitchTrack
                )
            } else if (activeFile != null) {
                AudioWaveformVisualizer(
                    file = activeFile,
                    isPlaying = playerState.isPlaying,
                    progressMs = playerState.positionMs,
                    durationMs = playerState.durationMs.coerceAtLeast(activeFile.durationMs ?: 1000L),
                    onSeek = onSeek,
                    height = 42.dp,
                    barCount = 38
                )
            }
        } else {
            AudioSpectrogramVisualizer(
                fileA = fileA ?: activeFile!!,
                fileB = fileB,
                activeTrackIndex = playerState.activeIndex,
                isPlaying = playerState.isPlaying,
                progressMs = playerState.positionMs
            )
        }

        Spacer(Modifier.height(Spacing.xs))

        // AB Loop Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "AB Loop:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                FilterChip(
                    selected = !playerState.loopEnabled,
                    onClick = onClearLoop,
                    label = { Text("Off", fontSize = 11.sp) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(!playerState.loopEnabled),
                    shape = RoundedCornerShape(8.dp)
                )
                FilterChip(
                    selected = playerState.loopEnabled && (playerState.loopEndMs - playerState.loopStartMs == 5000L),
                    onClick = { onSetLoopWindow(5) },
                    label = { Text("5s Loop", fontSize = 11.sp) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(playerState.loopEnabled && (playerState.loopEndMs - playerState.loopStartMs == 5000L)),
                    shape = RoundedCornerShape(8.dp)
                )
                FilterChip(
                    selected = playerState.loopEnabled && (playerState.loopEndMs - playerState.loopStartMs == 10000L),
                    onClick = { onSetLoopWindow(10) },
                    label = { Text("10s Loop", fontSize = 11.sp) },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(playerState.loopEnabled && (playerState.loopEndMs - playerState.loopStartMs == 10000L)),
                    shape = RoundedCornerShape(8.dp)
                )
            }
            if (playerState.loopEnabled) {
                Text(
                    text = "${(playerState.loopStartMs / 1000)}s - ${(playerState.loopEndMs / 1000)}s",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Gold400
                )
            }
        }

        Spacer(Modifier.height(Spacing.xs))

        // Playhead Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = if (playerState.durationMs > 0) (playerState.positionMs.toFloat() / playerState.durationMs).coerceIn(0f, 1f) else 0f,
                    onValueChange = { frac ->
                        onSeek((frac * playerState.durationMs).toLong())
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(Formatters.formatDuration(playerState.positionMs), style = MonoMetricStyle.copy(fontSize = 11.sp))
                    Text(Formatters.formatDuration(playerState.durationMs), style = MonoMetricStyle.copy(fontSize = 11.sp))
                }
            }
        }
    }
}

@Composable
private fun ImageComparePreview(
    files: List<MediaFile>,
    onOpenFile: (MediaFile) -> Unit
) {
    SafaiCard {
        Text("Photos Side-by-Side (Pinch or double-tap to zoom)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Spacing.sm))

        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }

        val transformState = rememberTransformableState { zoomChange, offsetChange, _ ->
            scale = (scale * zoomChange).coerceIn(1f, 5f)
            offset = if (scale > 1f) offset + offsetChange else Offset.Zero
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .transformable(state = transformState),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            files.forEach { file ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .clickable {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                onOpenFile(file)
                            }
                        }
                ) {
                    AsyncImage(
                        model = file.uri ?: file.path,
                        contentDescription = file.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            ),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoComparePreview(
    files: List<MediaFile>,
    onOpenFile: (MediaFile) -> Unit
) {
    val context = LocalContext.current
    var playingPath by remember { mutableStateOf<String?>(null) }
    val player = remember(context) {
        runCatching { androidx.media3.exoplayer.ExoPlayer.Builder(context).build() }.getOrNull()
    }
    DisposableEffect(player) {
        onDispose {
            runCatching {
                player?.pause()
                player?.release()
            }
        }
    }

    SafaiCard {
        Text("Video Comparison", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            files.forEach { file ->
                val isPlayingThis = playingPath == file.path
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(Spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ThumbnailImage(file = file, size = 80.dp)
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val res = if ((file.width ?: 0) > 0 && (file.height ?: 0) > 0) "${file.width}×${file.height} · " else ""
                    val dur = file.durationMs?.let { Formatters.formatDuration(it) } ?: ""
                    Text(
                        text = if (res.isNotEmpty() || dur.isNotEmpty()) "$res$dur" else Formatters.formatBytes(file.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalIconButton(
                            onClick = {
                                val p = player
                                if (p == null) {
                                    onOpenFile(file)
                                } else if (isPlayingThis) {
                                    p.pause()
                                    playingPath = null
                                } else {
                                    val uri = file.uri?.let { Uri.parse(it) } ?: Uri.fromFile(File(file.path))
                                    p.setMediaItem(androidx.media3.common.MediaItem.fromUri(uri))
                                    p.prepare()
                                    p.play()
                                    playingPath = file.path
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlayingThis) "Pause" else "Play"
                            )
                        }
                        Button(
                            onClick = { onOpenFile(file) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Open", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocComparePreview(
    files: List<MediaFile>,
    onOpenFile: (MediaFile) -> Unit
) {
    SafaiCard {
        Text("Document Comparison", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            files.forEach { file ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(Spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ThumbnailImage(file = file, size = 64.dp)
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = Formatters.formatBytes(file.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Button(
                        onClick = { onOpenFile(file) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Open", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonMatrixCard(
    group: DuplicateGroupUi,
    onCopyPath: (String) -> Unit,
    onEditTags: (MediaFile) -> Unit
) {
    val files = group.files.map { it.file }
    SafaiCard {
        Text(
            text = "Detailed Comparison Matrix",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(Spacing.sm))

        // Attribute rows
        MatrixRow("Name", files.map { it.name })
        MatrixRow("Folder", files.map { it.folder }, onCopy = onCopyPath)
        MatrixRow("Size", files.map { Formatters.formatBytes(it.sizeBytes) }, bestIndex = files.indices.maxByOrNull { files[it].sizeBytes }, monospaced = true)
        MatrixRow("Modified", files.map { Formatters.formatDate(it.modifiedMs) })

        if (group.category == MediaCategory.AUDIO) {
            MatrixRow("Bitrate", files.map { "${it.bitrateKbps ?: 0} kbps" }, bestIndex = files.indices.maxByOrNull { files[it].bitrateKbps ?: 0 }, monospaced = true)
            MatrixRow("HF Cut-off", files.map { calculateSpectralProfile(it).cutoffLabel.substringBefore(" (") }, bestIndex = files.indices.maxByOrNull { calculateSpectralProfile(files[it]).cutoffKhz })
            MatrixRow("Duration", files.map { Formatters.formatDuration(it.durationMs ?: 0L) }, monospaced = true)
            MatrixRow("Sample Rate", files.map { it.sampleRateHz?.let { "$it Hz" } ?: "—" }, monospaced = true)
            MatrixRow("Title", files.map { it.title ?: "—" })
            MatrixRow("Artist", files.map { it.artist ?: "—" })
            MatrixRow("Album", files.map { it.album ?: "—" })
            MatrixRow("Format", files.map { it.extension.uppercase() })
        }

        if (group.category == MediaCategory.IMAGE) {
            MatrixRow("Resolution", files.map { if ((it.width ?: 0) > 0) "${it.width}×${it.height}" else "—" }, monospaced = true)
            MatrixRow("Megapixels", files.map {
                val mp = ((it.width ?: 0) * (it.height ?: 0)) / 1_000_000f
                if (mp > 0) String.format("%.1f MP", mp) else "—"
            }, bestIndex = files.indices.maxByOrNull { (files[it].width ?: 0) * (files[it].height ?: 0) }, monospaced = true)
        }

        if (group.category == MediaCategory.VIDEO) {
            MatrixRow("Resolution", files.map { if ((it.width ?: 0) > 0) "${it.width}×${it.height}" else "—" }, monospaced = true)
            MatrixRow("Duration", files.map { Formatters.formatDuration(it.durationMs ?: 0L) }, monospaced = true)
        }

        MatrixRow("File Fingerprint", files.map { it.fullHash?.take(10)?.plus("…") ?: "—" }, monospaced = true)
    }
}

@Composable
private fun MatrixRow(
    label: String,
    values: List<String>,
    bestIndex: Int? = null,
    onCopy: ((String) -> Unit)? = null,
    monospaced: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            values.forEachIndexed { index, value ->
                val isBest = bestIndex == index
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .then(if (onCopy != null) Modifier.clickable { onCopy(value) } else Modifier),
                    shape = RoundedCornerShape(8.dp),
                    color = if (isBest) Success.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (isBest) Success.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = value,
                        style = if (monospaced) MonoMetricStyle.copy(fontSize = 11.sp) else MaterialTheme.typography.labelSmall,
                        fontWeight = if (isBest) FontWeight.Bold else FontWeight.Normal,
                        color = if (isBest) Success else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
