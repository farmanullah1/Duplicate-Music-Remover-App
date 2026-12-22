package com.example.ui.audit

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.data.privacy.ExifAuditInfo
import com.example.data.quality.BurstShotCluster
import com.example.ui.components.GlassDialog
import com.example.ui.components.ImageCurtainComparison
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import java.io.File

@Composable
internal fun PhotoAuditCompareDialog(
    context: Context,
    diagnostics: DiagnosticsLogger,
    first: AuditCandidate,
    second: AuditCandidate,
    onShowSnackbar: (String) -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = "Before / After Shot Compare",
        text = {
            ImageCurtainComparison(
                fileA = first.file,
                fileB = second.file,
                onOpenFile = { f ->
                    val res = SafeFileActions.openFile(context, File(f.path), f.mime, diagnostics, uriString = f.uri)
                    if (!res.success && res.message != null) onShowSnackbar(res.message)
                }
            )
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.photo_audit_dialog_done)) }
        }
    )
}

@Composable
internal fun ExifPrivacyAuditDialog(
    infos: List<ExifAuditInfo>,
    exifScopeLabel: String,
    totalScannedCount: Int,
    isExifBusy: Boolean,
    onAuditAllScanned: () -> Unit,
    onStripMetadata: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val gpsCount = infos.count { it.hasGps }
    val cameraCount = infos.count { it.hasCameraInfo }
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.PrivacyTip,
        title = "Photo EXIF & GPS Privacy",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = "Scope: $exifScopeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                if (infos.isEmpty()) {
                    Text(
                        "No GPS location or sensitive camera EXIF metadata found in this photo scope.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text(
                        "${infos.size} photo(s) contain embedded metadata ($gpsCount with GPS coordinates, $cameraCount with camera/device tags).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Stripping removes GPS, timestamps & camera serial numbers while keeping pixel quality & orientation intact. Originals are backed up to Recycle Bin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!exifScopeLabel.startsWith("All Scanned") && totalScannedCount > 60) {
                    OutlinedButton(
                        onClick = onAuditAllScanned,
                        enabled = !isExifBusy,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("exif_scan_all_btn")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.photo_audit_exif_audit_all_btn, totalScannedCount),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (infos.isNotEmpty()) {
                Button(
                    onClick = { onStripMetadata(infos.map { it.path }) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("exif_strip_confirm_btn")
                ) {
                    Text(stringResource(R.string.photo_audit_exif_strip_btn, infos.size))
                }
            } else {
                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(stringResource(R.string.photo_audit_dialog_ok)) }
            }
        },
        dismissButton = {
            if (infos.isNotEmpty()) {
                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(stringResource(R.string.dup_dialog_cancel)) }
            }
        }
    )
}

@Composable
internal fun BurstShotPickerDialog(
    clusters: List<BurstShotCluster>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onKeepBestAndTrashRest: (BurstShotCluster) -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("burst_picker_sheet"),
        icon = Icons.Rounded.BurstMode,
        title = "Burst Shot Auto-Picker",
        text = {
            if (clusters.isEmpty()) {
                Text(
                    text = "No rapid-fire camera burst groups remain.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.heightIn(max = 380.dp)
                ) {
                    items(clusters, key = { it.burstGroupKey }) { cluster ->
                        Surface(
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {}
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${cluster.allMembers.size} shots in ${cluster.folderName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = cluster.bestShot.badgeReason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    SafetyBadgeChip(
                                        text = "Save ${Formatters.formatBytes(cluster.totalReclaimableBytes)}",
                                        tint = Success
                                    )
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                    items(cluster.allMembers, key = { it.file.path }) { member ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.width(68.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(64.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            ) {
                                                AsyncImage(
                                                    model = member.file.uri ?: member.file.path,
                                                    contentDescription = member.file.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (member.isBestShot) {
                                                    Surface(
                                                        color = Success,
                                                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                                                        modifier = Modifier.align(Alignment.TopStart)
                                                    ) {
                                                        Text(
                                                            text = "BEST",
                                                            style = MonoMetricStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "${member.sharpnessScore}%",
                                                style = MonoMetricStyle.copy(fontSize = 10.sp),
                                                color = if (member.isBestShot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = { onKeepBestAndTrashRest(cluster) },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("burst_clean_btn_${cluster.burstGroupKey}")
                                ) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        stringResource(R.string.photo_audit_burst_keep_trash_btn, cluster.candidatesToTrash.size),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("burst_picker_done_btn")
            ) {
                Text(stringResource(R.string.photo_audit_dialog_done))
            }
        }
    )
}
