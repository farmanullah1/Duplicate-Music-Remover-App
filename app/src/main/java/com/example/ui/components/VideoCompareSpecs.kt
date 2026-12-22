package com.example.ui.components

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.domain.model.MediaFile
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Success
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class VideoExtraMetadata(
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val bitrateKbps: Int? = null,
    val frameRateFps: Int? = null,
    val mimeType: String? = null
)

data class VideoCompareAdvice(
    val bestQualityIndex: Int?,
    val smallerFileIndex: Int?,
    val savedBytesIfKeepingSmaller: Long,
    val pixelsA: Long,
    val pixelsB: Long,
    val bitrateA: Int,
    val bitrateB: Int
)

/**
 * Pure, testable advisor that ranks two videos by resolution/bitrate quality and storage footprint,
 * plus an IO-safe helper for enriching missing metadata via [MediaMetadataRetriever].
 */
object VideoCompareAdvisor {

    fun analyze(
        fileA: MediaFile,
        fileB: MediaFile,
        extraA: VideoExtraMetadata? = null,
        extraB: VideoExtraMetadata? = null
    ): VideoCompareAdvice {
        val wA = extraA?.width ?: fileA.width ?: 0
        val hA = extraA?.height ?: fileA.height ?: 0
        val wB = extraB?.width ?: fileB.width ?: 0
        val hB = extraB?.height ?: fileB.height ?: 0

        val pixelsA = wA.toLong() * hA.toLong()
        val pixelsB = wB.toLong() * hB.toLong()

        val bitrateA = extraA?.bitrateKbps ?: fileA.bitrateKbps ?: 0
        val bitrateB = extraB?.bitrateKbps ?: fileB.bitrateKbps ?: 0

        val qualityWinner: Int? = when {
            pixelsA > pixelsB && pixelsA > 0L -> 0
            pixelsB > pixelsA && pixelsB > 0L -> 1
            bitrateA > bitrateB && bitrateA > 0 -> 0
            bitrateB > bitrateA && bitrateB > 0 -> 1
            else -> null
        }

        val smallerIndex: Int? = when {
            fileA.sizeBytes in 1 until fileB.sizeBytes -> 0
            fileB.sizeBytes in 1 until fileA.sizeBytes -> 1
            else -> null
        }
        val savedBytes = if (fileA.sizeBytes > 0L && fileB.sizeBytes > 0L) {
            kotlin.math.abs(fileA.sizeBytes - fileB.sizeBytes)
        } else {
            0L
        }

        return VideoCompareAdvice(
            bestQualityIndex = qualityWinner,
            smallerFileIndex = smallerIndex,
            savedBytesIfKeepingSmaller = savedBytes,
            pixelsA = pixelsA,
            pixelsB = pixelsB,
            bitrateA = bitrateA,
            bitrateB = bitrateB
        )
    }

