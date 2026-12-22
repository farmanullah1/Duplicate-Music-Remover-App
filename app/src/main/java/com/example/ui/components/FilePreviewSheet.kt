package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.example.ui.theme.GlassTokens
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.core.Formatters
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.theme.Danger
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Warning
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilePreviewSheet(
    file: MediaFile,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: ((String) -> Unit)? = null,
    onLockInVault: (() -> Unit)? = null,
    onMoveToTrash: (() -> Unit)? = null,
    onSecureShred: (() -> Unit)? = null,
    ocrTextSnippet: String? = null,
    ocrTags: List<String> = emptyList(),
    corruptReason: String? = null,
    hasExifGps: Boolean = false
) {
    GlassBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("file_preview_sheet")
    ) {
        FilePreviewContent(
            file = file,
            onOpen = onOpen,
            onShare = onShare,
            onRename = if (onRename != null) {
                { newName ->
                    onRename(newName)
                    onDismiss()
                }
            } else null,
            onLockInVault = if (onLockInVault != null) {
                {
                    onLockInVault()
                    onDismiss()
                }
            } else null,
            onMoveToTrash = if (onMoveToTrash != null) {
                {
                    onMoveToTrash()
                    onDismiss()
                }
            } else null,
            onSecureShred = if (onSecureShred != null) {
                {
                    onSecureShred()
                    onDismiss()
                }
            } else null,
            ocrTextSnippet = ocrTextSnippet,
            ocrTags = ocrTags,
            corruptReason = corruptReason,
            hasExifGps = hasExifGps,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.xl)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilePreviewContent(
    file: MediaFile,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    onRename: ((String) -> Unit)? = null,
    onLockInVault: (() -> Unit)? = null,
    onMoveToTrash: (() -> Unit)? = null,
    onSecureShred: (() -> Unit)? = null,
    ocrTextSnippet: String? = null,
    ocrTags: List<String> = emptyList(),
    corruptReason: String? = null,
    hasExifGps: Boolean = false
) {
    val context = LocalContext.current
    var editingName by remember(file.path) { mutableStateOf(false) }
    var draftName by remember(file.path, file.name) { mutableStateOf(file.name) }
    var nameError by remember(file.path) { mutableStateOf<String?>(null) }
    var showShredConfirm by remember(file.path) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            ThumbnailImage(file = file, size = 72.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    CategoryBadge(file.category)
                    Text(
                        text = Formatters.formatBytes(file.sizeBytes),
                        style = MonoMetricStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = stringResource(
                        R.string.preview_modified_at,
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(file.modifiedMs))
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!corruptReason.isNullOrBlank() || hasExifGps) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                if (!corruptReason.isNullOrBlank()) {
                    SafetyBadgeChip(
                        text = corruptReason,
                        icon = Icons.Rounded.BrokenImage,
                        tint = Danger,
                        modifier = Modifier.testTag("preview_corrupt_badge")
                    )
                }
                if (hasExifGps) {
                    SafetyBadgeChip(
                        text = stringResource(R.string.preview_exif_gps_badge),
                        icon = Icons.Rounded.PrivacyTip,
                        tint = Warning,
                        modifier = Modifier.testTag("preview_exif_gps_badge")
                    )
                }
            }
        }

        if (isPlayableAudio(file) || isPlayableVideo(file)) {
            InlineMediaPreviewPlayer(
                file = file,
                isVideo = isPlayableVideo(file),
                onFallbackOpen = onOpen
            )
        }

        Surface(
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.preview_location_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = file.path,
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = buildList {
                    val mimeVal = file.mime
                    if (!mimeVal.isNullOrBlank()) add(mimeVal)
                    if (file.width != null && file.height != null) add("${file.width}x${file.height}")
                    val dur = file.durationMs
                    if (dur != null && dur > 0L) add(Formatters.formatDuration(dur))
                    val bps = file.bitrateKbps
                    if (bps != null && bps > 0) add("$bps kbps")
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (!ocrTextSnippet.isNullOrBlank() || ocrTags.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preview_ocr_card")
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.preview_ocr_title),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (ocrTags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ocrTags.forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = tag,
                                        style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (!ocrTextSnippet.isNullOrBlank()) {
                        Text(
                            text = ocrTextSnippet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (editingName && onRename != null) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = {
                        draftName = it
                        nameError = null
                    },
                    label = { Text(stringResource(R.string.preview_rename_label)) },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth().testTag("preview_rename_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { editingName = false },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.dup_dialog_cancel))
                    }
                    Spacer(Modifier.width(Spacing.xs))
                    Button(
                        onClick = {
                            val trimmed = draftName.trim()
                            when {
                                trimmed.isBlank() -> nameError = context.getString(R.string.preview_rename_empty_err)
                                trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains('\u0000') ->
                                    nameError = context.getString(R.string.preview_rename_invalid_err)
                                else -> {
                                    onRename(trimmed)
                                    editingName = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("preview_rename_confirm")
                    ) {
                        Text(stringResource(R.string.preview_rename_save))
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            OutlinedButton(
                onClick = onOpen,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_open_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.preview_action_open), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onShare,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_share_btn")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.preview_action_share), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onRename != null) {
                OutlinedButton(
                    onClick = { editingName = !editingName },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_rename_btn")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.preview_action_rename), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (onLockInVault != null || onMoveToTrash != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                if (onLockInVault != null) {
                    FilledTonalButton(
                        onClick = onLockInVault,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_vault_btn")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.preview_action_vault), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (onMoveToTrash != null) {
                    Button(
                        onClick = onMoveToTrash,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_trash_btn")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.preview_action_trash), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        if (onSecureShred != null) {
            OutlinedButton(
                onClick = { showShredConfirm = true },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("preview_shred_btn")
            ) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.preview_action_shred), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    if (showShredConfirm && onSecureShred != null) {
        GlassDialog(
            onDismissRequest = { showShredConfirm = false },
            icon = Icons.Rounded.WarningAmber,
            title = stringResource(R.string.preview_shred_dialog_title),
            text = {
                Text(
                    stringResource(
                        R.string.preview_shred_dialog_body,
                        file.name,
                        Formatters.formatBytes(file.sizeBytes),
                        com.example.data.privacy.SecureShredder.FLASH_STORAGE_DISCLAIMER
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showShredConfirm = false
                        onSecureShred()
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_shred_btn")
                ) {
                    Text(stringResource(R.string.preview_shred_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showShredConfirm = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("cancel_shred_btn")
                ) {
                    Text(stringResource(R.string.dup_dialog_cancel))
                }
            }
        )
    }
}

private fun isPlayableAudio(file: MediaFile): Boolean {
    val ext = file.extension.lowercase()
    val mime = file.mime.orEmpty().lowercase()
    return file.category == MediaCategory.AUDIO ||
        mime.startsWith("audio/") ||
        ext in setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "amr", "3ga", "wma")
}

private fun isPlayableVideo(file: MediaFile): Boolean {
    val ext = file.extension.lowercase()
    val mime = file.mime.orEmpty().lowercase()
    return file.category == MediaCategory.VIDEO ||
        mime.startsWith("video/") ||
        ext in setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v")
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun InlineMediaPreviewPlayer(
    file: MediaFile,
    isVideo: Boolean,
    onFallbackOpen: () -> Unit
) {
    val context = LocalContext.current
    val hasSource = remember(file.path, file.uri) {
        !file.uri.isNullOrBlank() || File(file.path).let { it.exists() && it.length() > 0L }
    }
    var isPlaying by remember(file.path) { mutableStateOf(false) }
    var positionMs by remember(file.path) { mutableLongStateOf(0L) }
    var durationMs by remember(file.path) { mutableLongStateOf((file.durationMs ?: 0L).coerceAtLeast(0L)) }

    val exoPlayer = remember(file.path, hasSource) {
        if (!hasSource) null
        else runCatching {
            val uri = file.uri?.let { Uri.parse(it) } ?: Uri.fromFile(File(file.path))
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = false
            }
        }.getOrNull()
    }

    DisposableEffect(exoPlayer, file.path) {
        val player = exoPlayer
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player != null) {
                    val d = player.duration
                    if (d > 0L) durationMs = d
                } else if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    positionMs = 0L
                    player?.seekTo(0L)
                    player?.pause()
                }
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
            runCatching {
                player?.pause()
                player?.release()
            }
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (isActive && isPlaying) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0L) durationMs = player.duration
            kotlinx.coroutines.delay(200)
        }
    }

    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preview_media_player_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            if (isVideo && exoPlayer != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                this.player = exoPlayer
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { view ->
                            if (view.player != exoPlayer) view.player = exoPlayer
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                FilledIconButton(
                    onClick = {
                        val player = exoPlayer
                        if (player == null) {
                            onFallbackOpen()
                        } else if (player.isPlaying) {
                            player.pause()
                        } else {
                            player.play()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("preview_media_play_btn")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.preview_pause_cd else R.string.preview_play_cd)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val sliderValue = if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Slider(
                        value = sliderValue,
                        onValueChange = { frac ->
                            val target = (frac * durationMs).toLong()
                            positionMs = target
                            exoPlayer?.seekTo(target)
                        },
                        enabled = exoPlayer != null && durationMs > 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("preview_media_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = Formatters.formatDuration(positionMs),
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (durationMs > 0L) Formatters.formatDuration(durationMs) else stringResource(if (isVideo) R.string.preview_video_label else R.string.preview_audio_label),
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}


