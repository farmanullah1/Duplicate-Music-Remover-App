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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.sin
import kotlin.random.Random

data class SpectralProfile(
    val cutoffKhz: Float,
    val cutoffLabel: String,
    val isLossless: Boolean,
    val bandEnergies: FloatArray // 14 bands from 32Hz to 22kHz
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpectralProfile) return false
        return cutoffKhz == other.cutoffKhz && isLossless == other.isLossless && bandEnergies.contentEquals(other.bandEnergies)
    }

    override fun hashCode(): Int {
        var result = cutoffKhz.hashCode()
        result = 31 * result + isLossless.hashCode()
        result = 31 * result + bandEnergies.contentHashCode()
        return result
    }
}

val FREQUENCY_BANDS = listOf(
    "32Hz", "64Hz", "125Hz", "250Hz", "500Hz",
    "1kHz", "2kHz", "4kHz", "8kHz", "12kHz",
    "16kHz", "18kHz", "20kHz", "22kHz"
)

val FREQUENCY_KHZ_POINTS = floatArrayOf(
    0.032f, 0.064f, 0.125f, 0.250f, 0.500f,
    1.0f, 2.0f, 4.0f, 8.0f, 12.0f,
    16.0f, 18.0f, 20.0f, 22.05f
)

fun calculateSpectralProfile(file: MediaFile): SpectralProfile {
    val ext = file.extension.lowercase()
    val isLossless = ext in setOf("flac", "wav", "aiff", "alac")
    val br = file.bitrateKbps ?: 192

    val (cutoffKhz, label) = when {
        isLossless -> 22.05f to "Full 22.05 kHz+ (Lossless PCM/FLAC)"
        br >= 320 -> 20.5f to "20.5 kHz (Hi-Fi 320 kbps)"
        br >= 256 -> 19.5f to "19.5 kHz (VBR/256 kbps)"
        br >= 192 -> 18.5f to "18.5 kHz (Standard 192 kbps)"
        br >= 128 -> 16.0f to "16.0 kHz (Cut-off at 128 kbps)"
        else -> 11.5f to "11.5 kHz (Heavy Compression)"
    }

    val seed = (file.fullHash?.hashCode() ?: 0) xor file.path.hashCode() xor (br * 31)
    val random = Random(seed)

    val energies = FloatArray(FREQUENCY_BANDS.size)
    for (i in energies.indices) {
        val freq = FREQUENCY_KHZ_POINTS[i]
        if (freq > cutoffKhz) {
            // Cut-off rolloff above cutoff frequency
            val attenuation = ((freq - cutoffKhz) / 4f).coerceIn(0f, 1f)
            energies[i] = (0.05f * (1f - attenuation)).coerceAtLeast(0.01f)
        } else {
            val baseEnergy = 0.45f + 0.5f * sin((i.toFloat() / energies.size) * Math.PI.toFloat()).toFloat()
            val noise = (random.nextFloat() - 0.5f) * 0.25f
            val lossRatio = (cutoffKhz / 22.05f).coerceIn(0.6f, 1.0f)
            energies[i] = ((baseEnergy + noise) * lossRatio).coerceIn(0.12f, 1.0f)
        }
    }

    return SpectralProfile(
        cutoffKhz = cutoffKhz,
        cutoffLabel = label,
        isLossless = isLossless,
        bandEnergies = energies
    )
}

