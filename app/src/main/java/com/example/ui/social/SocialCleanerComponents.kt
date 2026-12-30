package com.example.ui.social

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.social.SocialCategory
import com.example.data.social.SocialCategorySummary
import com.example.data.social.SocialMediaItem
import com.example.ui.components.GlassDialog
import com.example.ui.components.IconBadge
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatVideo
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun SocialSummaryHeader(
    totalBytes: Long,
    totalCount: Int,
    isScanning: Boolean
) {
    SafaiCard(tonal = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                IconBadge(
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    tint = MaterialTheme.colorScheme.primary,
                    size = 48.dp
                )
                Column {
                    Text(
                        text = Formatters.formatBytes(totalBytes),
                        style = MonoMetricStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "$totalCount chat clutter items found",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isScanning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        SafetyBadgeChip(
            text = "Moves safely to 30-day Recycle Bin",
            tint = Success
        )
    }
}

@Composable
internal fun SocialPurgeConfirmDialog(
    category: SocialCategory,
    count: Int,
    bytes: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.DeleteOutline,
        title = "Clean ${category.title}?",
        text = {
            Text(
                "This will move $count items (${Formatters.formatBytes(bytes)}) to the Recycle Bin. You can restore them anytime within 30 days."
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
                Text(stringResource(R.string.w22_clean_to_recycle_bin_252f9))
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
internal fun SocialCategoryCard(
    summary: SocialCategorySummary,
    icon: ImageVector,
    isExpanded: Boolean,
    playingAudioPath: String? = null,
    onTogglePlayAudio: (File) -> Unit = {},
    onToggleExpand: () -> Unit,
    onPurge: () -> Unit,
    onOpenFile: (File) -> Unit,
    onMoveToVault: (SocialMediaItem) -> Unit = {},
    onDeleteFile: (SocialMediaItem) -> Unit
) {
    val catColor = when (summary.category) {
        SocialCategory.VOICE_NOTES -> CatAudio
        SocialCategory.FORWARDED_MEMES -> CatDocument
        SocialCategory.SENT_DUPLICATES -> CatImage
        SocialCategory.STATUS_CACHE -> CatVideo
        SocialCategory.STICKERS_GIFS -> CatApk
    }

    SafaiCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = catColor.copy(alpha = 0.15f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, contentDescription = null, tint = catColor, modifier = Modifier.size(20.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = summary.category.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${summary.itemCount} files · ${Formatters.formatBytes(summary.totalBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (summary.itemCount > 0) {
                        OutlinedButton(
                            onClick = onPurge,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.w22_clean_37d12), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Danger, maxLines = 1)
                        }
                        Spacer(Modifier.width(4.dp))
                    }

                    IconButton(onClick = onToggleExpand, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    if (summary.items.isEmpty()) {
                        Text(
                            text = stringResource(R.string.w22_no_files_in_this_category_3a33b),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        val displayed = remember(summary.items) {
                            summary.items.sortedByDescending { it.modifiedMs }.take(24)
                        }
                        val grouped = remember(displayed) {
                            val now = System.currentTimeMillis()
                            displayed.groupBy { classifySocialAgeGroup(it.modifiedMs, now) }
                        }
                        if (summary.category == SocialCategory.VOICE_NOTES) {
                            Text(
                                text = stringResource(R.string.w22_tap_play_to_review_voice_not_738f8),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        SocialAgeGroup.entries.forEach { group ->
                            val groupItems = grouped[group].orEmpty()
                            if (groupItems.isNotEmpty()) {
                                val groupBytes = groupItems.sumOf { it.sizeBytes }
                                Text(
                                    text = "${group.label} · ${groupItems.size} (${Formatters.formatBytes(groupBytes)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                                groupItems.forEachIndexed { idx, item ->
                                    val isPlaying = playingAudioPath == item.file.absolutePath
                                    SocialFileItemRow(
                                        item = item,
                                        isAudioMemo = summary.category == SocialCategory.VOICE_NOTES,
                                        isPlaying = isPlaying,
                                        onTogglePlay = { onTogglePlayAudio(item.file) },
                                        onOpen = { onOpenFile(item.file) },
                                        onMoveToVault = { onMoveToVault(item) },
                                        onDelete = { onDeleteFile(item) }
                                    )
                                    if (idx < groupItems.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                                            thickness = 0.5.dp,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (summary.items.size > 24) {
                            Text(
                                text = "+ ${summary.items.size - 24} more files",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SocialFileItemRow(
    item: SocialMediaItem,
    isAudioMemo: Boolean = false,
    isPlaying: Boolean = false,
    onTogglePlay: () -> Unit = {},
    onOpen: () -> Unit,
    onMoveToVault: () -> Unit = {},
    onDelete: () -> Unit
) {
    val dateStr = remember(item.modifiedMs) {
        SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(item.modifiedMs))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (isAudioMemo) onTogglePlay() else onOpen() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        if (isAudioMemo) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.file.name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val extra = item.clusterLabel?.let { " · $it" } ?: ""
            Text(
                text = "$dateStr · ${Formatters.formatBytes(item.sizeBytes)} · ${item.app.displayName}$extra",
                style = MonoMetricStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMoveToVault, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = "Move to Vault", modifier = Modifier.size(18.dp))
            }
            if (!isAudioMemo) {
                IconButton(onClick = onOpen, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open", modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}
