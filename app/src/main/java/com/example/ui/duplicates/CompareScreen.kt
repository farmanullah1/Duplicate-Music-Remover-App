package com.example.ui.duplicates

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.data.settings.AppSettings
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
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
                diagnostics = c.diagnosticsLogger,
                settingsRepository = c.settingsRepository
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
    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val coroutineScope = rememberCoroutineScope()

    var fileForTagEdit by remember { mutableStateOf<MediaFile?>(null) }
    var showConfirmCleanDialog by remember { mutableStateOf(false) }
    var showBatchAudioMetadataDialog by remember { mutableStateOf(false) }
    var showCloudAiBurstConsent by remember { mutableStateOf(false) }
    var showShortcutsDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { coordinator.pause() }
    }

    BackHandler {
        if (showShortcutsDialog) showShortcutsDialog = false else onNavigateBack()
    }

    val count = uiState.groups.size
    val current = if (count > 0) uiState.currentIndex + 1 else 0

    SafaiScreenScaffold(
        title = stringResource(R.string.compare_title),
        subtitle = if (count > 0) stringResource(R.string.compare_group_counter, current, count) else null,
        onNavigateBack = onNavigateBack,
        overflowActions = listOf(
            TopBarOverflowAction(
                id = "compare_keyboard_shortcuts",
                label = stringResource(R.string.shortcuts_dialog_title),
                icon = Icons.Rounded.Keyboard,
                onClick = { showShortcutsDialog = true }
            )
        ),
        actions = {
            if (uiState.groups.size > 1) {
                IconButton(
                    onClick = { viewModel.selectGroupIndex(uiState.currentIndex - 1) },
                    enabled = uiState.currentIndex > 0,
                    modifier = Modifier.size(48.dp).testTag("compare_prev_group_btn")
                ) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(R.string.compare_prev_group_cd)
                    )
                }
                IconButton(
                    onClick = { viewModel.selectGroupIndex(uiState.currentIndex + 1) },
                    enabled = uiState.currentIndex < uiState.groups.size - 1,
                    modifier = Modifier.size(48.dp).testTag("compare_next_group_btn")
                ) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.compare_next_group_cd)
                    )
                }
            }
        },
        error = errorState,
        onRetryError = { viewModel.clearError() },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        modifier = modifier.safaiKeyboardShortcuts(
            onMoveFocus = if (uiState.groups.size > 1) { delta ->
                val target = (uiState.currentIndex + delta).coerceIn(0, uiState.groups.lastIndex)
                if (target != uiState.currentIndex) viewModel.selectGroupIndex(target)
            } else null,
            onDeleteSelection = if (group != null) {
                { showConfirmCleanDialog = true }
            } else null,
            onEscape = {
                if (showShortcutsDialog) showShortcutsDialog = false else onNavigateBack()
            },
            onShowShortcuts = { showShortcutsDialog = true }
        )
    ) { contentModifier ->
        if (group == null) {
            Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.dup_review_no_items),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            @Composable
            fun PreviewSection() {
                CompareGroupPreviewSection(
                    group = group,
                    playerState = playerState,
                    coordinator = coordinator,
                    onEditTags = { fileForTagEdit = it },
                    onOpenFile = { file ->
                        val res = SafeFileActions.openFile(context, File(file.path), file.mime, appContainer.diagnosticsLogger, uriString = file.uri)
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    }
                )
            }

            @Composable
            fun DecisionSection() {
                ComparisonMatrixCard(
                    group = group,
                    onCopyPath = { path ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.w22_file_path_5da9d), path))
                        onShowSnackbar(context.getString(R.string.compare_path_copied))
                    },
                    onEditTags = { fileForTagEdit = it }
                )

                CompareDecisionActionsCard(
                    group = group,
                    uiState = uiState,
                    cloudAiEnabled = settings.cloudAiEnabled,
                    onToggleFileKeep = { path ->
                        val ok = viewModel.toggleFileKeep(path)
                        if (!ok) onShowSnackbar(context.getString(R.string.compare_keep_guard_msg))
                    },
                    onShowBatchAudioTags = { showBatchAudioMetadataDialog = true },
                    onPickBestShot = {
                        if (settings.cloudAiEnabled) {
                            viewModel.aiPickBestForCurrentGroup(appContainer.geminiAdvisorService, onShowSnackbar)
                        } else {
                            showCloudAiBurstConsent = true
                        }
                    },
                    onMarkNotDuplicate = {
                        viewModel.markNotDuplicate {
                            onShowSnackbar(context.getString(R.string.compare_marked_not_dup))
                            onNavigateBack()
                        }
                    },
                    onCleanRemove = { showConfirmCleanDialog = true }
                )
            }

            TwoPaneSplitLayout(
                modifier = contentModifier,
                primaryWeight = 0.50f,
                secondaryWeight = 0.50f,
                primaryPane = {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        PreviewSection()
                        Spacer(Modifier.height(Spacing.xl))
                    }
                },
                secondaryPane = {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.sm).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        DecisionSection()
                        Spacer(Modifier.height(Spacing.xl))
                    }
                },
                compactContent = {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md).verticalScroll(rememberScrollState()),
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
        CompareConfirmCleanDialog(
            group = group,
            overrides = uiState.fileKeepOverrides,
            onConfirmClean = {
                showConfirmCleanDialog = false
                coordinator.pause()
                viewModel.cleanGroup { batch ->
                    if (batch.succeeded.isNotEmpty()) {
                        onShowSnackbar(context.getString(R.string.compare_moved_to_trash, batch.succeeded.size))
                        onNavigateBack()
                    } else {
                        onShowSnackbar(batch.failed.firstOrNull() ?: context.getString(R.string.compare_remove_failed))
                    }
                }
            },
            onDismiss = { showConfirmCleanDialog = false }
        )
    }

    fileForTagEdit?.let { tagTarget ->
        MetadataEditorDialog(
            mediaFile = tagTarget,
            onSave = { path, title, artist, album ->
                viewModel.updateMetadata(path, title, artist, album) {
                    onShowSnackbar(context.getString(R.string.compare_updated_tags_snack, tagTarget.name))
                }
                fileForTagEdit = null
            },
            onDismiss = { fileForTagEdit = null }
        )
    }

    if (showBatchAudioMetadataDialog && group != null) {
        val audioFiles = group.files.map { it.file }
        BatchAudioMetadataEditorDialog(
            selectedFiles = audioFiles,
            onSaveBatch = { updates ->
                viewModel.updateBatchFullAudioMetadata(updates) {
                    onShowSnackbar(context.getString(R.string.compare_updated_batch_id3_snack, updates.size))
                }
                showBatchAudioMetadataDialog = false
            },
            onDismiss = { showBatchAudioMetadataDialog = false },
            onAiSuggestTags = { files -> appContainer.geminiAdvisorService.suggestAudioTagsBatch(files) },
            cloudAiEnabled = settings.cloudAiEnabled,
            onAllowCloudAi = {
                appContainer.settingsRepository.update { s ->
                    s.copy(cloudAiEnabled = true, cloudAiConsentGrantedAtMs = System.currentTimeMillis())
                }
            }
        )
    }

    if (showCloudAiBurstConsent) {
        CloudAiConsentDialog(
            featureTitle = stringResource(R.string.compare_ai_burst_title),
            sharedDataSummary = stringResource(R.string.compare_ai_burst_shared_data),
            onAllowAndContinue = {
                showCloudAiBurstConsent = false
                coroutineScope.launch {
                    appContainer.settingsRepository.update { s ->
                        s.copy(cloudAiEnabled = true, cloudAiConsentGrantedAtMs = System.currentTimeMillis())
                    }
                    viewModel.aiPickBestForCurrentGroup(appContainer.geminiAdvisorService, onShowSnackbar)
                }
            },
            onDismiss = { showCloudAiBurstConsent = false }
        )
    }

    if (showShortcutsDialog) {
        KeyboardShortcutsDialog(onDismiss = { showShortcutsDialog = false })
    }
}

