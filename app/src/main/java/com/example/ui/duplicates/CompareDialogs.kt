package com.example.ui.duplicates

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import com.example.ui.components.GlassDialog
import com.example.ui.components.SafaiCard
import com.example.ui.components.calculateSpectralProfile
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import java.util.Locale

@Composable
internal fun ComparisonMatrixCard(
    group: DuplicateGroupUi,
    onCopyPath: (String) -> Unit,
    onEditTags: (MediaFile) -> Unit
) {
    val files = group.files.map { it.file }
    SafaiCard {
        Text(
            text = stringResource(R.string.compare_matrix_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(Spacing.sm))

        MatrixRow("Name", files.map { it.name })
        MatrixRow("Folder", files.map { it.folder }, onCopy = onCopyPath)
        MatrixRow("Size", files.map { Formatters.formatBytes(it.sizeBytes) }, bestIndex = files.indices.maxByOrNull { files[it].sizeBytes }, monospaced = true)
        MatrixRow("Modified", files.map { Formatters.formatDate(it.modifiedMs) })

        if (group.category == MediaCategory.AUDIO) {
            MatrixRow("Bitrate", files.map { "${it.bitrateKbps ?: 0} kbps" }, bestIndex = files.indices.maxByOrNull { files[it].bitrateKbps ?: 0 }, monospaced = true)
            MatrixRow("HF Cut-off", files.map { calculateSpectralProfile(it).cutoffLabel.substringBefore(" (") }, bestIndex = files.indices.maxByOrNull { calculateSpectralProfile(files[it]).cutoffKhz })
            MatrixRow("Duration", files.map { Formatters.formatDuration(it.durationMs ?: 0L) }, monospaced = true)
            MatrixRow("Sample Rate", files.map { it.sampleRateHz?.let { hz -> "$hz Hz" } ?: "—" }, monospaced = true)
            MatrixRow("Title", files.map { it.title ?: "—" })
            MatrixRow("Artist", files.map { it.artist ?: "—" })
            MatrixRow("Album", files.map { it.album ?: "—" })
            MatrixRow("Format", files.map { it.extension.uppercase() })
        }

        if (group.category == MediaCategory.IMAGE) {
            MatrixRow("Resolution", files.map { if ((it.width ?: 0) > 0) "${it.width}×${it.height}" else "—" }, monospaced = true)
            MatrixRow(
                "Megapixels",
                files.map {
                    val mp = ((it.width ?: 0) * (it.height ?: 0)) / 1_000_000f
                    if (mp > 0) String.format(Locale.getDefault(), "%.1f MP", mp) else "—"
                },
                bestIndex = files.indices.maxByOrNull { (files[it].width ?: 0) * (files[it].height ?: 0) },
                monospaced = true
            )
        }

        if (group.category == MediaCategory.VIDEO) {
            val pixelAreas = files.map { (it.width ?: 0).toLong() * (it.height ?: 0).toLong() }
            val bestPixels = pixelAreas.maxOrNull()?.takeIf { it > 0L }
            val bestResIdx = bestPixels?.let { maxP -> pixelAreas.indexOfFirst { it == maxP }.takeIf { it >= 0 } }
            val bitrates = files.map { it.bitrateKbps ?: 0 }
            val bestBr = bitrates.maxOrNull()?.takeIf { it > 0 }
            val bestBrIdx = bestBr?.let { maxB -> bitrates.indexOfFirst { it == maxB }.takeIf { it >= 0 } }

            MatrixRow(
                "Resolution",
                files.map { if ((it.width ?: 0) > 0 && (it.height ?: 0) > 0) "${it.width}×${it.height}" else "—" },
                bestIndex = bestResIdx,
                monospaced = true
            )
            MatrixRow(
                "Bitrate",
                files.map { if ((it.bitrateKbps ?: 0) > 0) "${it.bitrateKbps} kbps" else "—" },
                bestIndex = bestBrIdx,
                monospaced = true
            )
            MatrixRow("Duration", files.map { Formatters.formatDuration(it.durationMs ?: 0L) }, monospaced = true)
            MatrixRow("Format", files.map { it.extension.uppercase(Locale.ROOT).ifBlank { "—" } })
        }

        if (group.category == MediaCategory.DOCUMENT) {
            MatrixRow("Format", files.map { it.extension.uppercase(Locale.ROOT).ifBlank { "—" } })
        }

        MatrixRow("File Fingerprint", files.map { it.fullHash?.take(10)?.plus("…") ?: "—" }, monospaced = true)
    }
}

@Composable
private fun MatrixRow(
    label: String,
    values: List<String>,
    bestIndex: Int? = null,
    onCopy: ((String) -> Unit)? = null,
    monospaced: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            values.forEachIndexed { index, value ->
                val isBest = bestIndex == index
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .then(if (onCopy != null) Modifier.clickable { onCopy(value) } else Modifier),
                    shape = RoundedCornerShape(8.dp),
                    color = if (isBest) Success.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (isBest) Success.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = value,
                        style = if (monospaced) MonoMetricStyle.copy(fontSize = 11.sp) else MaterialTheme.typography.labelSmall,
                        fontWeight = if (isBest) FontWeight.Bold else FontWeight.Normal,
                        color = if (isBest) Success else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
internal fun CompareConfirmCleanDialog(
    group: DuplicateGroupUi,
    overrides: Map<String, Boolean>,
    onConfirmClean: () -> Unit,
    onDismiss: () -> Unit
) {
    val filesToRemove = group.files.filter { m ->
        !(overrides[m.file.path] ?: m.recommendedKeep)
    }
    val bytesToFree = filesToRemove.sumOf { it.file.sizeBytes }
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.DeleteOutline,
        title = stringResource(R.string.compare_clean_dialog_title),
        text = {
            Text(
                stringResource(
                    R.string.compare_clean_dialog_body,
                    filesToRemove.size,
                    Formatters.formatBytes(bytesToFree)
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmClean,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(R.string.compare_clean_dialog_btn))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.dup_dialog_cancel))
            }
        }
    )
}
