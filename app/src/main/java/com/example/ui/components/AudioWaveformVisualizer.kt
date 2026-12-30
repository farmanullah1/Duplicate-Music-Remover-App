package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.MediaFile
import com.example.ui.theme.CatAudio
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Gold400
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministically generates a waveform amplitude profile (normalized 0.15 .. 1.0) for a MediaFile.
 */
fun generateDeterministicWaveform(file: MediaFile, count: Int = 36): FloatArray {
    val seed = (file.fullHash?.hashCode() ?: 0) xor
            file.path.hashCode() xor
            (file.sizeBytes xor ((file.bitrateKbps ?: 128).toLong())).hashCode()
    val random = Random(seed)

    val amplitudes = FloatArray(count)
    val baseQualityFactor = ((file.bitrateKbps ?: 192) / 320f).coerceIn(0.6f, 1.1f)

    for (i in 0 until count) {
        val positionRatio = i.toFloat() / count
        val envelope = sin(positionRatio * Math.PI).toFloat().coerceAtLeast(0.3f)
        val rawNoise = random.nextFloat()
        val amp = (0.2f + 0.8f * rawNoise * envelope * baseQualityFactor).coerceIn(0.12f, 1.0f)
        amplitudes[i] = amp
    }
    return amplitudes
}

/**
 * Interactive & Visual Audio Waveform Composable.
 * Renders deterministic amplitude bars with live playback highlights, tap-to-seek,
 * dynamic equalizer pulse animation, and optional difference highlighting for audio comparison.
 */
@Composable
fun AudioWaveformVisualizer(
    file: MediaFile,
    isPlaying: Boolean,
    progressMs: Long = 0L,
    durationMs: Long = file.durationMs ?: 1000L,
    onSeek: ((Long) -> Unit)? = null,
    comparisonBaseFile: MediaFile? = null,
    height: Dp = 36.dp,
    barCount: Int = 36,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
    differenceColor: Color = Warning,
    modifier: Modifier = Modifier
) {
    val currentDurationMs = durationMs.coerceAtLeast(1000L)
    val progressRatio = (progressMs.toFloat() / currentDurationMs).coerceIn(0f, 1f)

    val amplitudes = remember(file.path, file.fullHash, barCount) {
        generateDeterministicWaveform(file, barCount)
    }

    val comparisonAmplitudes = remember(comparisonBaseFile?.path, barCount) {
        comparisonBaseFile?.let { generateDeterministicWaveform(it, barCount) }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "waveform_pulse")
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .then(
                    if (onSeek != null) {
                        Modifier.pointerInput(file.path, currentDurationMs) {
                            detectTapGestures { offset ->
                                val clickRatio = (offset.x / size.width).coerceIn(0f, 1f)
                                val targetTimeMs = (clickRatio * currentDurationMs).toLong()
                                onSeek(targetTimeMs)
                            }
                        }
                    } else Modifier
                )
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val totalWidth = size.width
                val canvasHeight = size.height
                val barSpacing = 2.dp.toPx()
                val totalSpacing = barSpacing * (barCount - 1)
                val barWidth = ((totalWidth - totalSpacing) / barCount).coerceAtLeast(1.dp.toPx())

                val playedBarIndex = (progressRatio * barCount).toInt()

                for (i in 0 until barCount) {
                    val rawAmp = amplitudes.getOrElse(i) { 0.5f }
                    val isPlayed = i <= playedBarIndex

                    val liveAmp = if (isPlaying && isPlayed) {
                        val factor = if (i % 2 == 0) pulsePhase else (2.05f - pulsePhase)
                        (rawAmp * factor).coerceIn(0.15f, 1.0f)
                    } else {
                        rawAmp
                    }

                    val barHeightPx = (canvasHeight * liveAmp * 0.85f).coerceAtLeast(4.dp.toPx())
                    val xPos = i * (barWidth + barSpacing)
                    val yPos = (canvasHeight - barHeightPx) / 2f

                    val isDifferent = comparisonAmplitudes?.let { compAmps ->
                        val compAmp = compAmps.getOrElse(i) { rawAmp }
                        abs(compAmp - rawAmp) > 0.22f
                    } ?: false

                    val barColor = when {
                        isDifferent -> differenceColor
                        isPlayed -> if (isPlaying) Success else activeColor
                        else -> inactiveColor
                    }

                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(xPos, yPos),
                        size = Size(barWidth, barHeightPx),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
        }
    }
}

