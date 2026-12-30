package com.example.ui.folders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.data.cleaner.QuickFolderItem
import com.example.data.cleaner.ZipArchivePreview
import com.example.ui.components.GlassDialog
import com.example.ui.components.IconBadge
import com.example.ui.components.OneTapIgnoreFolderButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.ThumbnailImage
import com.example.ui.junk.SafInlineBadge
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import java.io.File

@Composable
internal fun QuickFolderSummaryCard(
    totalVisibleBytes: Long,
    visibleCount: Int
) {
    SafaiCard(tonal = true) {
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
                IconBadge(
                    icon = Icons.Rounded.FolderSpecial,
                    tint = MaterialTheme.colorScheme.primary,
                    size = 44.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Formatters.formatBytes(totalVisibleBytes),
                        style = MonoMetricStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$visibleCount file(s) ready to review",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            SafetyBadgeChip(text = "Safe Trash", tint = Success)
        }
    }
}

@Composable
internal fun QuickFolderSafBannerCard(
    safGrantCount: Int,
    onAddFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    SafaiCard(
        tonal = true,
        modifier = modifier.testTag("quick_folders_saf_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            IconBadge(
                icon = Icons.Rounded.CreateNewFolder,
                tint = MaterialTheme.colorScheme.primary,
                size = 38.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (safGrantCount > 0) {
                        stringResource(R.string.saf_grants_count_badge, safGrantCount)
                    } else {
                        stringResource(R.string.saf_quick_banner_title)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.saf_quick_banner_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onAddFolder,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("quick_folders_add_saf_btn")
            ) {
                Text(stringResource(R.string.saf_add_folder_btn), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun QuickFolderTrashDialog(
    selectedCount: Int,
    selectedBytes: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Move to Recycle Bin?",
        text = {
            Text(
                "Safely move $selectedCount file(s) (${Formatters.formatBytes(selectedBytes)}) to the 30-day Recycle Bin?",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.w22_move_to_trash_7a289))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.w22_cancel_ea478))
            }
        }
    )
}

@Composable
internal fun QuickFolderArchiveDialog(
    preview: ZipArchivePreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("quick_folders_archive_dialog"),
        icon = Icons.Rounded.FolderZip,
        title = "Archive Selected to ZIP?",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = "Compress ${preview.fileCount} file(s) (${Formatters.formatBytes(preview.originalBytes)}) into Downloads/Safai_Archives.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Estimated ZIP size: ~${Formatters.formatBytes(preview.estimatedCompressedBytes)} (saves ~${Formatters.formatBytes(preview.estimatedSavingsBytes)}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.w22_originals_are_moved_to_your_8cfc4),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("quick_folders_archive_confirm_btn")
            ) {
                Text(stringResource(R.string.w22_create_zip_af521))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.w22_cancel_ea478))
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuickFolderItemRow(
    item: QuickFolderItem,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onIgnoreFolder: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .combinedClickable(
                onClick = onPreview,
                onLongClick = if (item.canDelete) onToggleSelect else null
            )
            .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Checkbox(
                checked = selected && item.canDelete,
                onCheckedChange = { if (item.canDelete) onToggleSelect() },
                enabled = item.canDelete
            )
            ThumbnailImage(file = item.file, size = 48.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.relativeFolder,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = Formatters.formatBytes(item.file.sizeBytes),
                        style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "· ${item.ageDays}d old",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.isSaf) {
                        SafInlineBadge(
                            label = stringResource(R.string.saf_badge_label),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!item.canDelete) {
                        SafInlineBadge(
                            label = stringResource(R.string.saf_readonly_badge),
                            tint = Warning
                        )
                    }
                }
            }
            OneTapIgnoreFolderButton(
                folderPath = File(item.file.path).parent ?: item.file.folder,
                onIgnoreFolder = { onIgnoreFolder() },
                compact = true
            )
            IconButton(
                onClick = onToggleSelect,
                enabled = item.canDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = if (item.canDelete) "Select for cleanup" else stringResource(R.string.saf_readonly_hint),
                    tint = when {
                        !item.canDelete -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
