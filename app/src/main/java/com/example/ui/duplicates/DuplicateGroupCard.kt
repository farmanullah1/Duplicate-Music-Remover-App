package com.example.ui.duplicates

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.MemberUi
import com.example.ui.components.*
import com.example.ui.theme.*

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun DuplicateGroupCard(
    group: DuplicateGroupUi,
    fileKeepOverrides: Map<String, Boolean>,
    onToggleKeep: (String) -> Unit,
    onCompare: () -> Unit,
    onNotDuplicate: () -> Unit,
    onCleanGroup: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectStrategy: ((KeepStrategy) -> Unit)? = null,
    onEditTags: ((MediaFile) -> Unit)? = null,
    onBatchEditTags: ((List<MediaFile>) -> Unit)? = null,
    currentlyPlayingPath: String? = null,
    onTogglePlayAudio: ((MediaFile) -> Unit)? = null,
    playingProgressMs: Long = 0L,
    onInspectFile: ((MediaFile) -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    onIgnoreFolder: ((String) -> Unit)? = null,
    isAiPicking: Boolean = false,
    aiRationale: String? = null,
    onAiPickBest: (() -> Unit)? = null
) {
    val keeperMember = group.files.find { it.recommendedKeep } ?: group.files.first()

    SafaiCard(
        modifier = modifier.fillMaxWidth(),
        tonal = true
    ) {
        // Group Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {}
            ) {
                CategoryBadge(group.category)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = keeperMember.file.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        ConfidenceBadge(group.score)
                        Text(
                            text = when (group.matchType) {
                                MatchType.EXACT_CONTENT -> stringResource(R.string.compare_match_exact)
                                MatchType.SIMILAR_IMAGE -> stringResource(R.string.compare_match_similar_image, (group.score * 100).toInt())
                                MatchType.SIMILAR_VIDEO -> stringResource(R.string.compare_match_similar_video, (group.score * 100).toInt())
                                MatchType.SIMILAR_DOCUMENT -> stringResource(R.string.compare_match_similar_doc, (group.score * 100).toInt())
                                MatchType.SAME_AUDIO_TAGS -> stringResource(R.string.compare_match_same_tags)
                                MatchType.NAME_VARIATION -> stringResource(R.string.compare_match_name_variation)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = Formatters.formatBytes(group.reclaimableBytes),
                    style = MonoMetricStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                if (onSelectStrategy != null) {
                    var showStrategyMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showStrategyMenu = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.dup_card_selection_helpers_cd))
                        }
                        DropdownMenu(
                            expanded = showStrategyMenu,
                            onDismissRequest = { showStrategyMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.dup_card_keep_newest)) },
                                onClick = {
                                    showStrategyMenu = false
                                    onSelectStrategy(KeepStrategy.NEWEST)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.dup_card_keep_oldest)) },
                                onClick = {
                                    showStrategyMenu = false
                                    onSelectStrategy(KeepStrategy.OLDEST)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.dup_card_keep_largest)) },
                                onClick = {
                                    showStrategyMenu = false
                                    onSelectStrategy(KeepStrategy.LARGEST)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.dup_card_keep_priority_folder)) },
                                onClick = {
                                    showStrategyMenu = false
                                    onSelectStrategy(KeepStrategy.PRIORITY_FOLDER)
                                }
                            )
                            if (group.category == MediaCategory.IMAGE) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.dup_card_keep_sharpest)) },
                                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CatImage) },
                                    onClick = {
                                        showStrategyMenu = false
                                        onSelectStrategy(KeepStrategy.SHARPEST)
                                    }
                                )
                            }
                            if (group.category == MediaCategory.AUDIO && onBatchEditTags != null) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.dup_card_edit_id3)) },
                                    leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, tint = CatAudio) },
                                    onClick = {
                                        showStrategyMenu = false
                                        onBatchEditTags(group.files.map { it.file })
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Audio comparison badge if comparing multiple audio tracks
        if (group.category == MediaCategory.AUDIO && group.files.size >= 2) {
            Spacer(Modifier.height(Spacing.xs))
            val fileA = group.files[0].file
            val fileB = group.files[1].file
            WaveformDifferenceBadge(
                fileA = fileA,
                fileB = fileB,
                isExactMatch = group.matchType == MatchType.EXACT_CONTENT
            )
        }

        if (!aiRationale.isNullOrBlank()) {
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
                        text = aiRationale,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(Spacing.xs))

        // File Rows
        group.files.forEach { member ->
            val isKeep = fileKeepOverrides[member.file.path] ?: member.recommendedKeep
            val isAudioPlaying = currentlyPlayingPath == member.file.path

            DuplicateMemberRow(
                member = member,
                isKeep = isKeep,
                onToggle = { onToggleKeep(member.file.path) },
                onEditTags = onEditTags,
                isPlayingAudio = isAudioPlaying,
                onTogglePlayAudio = { onTogglePlayAudio?.invoke(member.file) },
                playingProgressMs = if (isAudioPlaying) playingProgressMs else 0L,
                onInspectFile = onInspectFile,
                onShowMessage = onShowMessage,
                onIgnoreFolder = onIgnoreFolder
            )
            Spacer(Modifier.height(Spacing.xs))
        }

        Spacer(Modifier.height(Spacing.xs))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(Spacing.sm))

        // Footer Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                OutlinedButton(
                    onClick = onCompare,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSm)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.dup_compare),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = onNotDuplicate,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dup_not_duplicate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (group.category == MediaCategory.AUDIO && onBatchEditTags != null) {
                    IconButton(
                        onClick = { onBatchEditTags(group.files.map { it.file }) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = stringResource(R.string.dup_card_edit_id3),
                            tint = CatAudio,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (group.category == MediaCategory.IMAGE && group.files.size >= 2 && onAiPickBest != null) {
                    OutlinedButton(
                        onClick = onAiPickBest,
                        enabled = !isAiPicking,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dup_ai_pick_best_${group.id}")
                    ) {
                        if (isAiPicking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(Sizes.iconSm)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(if (isAiPicking) R.string.dup_card_ai_picking else R.string.dup_card_ai_pick_best),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Button(
                onClick = onCleanGroup,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.dup_clean_group),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DuplicateMemberRow(
    member: MemberUi,
    isKeep: Boolean,
    onToggle: () -> Unit,
    onEditTags: ((MediaFile) -> Unit)? = null,
    isPlayingAudio: Boolean = false,
    onTogglePlayAudio: (() -> Unit)? = null,
    playingProgressMs: Long = 0L,
    onInspectFile: ((MediaFile) -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    onIgnoreFolder: ((String) -> Unit)? = null
) {
    val file = member.file
    val context = androidx.compose.ui.platform.LocalContext.current
    val diagnostics = com.example.di.LocalAppContainer.current.diagnosticsLogger
    var showContextMenu by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }

    val semantic = com.example.ui.theme.LocalSemanticColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isKeep) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isKeep) semantic.keep.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onToggle,
                onLongClick = { showContextMenu = true }
            )
    ) {
        Column(modifier = Modifier.padding(Spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                ThumbnailImage(file = file, size = Sizes.thumb)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = file.folder,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val metaDetail = when (file.category) {
                        MediaCategory.AUDIO -> {
                            val br = file.bitrateKbps?.let { "$it kbps · " } ?: ""
                            val dur = file.durationMs?.let { Formatters.formatDuration(it) + " · " } ?: ""
                            "$br$dur${Formatters.formatBytes(file.sizeBytes)}"
                        }
                        MediaCategory.IMAGE -> {
                            val res = if ((file.width ?: 0) > 0) "${file.width}×${file.height} · " else ""
                            "$res${Formatters.formatBytes(file.sizeBytes)}"
                        }
                        MediaCategory.VIDEO -> {
                            val res = if ((file.width ?: 0) > 0) "${file.width}×${file.height} · " else ""
                            val dur = file.durationMs?.let { Formatters.formatDuration(it) + " · " } ?: ""
                            "$res$dur${Formatters.formatBytes(file.sizeBytes)}"
                        }
                        else -> {
                            "${Formatters.formatDate(file.modifiedMs)} · ${Formatters.formatBytes(file.sizeBytes)}"
                        }
                    }
                    Text(
                        text = metaDetail,
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (file.category == MediaCategory.IMAGE) {
                        Spacer(Modifier.height(3.dp))
                        PhotoQualityBadge(filePath = file.path)
                    }
                }

                // Audio quick play audition button
                if (file.category == MediaCategory.AUDIO && onTogglePlayAudio != null) {
                    IconButton(
                        onClick = onTogglePlayAudio,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (isPlayingAudio) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlayingAudio) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlayingAudio) R.string.dup_card_audition_pause_cd else R.string.dup_card_audition_play_cd
                                ),
                                tint = if (isPlayingAudio) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // 1-tap Ignore Folder button + KEEP / REMOVE Toggle Button
                if (onIgnoreFolder != null && file.folder.isNotBlank()) {
                    OneTapIgnoreFolderButton(
                        folderPath = file.folder,
                        compact = true,
                        onIgnoreFolder = onIgnoreFolder
                    )
                }

                KeepRemoveToggle(
                    isKeep = isKeep,
                    onToggle = onToggle
                )
            }

            // Audio Waveform Visualizer
            if (file.category == MediaCategory.AUDIO) {
                Spacer(Modifier.height(4.dp))
                AudioWaveformVisualizer(
                    file = file,
                    isPlaying = isPlayingAudio,
                    progressMs = playingProgressMs,
                    durationMs = file.durationMs ?: 1000L,
                    height = 24.dp,
                    barCount = 30
                )
            }

            if (isKeep && !member.reason.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = Gold400,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = stringResource(R.string.dup_card_why_keep, member.reason.orEmpty()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp
                    )
                }
            } else if (!isKeep && !member.reason.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = member.reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }
        }

        DropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.dup_card_ctx_open)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    val res = com.example.core.SafeFileActions.openFile(context, java.io.File(file.path), file.mime, diagnostics, uriString = file.uri)
                    if (!res.success) {
                        val msg = res.message ?: context.getString(R.string.dup_card_ctx_cannot_open)
                        onShowMessage?.invoke(msg)
                    }
                }
            )

            if (file.category == MediaCategory.AUDIO && onEditTags != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dup_card_ctx_edit_audio_tags)) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        showContextMenu = false
                        onEditTags(file)
                    }
                )
            }

            DropdownMenuItem(
                text = { Text(stringResource(R.string.dup_card_ctx_share)) },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    val res = com.example.core.SafeFileActions.shareFile(context, java.io.File(file.path), file.mime, diagnostics, uriString = file.uri)
                    if (!res.success) {
                        val msg = res.message ?: context.getString(R.string.dup_card_ctx_cannot_share)
                        onShowMessage?.invoke(msg)
                    }
                }
            )

            DropdownMenuItem(
                text = { Text(stringResource(R.string.dup_card_ctx_copy_path)) },
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cb.setPrimaryClip(android.content.ClipData.newPlainText(context.getString(R.string.w22_file_path_f7585), file.path))
                    onShowMessage?.invoke(context.getString(R.string.dup_card_ctx_path_copied))
                }
            )

            DropdownMenuItem(
                text = { Text(stringResource(R.string.dup_card_ctx_inspect_rename)) },
                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    if (onInspectFile != null) {
                        onInspectFile(file)
                    } else {
                        showDetailsDialog = true
                    }
                }
            )

            if (onIgnoreFolder != null && file.folder.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dup_card_ctx_ignore_folder)) },
                    leadingIcon = { Icon(Icons.Rounded.FolderOff, contentDescription = null) },
                    onClick = {
                        showContextMenu = false
                        onIgnoreFolder(file.folder)
                    }
                )
            }
        }
    }

    if (showDetailsDialog) {
        val unknownType = stringResource(R.string.dup_card_details_unknown)
        com.example.ui.components.GlassDialog(
            onDismissRequest = { showDetailsDialog = false },
            icon = Icons.Rounded.Info,
            title = stringResource(R.string.dup_card_details_title),
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(stringResource(R.string.dup_card_details_name, file.name), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.dup_card_details_folder, file.folder), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.dup_card_details_path, file.path), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.dup_card_details_size, Formatters.formatBytes(file.sizeBytes), file.sizeBytes), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.dup_card_details_modified, Formatters.formatDate(file.modifiedMs)), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.dup_card_details_type, file.mime ?: unknownType, file.category.name), style = MaterialTheme.typography.bodySmall)
                    if (!file.title.isNullOrBlank()) {
                        Text(stringResource(R.string.dup_card_details_title_tag, file.title), style = MaterialTheme.typography.bodySmall)
                    }
                    if (!file.artist.isNullOrBlank()) {
                        Text(stringResource(R.string.dup_card_details_artist, file.artist), style = MaterialTheme.typography.bodySmall)
                    }
                    if (!file.album.isNullOrBlank()) {
                        Text(stringResource(R.string.dup_card_details_album, file.album), style = MaterialTheme.typography.bodySmall)
                    }
                    file.durationMs?.takeIf { it > 0L }?.let { dur ->
                        Text(stringResource(R.string.dup_card_details_duration, Formatters.formatDuration(dur)), style = MaterialTheme.typography.bodySmall)
                    }
                    if ((file.bitrateKbps ?: 0) > 0) {
                        Text(stringResource(R.string.dup_card_details_bitrate, file.bitrateKbps ?: 0), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showDetailsDialog = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.dup_card_close))
                }
            }
        )
    }
}

@Composable
fun KeepRemoveToggle(
    isKeep: Boolean,
    onToggle: () -> Unit
) {
    val semantic = com.example.ui.theme.LocalSemanticColors.current
    val bgColor by animateColorAsState(
        targetValue = if (isKeep) semantic.keep.copy(alpha = 0.16f) else semantic.trash.copy(alpha = 0.18f),
        label = "toggle_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (isKeep) semantic.keep else semantic.trash,
        label = "toggle_text"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isKeep) semantic.keep.copy(alpha = 0.5f) else semantic.trash.copy(alpha = 0.5f),
        label = "toggle_border"
    )

    val stateText = stringResource(
        if (isKeep) R.string.dup_toggle_keep_state else R.string.dup_toggle_remove_state
    )

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
            .semantics { stateDescription = stateText }
            .clickable(role = Role.Switch, onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.heightIn(min = 36.dp),
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (isKeep) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircle,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(if (isKeep) R.string.dup_toggle_keep else R.string.dup_toggle_remove),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }
        }
    }
}