@Composable
internal fun CompareGroupPreviewSection(
    group: DuplicateGroupUi,
    playerState: PlayerCoordinator.UiState,
    coordinator: PlayerCoordinator,
    onEditTags: (MediaFile) -> Unit,
    onOpenFile: (MediaFile) -> Unit
) {
    SafaiCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                CategoryBadge(group.category)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (group.matchType) {
                            MatchType.EXACT_CONTENT -> stringResource(R.string.compare_match_exact)
                            MatchType.SIMILAR_IMAGE -> stringResource(R.string.compare_match_similar_image, (group.score * 100).toInt())
                            MatchType.SIMILAR_VIDEO -> stringResource(R.string.compare_match_similar_video, (group.score * 100).toInt())
                            MatchType.SIMILAR_DOCUMENT -> stringResource(R.string.compare_match_similar_doc, (group.score * 100).toInt())
                            MatchType.SAME_AUDIO_TAGS -> stringResource(R.string.compare_match_same_tags)
                            MatchType.NAME_VARIATION -> stringResource(R.string.compare_match_name_variation)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.compare_copies_reclaimable, group.files.size, Formatters.formatBytes(group.reclaimableBytes)),
                        style = MonoMetricStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            ConfidenceBadge(group.score)
        }
    }

    if (group.category == MediaCategory.AUDIO && group.files.size >= 2) {
        WaveformDifferenceBadge(
            fileA = group.files[0].file,
            fileB = group.files[1].file,
            isExactMatch = group.matchType == MatchType.EXACT_CONTENT
        )
    }

    when (group.category) {
        MediaCategory.AUDIO -> AudioComparePreview(
            files = group.files.map { it.file },
            playerState = playerState,
            onSelectIndex = { coordinator.select(it, keepPosition = true) },
            onSwitchTrack = { coordinator.switchTrack(it) },
            onTogglePlay = { coordinator.toggle() },
            onSeek = { coordinator.seek(it) },
            onSetLoopWindow = { coordinator.setLoopWindowFromCurrent(it) },
            onClearLoop = { coordinator.clearLoop() },
            onEditTags = onEditTags
        )
        MediaCategory.IMAGE -> if (group.files.size >= 2) {
            ImageCurtainComparison(fileA = group.files[0].file, fileB = group.files[1].file, onOpenFile = onOpenFile)
        } else {
            ImageComparePreview(files = group.files.map { it.file }, onOpenFile = onOpenFile)
        }
        MediaCategory.VIDEO -> if (group.files.size >= 2) {
            VideoComparePlayer(fileA = group.files[0].file, fileB = group.files[1].file, onOpenFile = onOpenFile)
        } else {
            VideoComparePreview(files = group.files.map { it.file }, onOpenFile = onOpenFile)
        }
        MediaCategory.DOCUMENT, MediaCategory.ARCHIVE, MediaCategory.APK, MediaCategory.OTHER -> {
            DocComparePreview(files = group.files.map { it.file }, onOpenFile = onOpenFile)
        }
    }
}