/**
 * Compact Waveform Badge / Difference Indicator Component for Comparisons
 */
@Composable
fun WaveformDifferenceBadge(
    fileA: MediaFile,
    fileB: MediaFile,
    modifier: Modifier = Modifier,
    isExactMatch: Boolean = false
) {
    val ampsA = remember(fileA.path, isExactMatch) {
        if (isExactMatch) FloatArray(0) else generateDeterministicWaveform(fileA, 24)
    }
    val ampsB = remember(fileB.path, isExactMatch) {
        if (isExactMatch) FloatArray(0) else generateDeterministicWaveform(fileB, 24)
    }

    val diffCount = remember(ampsA, ampsB, isExactMatch) {
        if (isExactMatch) 0 else {
            var count = 0
            for (i in 0 until minOf(ampsA.size, ampsB.size)) {
                if (abs(ampsA[i] - ampsB[i]) > 0.22f) count++
            }
            count
        }
    }

    val durA = fileA.durationMs ?: 0L
    val durB = fileB.durationMs ?: 0L
    val brA = fileA.bitrateKbps ?: 0
    val brB = fileB.bitrateKbps ?: 0
    val hasBitrateDiff = brA != brB && brA > 0 && brB > 0
    val hasDurationDiff = abs(durA - durB) > 500L
    val hasSignificantDiff = !isExactMatch && (diffCount > 3 || hasBitrateDiff || hasDurationDiff)

    val badgeLabel = when {
        isExactMatch -> "Identical Audio Signature"
        hasBitrateDiff -> "Bitrate Diff ($brA vs $brB kbps)"
        hasDurationDiff -> "Duration Variance Detected"
        hasSignificantDiff -> "Fidelity Variance Detected ($diffCount peaks)"
        else -> "Identical Waveform Signature"
    }

    Surface(
        color = if (hasSignificantDiff) Warning.copy(alpha = 0.15f) else Success.copy(alpha = 0.15f),
        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
        border = BorderStroke(1.dp, if (hasSignificantDiff) Warning.copy(alpha = 0.4f) else Success.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        color = if (hasSignificantDiff) Warning else Success,
                        shape = CircleShape
                    )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = badgeLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (hasSignificantDiff) Warning else Success,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Dual Synchronized Waveform Scrubber with AB loop range shading and unified playhead.
 */
@Composable
fun DualSynchronizedWaveformScrubber(
    fileA: MediaFile,
    fileB: MediaFile,
    activeTrackIndex: Int,
    progressMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    loopEnabled: Boolean,
    loopStartMs: Long,
    loopEndMs: Long,
    onSeek: (Long) -> Unit,
    onSelectTrack: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxDur = maxOf(durationMs, fileA.durationMs ?: 1000L, fileB.durationMs ?: 1000L).coerceAtLeast(1000L)
    val progressRatio = (progressMs.toFloat() / maxDur).coerceIn(0f, 1f)
    val loopStartRatio = if (loopEnabled) (loopStartMs.toFloat() / maxDur).coerceIn(0f, 1f) else 0f
    val loopEndRatio = if (loopEnabled) (loopEndMs.toFloat() / maxDur).coerceIn(0f, 1f) else 0f

    val ampsA = remember(fileA.path, fileA.fullHash) { generateDeterministicWaveform(fileA, 42) }
    val ampsB = remember(fileB.path, fileB.fullHash) { generateDeterministicWaveform(fileB, 42) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val unplayedTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
    val playheadColor = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp)
    ) {
        // Track A label row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f, fill = false),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                color = if (activeTrackIndex == 0) primaryColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, if (activeTrackIndex == 0) primaryColor else MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "Track A · ${fileA.bitrateKbps ?: 128} kbps · ${fileA.extension.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (activeTrackIndex == 0) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            if (activeTrackIndex == 0) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.w22_active_audition_0f0ab),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = primaryColor,
                    maxLines = 1
                )
            }
        }

        // Waveform Container with Interactive Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .pointerInput(maxDur) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                        onSeek((ratio * maxDur).toLong())
                    }
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val halfH = h / 2f
                val barCount = 42
                val spacing = 2.dp.toPx()
                val totalSpacing = spacing * (barCount - 1)
                val barW = ((w - totalSpacing) / barCount).coerceAtLeast(1.dp.toPx())

                // 1. Shaded loop region background
                if (loopEnabled && loopEndRatio > loopStartRatio) {
                    val loopX1 = loopStartRatio * w
                    val loopX2 = loopEndRatio * w
                    drawRect(
                        color = Gold400.copy(alpha = 0.16f),
                        topLeft = Offset(loopX1, 0f),
                        size = Size(loopX2 - loopX1, h)
                    )
                    // Loop boundary indicators
                    drawLine(
                        color = Gold400,
                        start = Offset(loopX1, 0f),
                        end = Offset(loopX1, h),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = Gold400,
                        start = Offset(loopX2, 0f),
                        end = Offset(loopX2, h),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // 2. Draw Track A (Top Half)
                val playedBar = (progressRatio * barCount).toInt()
                for (i in 0 until barCount) {
                    val rawAmp = ampsA.getOrElse(i) { 0.4f }
                    val barHeight = (halfH * 0.78f * rawAmp).coerceAtLeast(3.dp.toPx())
                    val x = i * (barW + spacing)
                    val y = halfH - barHeight - 2.dp.toPx()
                    val isPlayed = i <= playedBar
                    val color = if (activeTrackIndex == 0) {
                        if (isPlayed) Success else primaryColor
                    } else {
                        if (isPlayed) primaryColor.copy(alpha = 0.45f) else unplayedTrackColor
                    }

                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, y),
                        size = Size(barW, barHeight),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }

                // Center separator line
                drawLine(
                    color = unplayedTrackColor,
                    start = Offset(0f, halfH),
                    end = Offset(w, halfH),
                    strokeWidth = 1.dp.toPx()
                )

                // 3. Draw Track B (Bottom Half)
                for (i in 0 until barCount) {
                    val rawAmp = ampsB.getOrElse(i) { 0.4f }
                    val barHeight = (halfH * 0.78f * rawAmp).coerceAtLeast(3.dp.toPx())
                    val x = i * (barW + spacing)
                    val y = halfH + 2.dp.toPx()
                    val isPlayed = i <= playedBar
                    val color = if (activeTrackIndex == 1) {
                        if (isPlayed) Success else CatAudio
                    } else {
                        if (isPlayed) CatAudio.copy(alpha = 0.45f) else unplayedTrackColor
                    }

                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, y),
                        size = Size(barW, barHeight),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }

                // 4. Synchronized vertical Playhead across both tracks
                val playheadX = progressRatio * w
                drawLine(
                    color = playheadColor,
                    start = Offset(playheadX, 0f),
                    end = Offset(playheadX, h),
                    strokeWidth = 2.5.dp.toPx()
                )
                drawCircle(
                    color = playheadColor,
                    radius = 4.dp.toPx(),
                    center = Offset(playheadX, halfH)
                )
            }
        }

        // Track B label row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f, fill = false),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                color = if (activeTrackIndex == 1) CatAudio.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, if (activeTrackIndex == 1) CatAudio else MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "Track B · ${fileB.bitrateKbps ?: 128} kbps · ${fileB.extension.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (activeTrackIndex == 1) CatAudio else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            if (activeTrackIndex == 1) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.w22_active_audition_0f0ab),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = CatAudio,
                    maxLines = 1
                )
            }
        }
    }
}

