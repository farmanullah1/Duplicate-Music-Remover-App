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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

@Composable
internal fun ComparisonMatrixCard(
    group: DuplicateGroupUi,
    onCopyPath: (String) -> Unit,
    onEditTags: (MediaFile) -> Unit
) {
    val files = group.files.map { it.file }
    SafaiCard {
        Text(
            text = "Detailed Comparison Matrix",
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
                    if (mp > 0) String.format("%.1f MP", mp) else "—"
                },
                bestIndex = files.indices.maxByOrNull { (files[it].width ?: 0) * (files[it].height ?: 0) },
                monospaced = true
            )
        }

        if (group.category == MediaCategory.VIDEO) {
            MatrixRow("Resolution", files.map { if ((it.width ?: 0) > 0) "${it.width}×${it.height}" else "—" }, monospaced = true)
            MatrixRow("Duration", files.map { Formatters.formatDuration(it.durationMs ?: 0L) }, monospaced = true)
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
        title = "Move to Recycle Bin?",
        text = {
            Text(
                "Are you sure you want to move " + filesToRemove.size + " file(s) (" +
                    Formatters.formatBytes(bytesToFree) +
                    ") to the Recycle Bin? You can restore them anytime within 30 days."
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
                Text("Clean Files")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
