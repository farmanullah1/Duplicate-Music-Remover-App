package com.example.ui.inspector

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.core.Formatters
import com.example.data.inspector.ApkDownloadSnapshot
import com.example.data.inspector.ApkInspectItem
import com.example.data.inspector.ApkInstallRelation
import com.example.data.inspector.ApkRiskLevel
import com.example.data.inspector.OldDownloadItem
import com.example.ui.components.GlassDialog
import com.example.ui.components.IconBadge
import com.example.ui.components.OneTapIgnoreFolderButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatArchive
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import java.io.File

@Composable
internal fun ApkSummaryHero(
    snapshot: ApkDownloadSnapshot,
    autoCount: Int,
    onPickSafe: () -> Unit
) {
    SafaiCard(tonal = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.w22_downloads_archives_apks_308ef),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatBytes(snapshot.totalReclaimableBytes),
                    style = MonoMetricStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                if (snapshot.duplicateApkBytes > 0L || snapshot.archivesCount > 0) {
                    Text(
                        text = "${snapshot.archivesCount} archive(s) · ${snapshot.duplicateDownloadsCount} duplicate DLs · ${Formatters.formatBytes(snapshot.duplicateApkBytes)} old APKs",
                        style = MaterialTheme.typography.labelSmall,
                        color = Warning
                    )
                }
            }
            if (autoCount > 0) {
                FilledTonalButton(
                    onClick = onPickSafe,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("apk_auto_select_btn")
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Safe ($autoCount)", maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        SafetyBadgeChip(
            text = "Archive inspection only · Selected files go to Recycle Bin",
            tint = Success
        )
    }
}

@Composable
internal fun ApkTrashConfirmDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.DeleteSweep,
        title = "Move $count Installer/Download Files?",
        text = {
            Text(stringResource(R.string.w22_selected_apk_installers_and_c6c4a))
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
                Text(stringResource(R.string.w22_move_to_recycle_bin_45ac8))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ApkInspectRow(
    item: ApkInspectItem,
    selected: Boolean,
    onToggle: () -> Unit,
    onPreview: () -> Unit,
    onIgnoreFolder: () -> Unit
) {
    val iconBitmap = remember(item.path) {
        runCatching { item.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
    }

    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .clickable(onClick = onToggle)
            .testTag("apk_item_${item.fileName}")
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })

            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = item.appLabel,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                )
            } else {
                IconBadge(
                    icon = Icons.Rounded.Android,
                    tint = if (item.isCorrupt) Danger else CatApk,
                    size = 44.dp
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.appLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (!item.versionName.isNullOrBlank()) append("v${item.versionName} · ")
                        append("${Formatters.formatBytes(item.sizeBytes)} · ${item.ageDays}d old")
                    },
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    when {
                        item.isCorrupt -> SafetyBadgeChip(
                            text = "Corrupt Archive",
                            icon = Icons.Rounded.BrokenImage,
                            tint = Danger
                        )
                        item.isSupersededDuplicate -> SafetyBadgeChip(
                            text = "Older Duplicate Version",
                            icon = Icons.Rounded.History,
                            tint = Warning
                        )
                        else -> SafetyBadgeChip(
                            text = item.packageName ?: item.fileName,
                            icon = Icons.Rounded.VerifiedUser,
                            tint = CatApk
                        )
                    }
                    when (item.installRelation) {
                        ApkInstallRelation.SAME_VERSION -> SafetyBadgeChip(
                            text = "Installed (Same)",
                            tint = Success
                        )
                        ApkInstallRelation.OLDER_THAN_INSTALLED -> SafetyBadgeChip(
                            text = "Older than Installed",
                            tint = Warning
                        )
                        ApkInstallRelation.NEWER_THAN_INSTALLED -> SafetyBadgeChip(
                            text = "Update Available",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        else -> Unit
                    }
                    if (item.signatureMatchesInstalled == false) {
                        SafetyBadgeChip(
                            text = "Signature Mismatch",
                            icon = Icons.Rounded.WarningAmber,
                            tint = Danger
                        )
                    }
                    when (item.riskLevel) {
                        ApkRiskLevel.HIGH -> SafetyBadgeChip(
                            text = if (item.sensitivePermissionCount > 0) "High Risk (${item.sensitivePermissionCount})" else "High Risk",
                            icon = Icons.Rounded.Security,
                            tint = Danger
                        )
                        ApkRiskLevel.MEDIUM -> SafetyBadgeChip(
                            text = "Medium (${item.sensitivePermissionCount} perms)",
                            icon = Icons.Rounded.Security,
                            tint = Warning
                        )
                        ApkRiskLevel.LOW -> Unit
                    }
                }
                if (!item.signatureShortHash.isNullOrBlank()) {
                    Text(
                        text = "SHA-256 ${item.signatureShortHash}",
                        style = MonoMetricStyle.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            OneTapIgnoreFolderButton(
                folderPath = File(item.path).parent ?: item.path,
                onIgnoreFolder = { onIgnoreFolder() },
                compact = true
            )
            IconButton(onClick = onPreview, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Visibility, contentDescription = "Quick preview")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OldDownloadRow(
    item: OldDownloadItem,
    selected: Boolean,
    onToggle: () -> Unit,
    onIgnoreFolder: () -> Unit,
    onPreview: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .clickable(onClick = onToggle)
            .testTag("download_item_${item.fileName}")
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
            IconBadge(
                icon = if (item.isArchive) Icons.Rounded.FolderZip else Icons.Rounded.DownloadDone,
                tint = if (item.isArchive) CatArchive else MaterialTheme.colorScheme.primary,
                size = 44.dp
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.extension} · ${Formatters.formatBytes(item.sizeBytes)} · ${item.ageDays}d old",
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.isArchive || item.isDuplicateDownload) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (item.isArchive) {
                            SafetyBadgeChip(
                                text = "Archive",
                                icon = Icons.Rounded.FolderZip,
                                tint = CatArchive
                            )
                        }
                        if (item.isDuplicateDownload) {
                            SafetyBadgeChip(
                                text = "Duplicate Copy",
                                icon = Icons.Rounded.FileCopy,
                                tint = Warning
                            )
                        }
                    }
                }
            }

            OneTapIgnoreFolderButton(
                folderPath = File(item.path).parent ?: item.path,
                onIgnoreFolder = { onIgnoreFolder() },
                compact = true
            )
            IconButton(onClick = onPreview, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Visibility, contentDescription = "Quick preview")
            }
        }
    }
}