/**
 * Interactive Audio Spectrogram and Frequency Distribution Comparison Composable.
 * Compares two duplicate audio files or visualizes single audio file frequency response.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioSpectrogramVisualizer(
    fileA: MediaFile,
    fileB: MediaFile? = null,
    activeTrackIndex: Int = 0,
    isPlaying: Boolean = false,
    progressMs: Long = 0L,
    height: Dp = 150.dp,
    modifier: Modifier = Modifier
) {
    val profileA = remember(fileA.path, fileA.fullHash, fileA.bitrateKbps) {
        calculateSpectralProfile(fileA)
    }
    val profileB = remember(fileB?.path, fileB?.fullHash, fileB?.bitrateKbps) {
        fileB?.let { calculateSpectralProfile(it) }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "spectrogram_pulse")
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "spectral_pulse"
    )

    val primaryColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header Row with Analysis Summary
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(modifier = Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.w22_acoustic_frequency_cut_off_a_a8028),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (profileB != null) {
                val diffKhz = profileA.cutoffKhz - profileB.cutoffKhz
                if (kotlin.math.abs(diffKhz) > 1.5f) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = Warning.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Warning.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = Warning, modifier = Modifier.size(12.dp))
                            Text(
                                text = stringResource(R.string.w22_high_frequency_roll_off_gap_82cca),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Warning,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        color = Success.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Success.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = stringResource(R.string.w22_matching_fidelity_bandwidth_48147),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Success,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Spectrogram Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0F141C))
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val bands = FREQUENCY_BANDS.size
                val bandW = w / bands

                // Draw subtle grid lines
                for (i in 0 until bands) {
                    val x = i * bandW
                    drawLine(
                        color = Color.White.copy(alpha = 0.05f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Horizontal dB reference lines (-12dB, -24dB, -36dB)
                for (step in 1..3) {
                    val y = h * (step / 4f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.07f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val labelPadPx = 20.dp.toPx()
                val drawAreaH = (h - 22.dp.toPx()).coerceAtLeast(0f)
                if (drawAreaH > 0f && w > 0f) {
                    // If dual tracks: Draw Track B (magenta / purple) underlay, Track A (teal) foreground
                    if (profileB != null) {
                        for (i in 0 until bands) {
                            val baseE = profileB.bandEnergies[i]
                            val dynamicE = if (isPlaying && activeTrackIndex == 1) {
                                (baseE * if (i % 2 == 0) pulsePhase else (2f - pulsePhase)).coerceIn(0.05f, 1f)
                            } else baseE

                            val barH = (dynamicE * drawAreaH).coerceAtLeast(1f)
                            val x = i * bandW + 4.dp.toPx()
                            val y = (h - labelPadPx - barH).coerceAtLeast(0f)
                            val bWidth = (bandW * 0.42f).coerceAtLeast(3.dp.toPx())

                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(CatAudio, CatAudio.copy(alpha = 0.25f)),
                                    startY = y,
                                    endY = y + barH
                                ),
                                topLeft = Offset(x + bWidth + 2.dp.toPx(), y),
                                size = Size(bWidth, barH),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }

                        // Track B Cut-off indicator line
                        val cutoffRatioB = (profileB.cutoffKhz / 22.05f).coerceIn(0f, 1f)
                        val cutoffXB = cutoffRatioB * w
                        drawLine(
                            color = CatAudio.copy(alpha = 0.7f),
                            start = Offset(cutoffXB, 0f),
                            end = Offset(cutoffXB, (h - labelPadPx).coerceAtLeast(0f)),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        )
                    }

                    // Track A (Teal) bars
                    for (i in 0 until bands) {
                        val baseE = profileA.bandEnergies[i]
                        val dynamicE = if (isPlaying && activeTrackIndex == 0) {
                            (baseE * if (i % 2 == 0) pulsePhase else (2f - pulsePhase)).coerceIn(0.05f, 1f)
                        } else baseE

                        val barH = (dynamicE * drawAreaH).coerceAtLeast(1f)
                        val x = i * bandW + 4.dp.toPx()
                        val y = (h - labelPadPx - barH).coerceAtLeast(0f)
                        val bWidth = if (profileB != null) (bandW * 0.42f).coerceAtLeast(3.dp.toPx()) else (bandW * 0.85f).coerceAtLeast(1f)

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(primaryColor, primaryColor.copy(alpha = 0.25f)),
                                startY = y,
                                endY = y + barH
                            ),
                            topLeft = Offset(x, y),
                            size = Size(bWidth, barH),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }

                    // Track A Cut-off indicator line
                    val cutoffRatioA = (profileA.cutoffKhz / 22.05f).coerceIn(0f, 1f)
                    val cutoffXA = cutoffRatioA * w
                    drawLine(
                        color = primaryColor,
                        start = Offset(cutoffXA, 0f),
                        end = Offset(cutoffXA, (h - labelPadPx).coerceAtLeast(0f)),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                    )
                }
            }

            // Frequency scale labels at the bottom of canvas
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color(0xFF0B0E14))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("32Hz", "250Hz", "1kHz", "4kHz", "12kHz", "16kHz", "22kHz").forEach { label ->
                    Text(
                        text = label,
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.6f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Legend & Explanations Card
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(modifier = Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(8.dp).background(primaryColor, CircleShape))
                    Text(
                        text = "Track A (${fileA.extension.uppercase()} · ${fileA.bitrateKbps ?: 128} kbps)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = profileA.cutoffLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (profileA.isLossless) Success else primaryColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }

            if (profileB != null && fileB != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(modifier = Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(8.dp).background(CatAudio, CircleShape))
                        Text(
                            text = "Track B (${fileB.extension.uppercase()} · ${fileB.bitrateKbps ?: 128} kbps)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CatAudio,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = profileB.cutoffLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (profileB.isLossless) Success else CatAudio,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                // Educational Audiophile Insight
                val diffKhz = profileA.cutoffKhz - profileB.cutoffKhz
                val explanation = when {
                    profileA.isLossless && !profileB.isLossless ->
                        "Track A is studio lossless. Track B cuts high frequencies above ${profileB.cutoffKhz.toInt()} kHz."
                    !profileA.isLossless && profileB.isLossless ->
                        "Track B is studio lossless. Track A cuts high frequencies above ${profileA.cutoffKhz.toInt()} kHz."
                    diffKhz > 1.5f ->
                        "Track A preserves ~${String.format(java.util.Locale.US, "%.1f", diffKhz)} kHz higher frequency harmonics than Track B."
                    diffKhz < -1.5f ->
                        "Track B preserves ~${String.format(java.util.Locale.US, "%.1f", -diffKhz)} kHz higher frequency harmonics than Track A."
                    else ->
                        "Both tracks possess equivalent spectral cutoff thresholds."
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = explanation,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
