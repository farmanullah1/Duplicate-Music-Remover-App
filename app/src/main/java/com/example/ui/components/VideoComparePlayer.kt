package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.core.Formatters
import com.example.domain.model.MediaFile
import com.example.ui.theme.CatVideo
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import kotlinx.coroutines.delay
import java.io.File

/**
 * Synchronized Dual Video Player for side-by-side or stacked duplicate comparison.
 * Keeps both video streams locked to the same playhead millisecond and provides
 * seamless instant audio switching between Video A and Video B.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoComparePlayer(
    fileA: MediaFile,
    fileB: MediaFile,
    onOpenFile: (MediaFile) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var audioSourceIndex by remember { mutableIntStateOf(0) } // 0: A, 1: B, 2: Mute
    var layoutMode by remember { mutableIntStateOf(0) } // 0: Side-by-side, 1: Stacked
    var playbackSpeed by remember { mutableFloatStateOf(1f) }

    val extraA by produceState<VideoExtraMetadata?>(null, fileA.path) {
        value = VideoCompareAdvisor.loadExtraMetadata(context, fileA)
    }
    val extraB by produceState<VideoExtraMetadata?>(null, fileB.path) {
        value = VideoCompareAdvisor.loadExtraMetadata(context, fileB)
    }
    val advice = remember(fileA, fileB, extraA, extraB) {
        VideoCompareAdvisor.analyze(fileA, fileB, extraA, extraB)
    }

    fun resolveUri(f: MediaFile): Uri {
        return f.uri?.let { Uri.parse(it) } ?: Uri.fromFile(File(f.path))
    }

    val playerA = remember {
        runCatching {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ALL
                volume = 1f
            }
        }.getOrNull()
    }
    val playerB = remember {
        runCatching {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ALL
                volume = 0f
            }
        }.getOrNull()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { playerA?.release() }
            runCatching { playerB?.release() }
        }
    }

    DisposableEffect(playerA, playerB, fileA.path, fileB.path) {
        isPlaying = false
        currentPositionMs = 0L
        durationMs = 0L
        val uriA = resolveUri(fileA)
        val uriB = resolveUri(fileB)
        runCatching {
            playerA?.pause()
            playerB?.pause()
            playerA?.setMediaItem(MediaItem.fromUri(uriA))
            playerB?.setMediaItem(MediaItem.fromUri(uriB))
            playerA?.prepare()
            playerB?.prepare()
        }

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val maxDur = maxOf(playerA?.duration ?: 0L, playerB?.duration ?: 0L)
                    if (maxDur > 0) durationMs = maxDur
                }
            }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        playerA?.addListener(listener)

        onDispose {
            playerA?.removeListener(listener)
            runCatching {
                playerA?.pause()
                playerB?.pause()
            }
        }
    }

    // Apply Audio switching
    LaunchedEffect(audioSourceIndex) {
        when (audioSourceIndex) {
            0 -> {
                playerA?.volume = 1f
                playerB?.volume = 0f
            }
            1 -> {
                playerA?.volume = 0f
                playerB?.volume = 1f
            }
            else -> {
                playerA?.volume = 0f
                playerB?.volume = 0f
            }
        }
    }

    // Apply synchronized playback speed
    LaunchedEffect(playbackSpeed, playerA, playerB) {
        runCatching {
            playerA?.setPlaybackSpeed(playbackSpeed)
            playerB?.setPlaybackSpeed(playbackSpeed)
        }
    }

    // Position polling
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val posA = playerA?.currentPosition ?: 0L
            val posB = playerB?.currentPosition ?: 0L
            currentPositionMs = posA
            val diff = posA - posB
            if (kotlin.math.abs(diff) > 150) {
                playerB?.seekTo(posA)
            }
            delay(50)
        }
    }

    fun togglePlay() {
        val pA = playerA ?: return
        val pB = playerB
        if (isPlaying) {
            pA.pause()
            pB?.pause()
        } else {
            val pos = pA.currentPosition
            pB?.seekTo(pos)
            pA.play()
            pB?.play()
        }
    }

    fun seekTo(posMs: Long) {
        val clamped = posMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
        playerA?.seekTo(clamped)
        playerB?.seekTo(clamped)
        currentPositionMs = clamped
    }

    SafaiCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = CatVideo,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_compare_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = layoutMode == 0,
                        onClick = { layoutMode = 0 },
                        label = { Text(stringResource(R.string.video_compare_split), fontSize = 11.sp, maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(layoutMode == 0),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("compare_video_layout_split")
                    )
                    FilterChip(
                        selected = layoutMode == 1,
                        onClick = { layoutMode = 1 },
                        label = { Text(stringResource(R.string.video_compare_stacked), fontSize = 11.sp, maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(layoutMode == 1),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("compare_video_layout_stacked")
                    )
                }
            }

            // Video Panels
            if (layoutMode == 0) {
                // Side-by-side
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        VideoPlayerPanel(
                            player = playerA,
                            label = "Video A",
                            file = fileA,
                            isAudioActive = audioSourceIndex == 0,
                            onOpenFile = { onOpenFile(fileA) }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        VideoPlayerPanel(
                            player = playerB,
                            label = "Video B",
                            file = fileB,
                            isAudioActive = audioSourceIndex == 1,
                            onOpenFile = { onOpenFile(fileB) }
                        )
                    }
                }
            } else {
                // Stacked
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        VideoPlayerPanel(
                            player = playerA,
                            label = "Video A",
                            file = fileA,
                            isAudioActive = audioSourceIndex == 0,
                            onOpenFile = { onOpenFile(fileA) }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        VideoPlayerPanel(
                            player = playerB,
                            label = "Video B",
                            file = fileB,
                            isAudioActive = audioSourceIndex == 1,
                            onOpenFile = { onOpenFile(fileB) }
                        )
                    }
                }
            }

            // Synchronized Scrubber Timeline
            Column(modifier = Modifier.fillMaxWidth()) {
                val sliderValue = if (durationMs > 0) {
                    (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f

                Slider(
                    value = sliderValue,
                    onValueChange = { frac ->
                        val target = (frac * durationMs).toLong()
                        seekTo(target)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("compare_video_scrubber")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Formatters.formatDuration(currentPositionMs),
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatDuration(durationMs),
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Controls Row: Play/Pause, +/-5s, +/-0.5s, Speed, Audio Toggle
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { seekTo(currentPositionMs - 5000L) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Replay5, contentDescription = stringResource(R.string.video_compare_back_5s_cd), modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { seekTo(currentPositionMs - 500L) },
                        modifier = Modifier.size(48.dp).testTag("compare_video_step_back")
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.video_compare_step_back_cd), modifier = Modifier.size(20.dp))
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("compare_video_play_btn")
                            .clickable { togglePlay() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlaying) R.string.video_compare_pause_cd else R.string.video_compare_play_cd
                                ),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { seekTo(currentPositionMs + 500L) },
                        modifier = Modifier.size(48.dp).testTag("compare_video_step_forward")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.video_compare_step_forward_cd), modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { seekTo(currentPositionMs + 5000L) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Forward5, contentDescription = stringResource(R.string.video_compare_forward_5s_cd), modifier = Modifier.size(20.dp))
                    }
                }

                // Speed & Audio Selection Chips
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val speedText = if (playbackSpeed < 1f) "0.5" else "1"
                    FilterChip(
                        selected = playbackSpeed < 1f,
                        onClick = { playbackSpeed = if (playbackSpeed < 1f) 1f else 0.5f },
                        label = { Text(stringResource(R.string.video_compare_speed_label, speedText), fontSize = 11.sp, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = stringResource(R.string.video_compare_speed_cd), modifier = Modifier.size(14.dp)) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(playbackSpeed < 1f),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("compare_video_speed_chip")
                    )
                    FilterChip(
                        selected = audioSourceIndex == 0,
                        onClick = { audioSourceIndex = 0 },
                        label = { Text(stringResource(R.string.video_compare_audio_a), fontSize = 11.sp, maxLines = 1) },
                        leadingIcon = {
                            if (audioSourceIndex == 0) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(audioSourceIndex == 0),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = audioSourceIndex == 1,
                        onClick = { audioSourceIndex = 1 },
                        label = { Text(stringResource(R.string.video_compare_audio_b), fontSize = 11.sp, maxLines = 1) },
                        leadingIcon = {
                            if (audioSourceIndex == 1) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(audioSourceIndex == 1),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    IconButton(
                        onClick = { audioSourceIndex = if (audioSourceIndex == 2) 0 else 2 },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (audioSourceIndex == 2) Icons.AutoMirrored.Rounded.VolumeMute else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.video_compare_mute_cd),
                            tint = if (audioSourceIndex == 2) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Specs Quick Comparison with winner badges
            VideoCompareSpecsFooter(
                fileA = fileA,
                fileB = fileB,
                extraA = extraA,
                extraB = extraB,
                advice = advice
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerPanel(
    player: ExoPlayer?,
    label: String,
    file: MediaFile,
    isAudioActive: Boolean,
    onOpenFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .background(Color.Black)
            .border(
                width = if (isAudioActive) 1.5.dp else 1.dp,
                color = if (isAudioActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.15f),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        this.player = player
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.player != player) {
                        view.player = player
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Overlay Badge
        Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(bottomEnd = 8.dp),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = label,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
                if (isAudioActive) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Active Audio",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        // External Open Button (48dp accessible hit target)
        IconButton(
            onClick = onOpenFile,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(48.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open video in system player",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // File name bottom pill
        Surface(
            color = Color.Black.copy(alpha = 0.6f),
            shape = RoundedCornerShape(topStart = 6.dp),
            modifier = Modifier.align(Alignment.BottomEnd)
        ) {
            Text(
                text = file.name,
                color = Color.White,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}
