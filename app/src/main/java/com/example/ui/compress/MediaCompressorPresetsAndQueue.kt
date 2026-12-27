package com.example.ui.compress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.data.settings.CompressionPreset
import com.example.ui.components.GlassDialog
import com.example.ui.components.SafaiCard
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

enum class QueueItemStatus {
    QUEUED,
    COMPRESSING,
    DONE,
    SKIPPED,
    FAILED
}

data class CompressionQueueEntry(
    val path: String,
    val fileName: String,
    val originalBytes: Long,
    val savedBytes: Long = 0L,
    val status: QueueItemStatus = QueueItemStatus.QUEUED,
    val progress: Float = 0f
)

@Composable
internal fun SavedCompressionPresetsRow(
    presets: List<CompressionPreset>,
    activePresetId: String?,
    onApplyPreset: (CompressionPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onOpenSaveDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.compress_saved_presets_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEach { preset ->
                val isSelected = activePresetId == preset.id
                FilterChip(
                    selected = isSelected,
                    onClick = { onApplyPreset(preset) },
                    label = {
                        Column {
                            Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = preset.summary(),
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    },
                    trailingIcon = if (!preset.isBuiltIn) {
                        {
                            IconButton(
                                onClick = { onDeletePreset(preset.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.compress_delete_preset_cd, preset.name),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }

            OutlinedButton(
                onClick = onOpenSaveDialog,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("compress_save_preset_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.compress_save_preset_btn), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun SaveCompressionPresetDialog(
    imageQuality: Int,
    videoPresetLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.compress_save_preset_dialog_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = stringResource(R.string.compress_save_preset_dialog_body, imageQuality, videoPresetLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(28) },
                    label = { Text(stringResource(R.string.compress_preset_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compress_preset_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = name.trim().isNotEmpty(),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_save), maxLines = 1)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel), maxLines = 1)
            }
        }
    )
}

@Composable
internal fun CompressionQueueStatusCard(
    queue: List<CompressionQueueEntry>,
    isCompressing: Boolean,
    onRetryFailed: () -> Unit,
    onDismissQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (queue.isEmpty()) return
    val doneCount = queue.count { it.status == QueueItemStatus.DONE }
    val failedOrSkipped = queue.count { it.status == QueueItemStatus.FAILED || it.status == QueueItemStatus.SKIPPED }
    val totalSaved = queue.sumOf { it.savedBytes }

    SafaiCard(
        tonal = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag("compression_queue_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.compress_queue_title, doneCount, queue.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.compress_queue_saved_summary, Formatters.formatBytes(totalSaved)),
                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                        color = Success
                    )
                }
                if (!isCompressing) {
                    IconButton(
                        onClick = onDismissQueue,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.compress_queue_dismiss_cd))
                    }
                }
            }

            queue.take(6).forEach { entry ->
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        when (entry.status) {
                            QueueItemStatus.COMPRESSING -> MaterialTheme.colorScheme.primary
                            QueueItemStatus.DONE -> Success.copy(alpha = 0.4f)
                            QueueItemStatus.FAILED -> Danger.copy(alpha = 0.4f)
                            QueueItemStatus.SKIPPED -> Warning.copy(alpha = 0.4f)
                            QueueItemStatus.QUEUED -> MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (entry.status) {
                            QueueItemStatus.COMPRESSING -> CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            QueueItemStatus.DONE -> Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Success,
                                modifier = Modifier.size(16.dp)
                            )
                            QueueItemStatus.FAILED -> Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Danger,
                                modifier = Modifier.size(16.dp)
                            )
                            QueueItemStatus.SKIPPED -> Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = null,
                                tint = Warning,
                                modifier = Modifier.size(16.dp)
                            )
                            QueueItemStatus.QUEUED -> Icon(
                                Icons.Rounded.HourglassEmpty,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = entry.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val trailing = when (entry.status) {
                            QueueItemStatus.DONE -> "-${Formatters.formatBytes(entry.savedBytes)}"
                            QueueItemStatus.COMPRESSING -> "${(entry.progress * 100).toInt()}%"
                            QueueItemStatus.SKIPPED -> stringResource(R.string.compress_status_skipped)
                            QueueItemStatus.FAILED -> stringResource(R.string.compress_status_failed)
                            QueueItemStatus.QUEUED -> stringResource(R.string.compress_status_queued)
                        }
                        Text(
                            text = trailing,
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = if (entry.status == QueueItemStatus.DONE) Success else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (queue.size > 6) {
                Text(
                    text = stringResource(R.string.compress_queue_more_items, queue.size - 6),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!isCompressing && failedOrSkipped > 0) {
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onRetryFailed,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("compress_retry_failed_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.compress_queue_retry_btn, failedOrSkipped), maxLines = 1)
                }
            }
        }
    }
}
