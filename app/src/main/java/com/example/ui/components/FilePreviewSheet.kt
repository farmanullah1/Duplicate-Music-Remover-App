package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.domain.model.MediaFile
import com.example.ui.theme.Danger
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Warning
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
    ocrTextSnippet: String? = null,
    ocrTags: List<String> = emptyList(),
    corruptReason: String? = null,
    hasExifGps: Boolean = false
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
    ocrTextSnippet: String? = null,
    ocrTags: List<String> = emptyList(),
    corruptReason: String? = null,
    hasExifGps: Boolean = false
) {
    var editingName by remember(file.path) { mutableStateOf(false) }
    var draftName by remember(file.path, file.name) { mutableStateOf(file.name) }
    var nameError by remember(file.path) { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier,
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
                    text = "Modified ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(file.modifiedMs))}",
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
                        text = "Contains EXIF GPS location",
                        icon = Icons.Rounded.PrivacyTip,
                        tint = Warning,
                        modifier = Modifier.testTag("preview_exif_gps_badge")
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Location",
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
                shape = RoundedCornerShape(14.dp),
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
                            text = "Offline OCR Index",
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
                                    shape = RoundedCornerShape(6.dp),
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
                    label = { Text("New file name") },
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
                    TextButton(onClick = { editingName = false }) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(Spacing.xs))
                    Button(
                        onClick = {
                            val trimmed = draftName.trim()
                            when {
                                trimmed.isBlank() -> nameError = "File name cannot be empty"
                                trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains('\u0000') ->
                                    nameError = "Invalid characters in file name"
                                else -> {
                                    onRename(trimmed)
                                    editingName = false
                                }
                            }
                        },
                        modifier = Modifier.testTag("preview_rename_confirm")
                    ) {
                        Text("Save Name")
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
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_open_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open")
            }
            OutlinedButton(
                onClick = onShare,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_share_btn")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share")
            }
            if (onRename != null) {
                OutlinedButton(
                    onClick = { editingName = !editingName },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_rename_btn")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rename")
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
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_vault_btn")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Lock in Vault")
                    }
                }
                if (onMoveToTrash != null) {
                    Button(
                        onClick = onMoveToTrash,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_trash_btn")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Recycle Bin")
                    }
                }
            }
        }
    }
}

