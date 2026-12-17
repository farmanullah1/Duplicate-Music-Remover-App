package com.example.ui.duplicates

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.SafaiApp
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.data.settings.AppSettings
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.BatchAudioMetadataEditorDialog
import com.example.ui.components.BatchMetadataAndRenameDialog
import com.example.ui.components.CloudAiConsentDialog
import com.example.ui.components.FilePreviewSheet
import com.example.ui.components.MetadataEditorDialog
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatImage
import com.example.ui.theme.Gold400
import com.example.ui.theme.Success
import com.example.ui.theme.Violet400
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun DuplicatesBatchActionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    uiState: DuplicatesUiState,
    viewModel: DuplicatesViewModel,
    onOpenBatchRename: () -> Unit,
    onOpenBatchAudioTags: (List<MediaFile>) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_sharpest)) },
            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CatImage) },
            onClick = {
                onDismiss()
                viewModel.selectSharpestPhotos { groupsCount ->
                    if (groupsCount > 0) {
                        onShowSnackbar("Selected sharpest keepers across $groupsCount photo group(s)")
                    } else {
                        onShowSnackbar("No image duplicate groups in current filter")
                    }
                }
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_bitrate)) },
            leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, tint = Gold400) },
            onClick = { onDismiss(); viewModel.selectBestBitrate() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_oldest)) },
            leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
            onClick = { onDismiss(); viewModel.selectPurgeCopiesOldest() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_tags)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, tint = Violet400) },
            onClick = { onDismiss(); viewModel.selectKeepCompleteTags() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_newest)) },
            leadingIcon = { Icon(Icons.Rounded.NewReleases, contentDescription = null) },
            onClick = { onDismiss(); viewModel.selectKeepNewest() }
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_select_all)) },
            leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
            onClick = { onDismiss(); viewModel.selectAllDuplicates() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_deselect_all)) },
            leadingIcon = { Icon(Icons.Rounded.Deselect, contentDescription = null) },
            onClick = { onDismiss(); viewModel.deselectAllDuplicates() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_invert)) },
            leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
            onClick = { onDismiss(); viewModel.invertSelection() }
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_rename)) },
            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, tint = Success) },
            onClick = { onDismiss(); onOpenBatchRename() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dup_batch_id3)) },
            leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, tint = CatAudio) },
            onClick = {
                onDismiss()
                val audioFiles = uiState.filteredGroups
                    .filter { it.category == MediaCategory.AUDIO }
                    .flatMap { g -> g.files.map { it.file } }
                    .distinctBy { it.path }
                if (audioFiles.isNotEmpty()) {
                    onOpenBatchAudioTags(audioFiles)
                } else {
                    onShowSnackbar("No audio duplicate entries found in current filter")
                }
            }
        )
    }
}