    suspend fun loadExtraMetadata(context: Context, file: MediaFile): VideoExtraMetadata =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                val f = File(file.path)
                if (f.exists() && f.isFile) {
                    retriever.setDataSource(f.absolutePath)
                } else {
                    val rawUri = file.uri?.takeIf { it.startsWith("content://", ignoreCase = true) }
                        ?: return@withContext VideoExtraMetadata()
                    retriever.setDataSource(context, Uri.parse(rawUri))
                }
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                val fps = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                        ?.toFloatOrNull()?.toInt()
                } else null
                val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                VideoExtraMetadata(
                    width = width?.takeIf { it > 0 },
                    height = height?.takeIf { it > 0 },
                    durationMs = duration?.takeIf { it > 0L },
                    bitrateKbps = bitrateBps?.takeIf { it > 0L }?.let { (it / 1000L).toInt() },
                    frameRateFps = fps?.takeIf { it > 0 },
                    mimeType = mime?.takeIf { it.isNotBlank() }
                )
            } catch (_: Exception) {
                VideoExtraMetadata()
            } finally {
                runCatching { retriever.release() }
            }
        }

    fun formatResolutionLabel(width: Int?, height: Int?): String {
        val w = width ?: 0
        val h = height ?: 0
        if (w <= 0 || h <= 0) return "—"
        val longEdge = maxOf(w, h)
        val tier = when {
            longEdge >= 3840 -> "4K"
            longEdge >= 2560 -> "1440p"
            longEdge >= 1920 -> "1080p"
            longEdge >= 1280 -> "720p"
            longEdge >= 854 -> "480p"
            else -> ""
        }
        return if (tier.isNotEmpty()) "${w}×${h} ($tier)" else "${w}×${h}"
    }

    fun formatCodecShort(mimeType: String?, extension: String): String {
        val ext = extension.uppercase(Locale.ROOT).ifBlank { "VID" }
        val subtype = mimeType?.substringAfter('/', "")?.uppercase(Locale.ROOT).orEmpty()
        return if (subtype.isNotBlank() && subtype != ext && subtype != "MP4") "$ext · $subtype" else ext
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoCompareSpecsFooter(
    fileA: MediaFile,
    fileB: MediaFile,
    extraA: VideoExtraMetadata?,
    extraB: VideoExtraMetadata?,
    advice: VideoCompareAdvice,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VideoSpecsTile(
                title = stringResource(R.string.video_compare_specs_a),
                accentColor = MaterialTheme.colorScheme.primary,
                file = fileA,
                extra = extraA,
                isBestQuality = advice.bestQualityIndex == 0,
                isSmallerFile = advice.smallerFileIndex == 0,
                savedBytes = advice.savedBytesIfKeepingSmaller,
                modifier = Modifier.weight(1f)
            )
            VideoSpecsTile(
                title = stringResource(R.string.video_compare_specs_b),
                accentColor = MaterialTheme.colorScheme.secondary,
                file = fileB,
                extra = extraB,
                isBestQuality = advice.bestQualityIndex == 1,
                isSmallerFile = advice.smallerFileIndex == 1,
                savedBytes = advice.savedBytesIfKeepingSmaller,
                modifier = Modifier.weight(1f)
            )
        }
        if (advice.bestQualityIndex == null && advice.smallerFileIndex == null) {
            Text(
                text = stringResource(R.string.video_compare_tie_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoSpecsTile(
    title: String,
    accentColor: Color,
    file: MediaFile,
    extra: VideoExtraMetadata?,
    isBestQuality: Boolean,
    isSmallerFile: Boolean,
    savedBytes: Long,
    modifier: Modifier = Modifier
) {
    val width = extra?.width ?: file.width
    val height = extra?.height ?: file.height
    val bitrate = extra?.bitrateKbps ?: file.bitrateKbps ?: 0
    val duration = extra?.durationMs ?: file.durationMs ?: 0L
    val fps = extra?.frameRateFps
    val formatLabel = VideoCompareAdvisor.formatCodecShort(extra?.mimeType ?: file.mime, file.extension)
    val borderColor = if (isBestQuality) Success.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    Surface(
        color = if (isBestQuality) Success.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${VideoCompareAdvisor.formatResolutionLabel(width, height)} · ${Formatters.formatBytes(file.sizeBytes)}",
                style = MonoMetricStyle.copy(fontSize = 10.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val bitratePart = if (bitrate > 0) stringResource(R.string.video_compare_bitrate_kbps, bitrate) else "—"
            val fpsPart = if (fps != null) " · ${stringResource(R.string.video_compare_fps_label, fps)}" else ""
            Text(
                text = "$formatLabel · $bitratePart$fpsPart",
                style = MonoMetricStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.formatDuration(duration),
                style = MonoMetricStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            if (isBestQuality || isSmallerFile) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isBestQuality) {
                        MiniBadge(text = stringResource(R.string.video_compare_best_quality), color = Success)
                    }
                    if (isSmallerFile && savedBytes > 0L) {
                        MiniBadge(
                            text = stringResource(R.string.video_compare_save_badge, Formatters.formatBytes(savedBytes)),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
