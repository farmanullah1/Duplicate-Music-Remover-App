package com.example.ui.duplicates

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.Formatters
import com.example.domain.model.MediaFile
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioComparePreview(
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
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    text = stringResource(R.string.compare_audio_dual_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (activeFile != null) {
                TextButton(
                    onClick = { onEditTags(activeFile) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.compare_audio_edit_tags), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))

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
                                text = stringResource(R.string.compare_audio_track_label, label, file.extension.uppercase()),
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

        var audioDisplayMode by remember { mutableIntStateOf(0) }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            FilterChip(
                selected = audioDisplayMode == 0,
                onClick = { audioDisplayMode = 0 },
                label = { Text(stringResource(R.string.compare_audio_waveform_mode), fontSize = 11.sp, maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp)) },
                colors = safaiFilterChipColors(),
                border = safaiFilterChipBorder(audioDisplayMode == 0),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = audioDisplayMode == 1,
                onClick = { audioDisplayMode = 1 },
                label = { Text(stringResource(R.string.compare_audio_spectrogram_mode), fontSize = 11.sp, maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.Equalizer, contentDescription = null, modifier = Modifier.size(14.dp)) },
                colors = safaiFilterChipColors(),
                border = safaiFilterChipBorder(audioDisplayMode == 1),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }

        Spacer(Modifier.height(Spacing.xs))

        if (audioDisplayMode == 0) {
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
            val primaryAudio = fileA ?: activeFile
            if (primaryAudio != null) {
                AudioSpectrogramVisualizer(
                    fileA = primaryAudio,
                    fileB = fileB,
                    activeTrackIndex = playerState.activeIndex,
                    isPlaying = playerState.isPlaying,
                    progressMs = playerState.positionMs
                )
            }
        }

        Spacer(Modifier.height(Spacing.xs))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(
                text = stringResource(R.string.compare_audio_ab_loop_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            FilterChip(
                selected = !playerState.loopEnabled,
                onClick = onClearLoop,
                label = { Text(stringResource(R.string.compare_audio_ab_off), fontSize = 11.sp) },
                colors = safaiFilterChipColors(),
                border = safaiFilterChipBorder(!playerState.loopEnabled),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = playerState.loopEnabled && (playerState.loopEndMs - playerState.loopStartMs == 5000L),
                onClick = { onSetLoopWindow(5) },
                label = { Text(stringResource(R.string.compare_audio_ab_5s), fontSize = 11.sp) },
                colors = safaiFilterChipColors(),
                border = safaiFilterChipBorder(playerState.loopEnabled && (playerState.loopEndMs - playerState.loopStartMs == 5000L)),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = playerState.loopEnabled && (playerState.loopEndMs - playerState.loopStartMs == 10000L),
                onClick = { onSetLoopWindow(10) },
                label = { Text(stringResource(R.string.compare_audio_ab_10s), fontSize = 11.sp) },
                colors = safaiFilterChipColors(),
                border = safaiFilterChipBorder(playerState.loopEnabled && (playerState.loopEndMs - playerState.loopStartMs == 10000L)),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            )
            if (playerState.loopEnabled) {
                Text(
                    text = "${(playerState.loopStartMs / 1000)}s - ${(playerState.loopEndMs / 1000)}s",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Gold400,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }

        Spacer(Modifier.height(Spacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (playerState.isPlaying) R.string.compare_pause else R.string.compare_play
                    ),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = if (playerState.durationMs > 0) (playerState.positionMs.toFloat() / playerState.durationMs).coerceIn(0f, 1f) else 0f,
                    onValueChange = { frac -> onSeek((frac * playerState.durationMs).toLong()) },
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
internal fun ImageComparePreview(
    files: List<MediaFile>,
    onOpenFile: (MediaFile) -> Unit
) {
    SafaiCard {
        Text(stringResource(R.string.compare_images_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
internal fun VideoComparePreview(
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
        Text(stringResource(R.string.compare_videos_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                                contentDescription = stringResource(
                                    if (isPlayingThis) R.string.compare_pause else R.string.compare_play
                                )
                            )
                        }
                        Button(
                            onClick = { onOpenFile(file) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.compare_open_btn), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DocComparePreview(
    files: List<MediaFile>,
    onOpenFile: (MediaFile) -> Unit
) {
    if (files.size >= 2 && files.take(2).any { com.example.data.scan.DocumentSimilarity.isSupportedExtension(it.extension) }) {
        CompareDocumentDiffCard(
            fileA = files[0],
            fileB = files[1],
            onOpenFile = onOpenFile
        )
        return
    }
    SafaiCard {
        Text(stringResource(R.string.compare_docs_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            files.forEach { file ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Button(
                        onClick = { onOpenFile(file) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.compare_open_btn), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}