@Composable
internal fun DuplicatesDialogsHost(
    context: Context,
    coroutineScope: CoroutineScope,
    diagnosticsLogger: DiagnosticsLogger,
    settings: AppSettings,
    uiState: DuplicatesUiState,
    viewModel: DuplicatesViewModel,
    exoPlayer: ExoPlayer?,
    currentlyPlayingPath: String?,
    onClearCurrentlyPlayingPath: () -> Unit,
    previewingFile: MediaFile?,
    onDismissPreview: () -> Unit,
    groupToConfirmClean: DuplicateGroupUi?,
    onDismissGroupConfirm: () -> Unit,
    showConfirmDeleteForeverDialog: Boolean,
    onRequestDeleteForever: () -> Unit,
    onDismissDeleteForever: () -> Unit,
    fileToEditMetadata: MediaFile?,
    onDismissEditMetadata: () -> Unit,
    showBatchRenameDialog: Boolean,
    onDismissBatchRename: () -> Unit,
    showBatchAudioMetadataDialog: Boolean,
    batchAudioTargetFiles: List<MediaFile>,
    onDismissBatchAudio: () -> Unit,
    pendingAiGroupForConsent: DuplicateGroupUi?,
    onDismissAiConsent: () -> Unit,
    pendingPresetPreview: RulePresetPreview?,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit
) {
    val appContainer = (context.applicationContext as SafaiApp).container

    previewingFile?.let { file ->
        FilePreviewSheet(
            file = file,
            onDismiss = onDismissPreview,
            onOpen = {
                val res = SafeFileActions.openFile(context, File(file.path), file.mime, diagnosticsLogger, uriString = file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onShare = {
                val res = SafeFileActions.shareFile(context, File(file.path), file.mime, diagnosticsLogger, uriString = file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            },
            onRename = { newName -> viewModel.renameFile(file.path, newName, onShowSnackbar) }
        )
    }

    groupToConfirmClean?.let { group ->
        CleanSingleGroupDialog(
            group = group,
            fileKeepOverrides = uiState.fileKeepOverrides,
            onConfirmClean = { target ->
                onDismissGroupConfirm()
                if (currentlyPlayingPath != null) {
                    runCatching { exoPlayer?.stop() }.onFailure {
                        diagnosticsLogger.logWarning(DiagnosticsSubsystem.TRASH, "Audio player stop failed", it.message)
                    }
                    onClearCurrentlyPlayingPath()
                }
                viewModel.cleanGroup(target) { batch ->
                    if (batch.failed.isNotEmpty() && batch.succeeded.isEmpty()) {
                        onShowSnackbar("Could not clean: ${batch.failed.first()}")
                    } else {
                        onShowSnackbarWithAction("Moved ${batch.succeeded.size} files to Recycle Bin", "Undo") {
                            viewModel.undoTrash(batch.succeeded.map { it.id })
                        }
                    }
                }
            },
            onDismiss = onDismissGroupConfirm
        )
    }

    if (showConfirmDeleteForeverDialog) {
        DeleteForeverConfirmDialog(
            selectedCount = uiState.totalSelectedCount,
            selectedBytes = uiState.totalSelectedBytes,
            onConfirmDeleteForever = {
                onDismissDeleteForever()
                viewModel.setReviewSheetOpen(false)
                if (currentlyPlayingPath != null) {
                    runCatching { exoPlayer?.stop() }
                    onClearCurrentlyPlayingPath()
                }
                viewModel.cleanAllSelected(permanent = true) { batch ->
                    onShowSnackbar("Permanently deleted ${Formatters.formatBytes(batch.bytes)}")
                }
            },
            onDismiss = onDismissDeleteForever
        )
    }

    fileToEditMetadata?.let { targetFile ->
        MetadataEditorDialog(
            mediaFile = targetFile,
            onSave = { path, title, artist, album ->
                viewModel.updateMetadata(path, title, artist, album) {
                    onShowSnackbar("Updated tags for ${targetFile.name}")
                }
                onDismissEditMetadata()
            },
            onDismiss = onDismissEditMetadata
        )
    }

    if (uiState.reviewSheetOpen) {
        DuplicatesReviewBottomSheet(
            selectedCount = uiState.totalSelectedCount,
            selectedBytes = uiState.totalSelectedBytes,
            onMoveToRecycleBin = {
                if (currentlyPlayingPath != null) {
                    runCatching { exoPlayer?.stop() }
                    onClearCurrentlyPlayingPath()
                }
                viewModel.cleanAllSelected(permanent = false) { batch ->
                    onShowSnackbarWithAction("Moved ${batch.succeeded.size} files to Recycle Bin", "Undo") {
                        viewModel.undoTrash(batch.succeeded.map { it.id })
                    }
                }
            },
            onRequestDeleteForever = onRequestDeleteForever,
            onDismiss = { viewModel.setReviewSheetOpen(false) }
        )
    }

    if (showBatchRenameDialog) {
        val filesToBatch = uiState.filteredGroups.flatMap { g -> g.files.map { it.file } }.distinctBy { it.path }
        BatchMetadataAndRenameDialog(
            files = filesToBatch,
            onApplyRenames = { renames ->
                coroutineScope.launch {
                    var renamedCount = 0
                    renames.forEach { (oldPath, newName) ->
                        if (File(oldPath).name != newName && appContainer.fileRepository.renameFile(oldPath, newName)) {
                            renamedCount++
                        }
                    }
                    onShowSnackbar("Successfully renamed $renamedCount file(s)")
                }
            },
            onApplyMetadata = { paths, artist, album ->
                coroutineScope.launch {
                    appContainer.fileRepository.batchUpdateMetadata(paths, artist, album)
                    onShowSnackbar("Updated tags for ${paths.size} file(s)")
                }
            },
            onDismiss = onDismissBatchRename
        )
    }

    if (showBatchAudioMetadataDialog && batchAudioTargetFiles.isNotEmpty()) {
        BatchAudioMetadataEditorDialog(
            selectedFiles = batchAudioTargetFiles,
            onSaveBatch = { updates ->
                viewModel.updateBatchFullAudioMetadata(updates) {
                    onShowSnackbar("Saved ID3 tags (Title, Artist, Album, Year) for ${updates.size} audio file(s)")
                }
                onDismissBatchAudio()
            },
            onDismiss = onDismissBatchAudio,
            onAiSuggestTags = { files -> appContainer.geminiAdvisorService.suggestAudioTagsBatch(files) },
            cloudAiEnabled = settings.cloudAiEnabled,
            onAllowCloudAi = {
                appContainer.settingsRepository.update { s ->
                    s.copy(cloudAiEnabled = true, cloudAiConsentGrantedAtMs = System.currentTimeMillis())
                }
            }
        )
    }

    pendingAiGroupForConsent?.let { consentGroup ->
        CloudAiConsentDialog(
            featureTitle = stringResource(R.string.dup_ai_consent_title),
            sharedDataSummary = stringResource(R.string.dup_ai_consent_desc),
            onAllowAndContinue = {
                onDismissAiConsent()
                coroutineScope.launch {
                    appContainer.settingsRepository.update { s ->
                        s.copy(cloudAiEnabled = true, cloudAiConsentGrantedAtMs = System.currentTimeMillis())
                    }
                    viewModel.aiPickBestForGroup(consentGroup, appContainer.geminiAdvisorService) { msg -> onShowSnackbar(msg) }
                }
            },
            onDismiss = onDismissAiConsent
        )
    }

    pendingPresetPreview?.let { preview ->
        RulePresetPreviewDialog(
            preview = preview,
            onConfirm = {
                viewModel.confirmRulePresetPreview()
                onShowSnackbar("Applied '${preview.preset.label}' keeper rule")
            },
            onDismiss = viewModel::dismissRulePresetPreview
        )
    }
}
