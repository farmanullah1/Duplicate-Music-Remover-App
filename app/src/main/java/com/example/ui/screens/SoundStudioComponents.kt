package com.example.ui.screens

import kotlin.math.sin
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.ui.components.SafaiCard
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalIsPowerSaveMode
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success

@Composable
internal fun SoundTrackPreviewCard(
    track: SynthesizedTrack,
    isPlaying: Boolean,
    playbackPositionMs: Long,
    durationMs: Long,
    onSeekRatio: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSaveToDevice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val effectiveDurationMs = durationMs.coerceAtLeast(track.durationSeconds * 1000L)
    SafaiCard(
        modifier = modifier.fillMaxWidth(),
        tonal = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.genre} · ${track.bpm} BPM · ${track.musicalKey}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (track.isSavedToDevice) {
                Surface(
                    color = Success.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Success, modifier = Modifier.size(12.dp))
                        Text("Saved", style = MaterialTheme.typography.labelSmall, color = Success, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        Text(
            text = track.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(Spacing.md))

        InteractiveSynthWaveform(
            isPlaying = isPlaying,
            progressRatio = if (effectiveDurationMs > 0) (playbackPositionMs.toFloat() / effectiveDurationMs).coerceIn(0f, 1f) else 0f,
            enabled = durationMs > 0L,
            onSeek = onSeekRatio
        )

        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                val posStr = Formatters.formatDuration(playbackPositionMs)
                val durStr = Formatters.formatDuration(effectiveDurationMs)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(posStr, style = MonoMetricStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(durStr, style = MonoMetricStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            OutlinedButton(
                onClick = onSaveToDevice,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                enabled = !track.isSavedToDevice,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Save WAV",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun InteractiveSynthWaveform(
    isPlaying: Boolean,
    progressRatio: Float,
    onSeek: (Float) -> Unit,
    enabled: Boolean = true,
    barCount: Int = 36,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current || LocalIsPowerSaveMode.current
    val pulse = if (isPlaying && !reduceMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "synth_wave")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0.8f,
            targetValue = 1.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(350, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "synth_pulse"
        )
        animated
    } else 1.0f

    val activeWaveColor = MaterialTheme.colorScheme.primary
    val inactiveWaveColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val clampedProgress = progressRatio.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("sound_studio_waveform")
            .pointerInput(enabled) {
                detectTapGestures { offset ->
                    if (enabled && size.width > 0) {
                        onSeek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(enabled) {
                detectHorizontalDragGestures { change, _ ->
                    if (enabled && size.width > 0) {
                        change.consume()
                        onSeek((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            .semantics {
                contentDescription = "Audio playback waveform scrubber"
                stateDescription = "${(clampedProgress * 100).toInt()} percent played"
                setProgress { target ->
                    if (enabled) {
                        onSeek(target.coerceIn(0f, 1f))
                        true
                    } else {
                        false
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val totalWidth = size.width
            val canvasHeight = size.height
            val spacing = 2.dp.toPx()
            val barWidth = ((totalWidth - (spacing * (barCount - 1))) / barCount).coerceAtLeast(1.dp.toPx())
            val playedIndex = (clampedProgress * barCount).toInt()

            for (i in 0 until barCount) {
                val ratio = i.toFloat() / barCount
                val baseAmp = (0.25f + 0.75f * sin(ratio * Math.PI)).toFloat()
                val liveAmp = if (isPlaying && i <= playedIndex) {
                    val factor = if (i % 2 == 0) pulse else (2.1f - pulse)
                    (baseAmp * factor).coerceIn(0.15f, 1f)
                } else baseAmp

                val h = (canvasHeight * liveAmp * 0.85f).coerceAtLeast(4.dp.toPx())
                val x = i * (barWidth + spacing)
                val y = (canvasHeight - h) / 2f
                val color = if (i <= playedIndex) activeWaveColor else inactiveWaveColor

                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}