@Composable
private fun CompareDecisionActionsCard(
    group: DuplicateGroupUi,
    uiState: CompareUiState,
    cloudAiEnabled: Boolean,
    onToggleFileKeep: (String) -> Unit,
    onShowBatchAudioTags: () -> Unit,
    onPickBestShot: () -> Unit,
    onMarkNotDuplicate: () -> Unit,
    onCleanRemove: () -> Unit
) {
    SafaiCard(tonal = true) {
        Text(stringResource(R.string.compare_decide_header), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Spacing.xs))
        SafetyBadgeChip(text = stringResource(R.string.compare_safe_trash_badge))
        Spacer(Modifier.height(Spacing.sm))

        group.files.forEach { member ->
            val isProtected = DuplicatesViewModel.isPathProtected(member.file.path, uiState.protectedFolders)
            val isKeep = uiState.fileKeepOverrides[member.file.path] ?: if (isProtected) true else member.recommendedKeep
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
                KeepRemoveToggle(isKeep = isKeep, onToggle = { onToggleFileKeep(member.file.path) })
            }
        }

        if (group.category == MediaCategory.AUDIO) {
            Spacer(Modifier.height(Spacing.xs))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AssistChip(
                    onClick = onShowBatchAudioTags,
                    label = { Text(stringResource(R.string.compare_batch_id3_btn), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, tint = CatAudio, modifier = Modifier.size(16.dp)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        if (group.category == MediaCategory.IMAGE && group.files.size >= 2) {
            uiState.aiRationale?.takeIf { it.isNotBlank() }?.let { rationale ->
                Spacer(Modifier.height(Spacing.xs))
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(rationale, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AssistChip(
                    onClick = onPickBestShot,
                    enabled = !uiState.aiPicking,
                    label = {
                        Text(
                            stringResource(if (uiState.aiPicking) R.string.compare_ai_analyzing else R.string.compare_ai_pick_btn),
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        if (uiState.aiPicking) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("compare_ai_pick_best_btn")
                )
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            OutlinedButton(
                onClick = onMarkNotDuplicate,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
            ) {
                Text(
                    text = stringResource(R.string.compare_not_duplicate_btn),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            DangerButton(text = stringResource(R.string.compare_clean_remove_btn), onClick = onCleanRemove, modifier = Modifier.weight(1f))
        }
    }
}
