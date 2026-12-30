package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.data.scan.ScanPhase
import com.example.data.scan.ScanState
import com.example.data.settings.ScanPreset
import com.example.ui.components.GlassDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.ScanRadarGraphic
import com.example.ui.components.StatPill
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Gold400
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

@Composable
internal fun HomeScanRunningContent(
    state: ScanState.Running,
    onCancelScan: () -> Unit
) {
    val p = state.progress
    Column(modifier = Modifier.padding(Spacing.md)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                val radarProgress = if (p.total > 0) {
                    (p.processed.toFloat() / p.total.toFloat()).coerceIn(0f, 1f)
                } else null
                ScanRadarGraphic(
                    progressFraction = radarProgress,
                    accentColor = Color.White,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_scan_radar")
                )
                Text(
                    text = when (p.phase) {
                        ScanPhase.ENUMERATING -> stringResource(R.string.home_phase_enumerating)
                        ScanPhase.READING_INFO -> stringResource(R.string.home_phase_reading)
                        ScanPhase.HASHING -> stringResource(R.string.home_phase_hashing)
                        ScanPhase.COMPARING -> stringResource(R.string.home_phase_comparing)
                        ScanPhase.SAVING -> stringResource(R.string.home_phase_saving)
                        ScanPhase.DONE -> stringResource(R.string.home_phase_done)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onCancelScan,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.home_cancel), color = Warning, maxLines = 1)
            }
        }
        Spacer(Modifier.height(Spacing.sm))

        if (p.total > 0) {
            val progressFraction = (p.processed.toFloat() / p.total.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius)),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.22f)
            )
            Spacer(Modifier.height(Spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.home_scan_progress_files, p.processed, p.total),
                    style = MonoMetricStyle,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = if (p.groupsFound > 0) stringResource(R.string.home_scan_progress_sets, p.groupsFound) else "",
                    style = MonoMetricStyle,
                    color = Gold400
                )
            }
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius)),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.22f)
            )
        }

        if (p.throttleLabel != null) {
            Spacer(Modifier.height(Spacing.xs))
            Surface(
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("scan_throttle_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatterySaver,
                        contentDescription = null,
                        tint = Gold400,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = p.throttleLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }

        if (p.currentPath.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = p.currentPath,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun HomeScanFinishedContent(
    state: ScanState.Finished,
    onShowUnreadableDialog: () -> Unit,
    onNavigateToDuplicates: (String?) -> Unit,
    onRequestScan: () -> Unit
) {
    Column(modifier = Modifier.padding(Spacing.md)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Success)
            Text(
                text = stringResource(R.string.home_scan_completed),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatPill(
                icon = Icons.Rounded.Description,
                value = state.filesScanned.toString(),
                label = stringResource(R.string.home_scan_stat_scanned)
            )
            StatPill(
                icon = Icons.Rounded.ContentCopy,
                value = state.groups.toString(),
                label = stringResource(R.string.home_scan_stat_sets),
                tint = Gold400
            )
            StatPill(
                icon = Icons.Rounded.DeleteSweep,
                value = Formatters.formatBytes(state.reclaimableBytes),
                label = stringResource(R.string.home_scan_stat_can_free),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        if (state.unreadable > 0) {
            Spacer(Modifier.height(Spacing.xs))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clickable(onClick = onShowUnreadableDialog)
            ) {
                Icon(
                    Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = Warning,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.home_scan_unreadable_tap, state.unreadable),
                    style = MaterialTheme.typography.labelSmall,
                    color = Warning,
                    textDecoration = TextDecoration.Underline
                )
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            PrimaryButton(
                text = stringResource(R.string.home_review_duplicates),
                onClick = { onNavigateToDuplicates(null) },
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onRequestScan,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.heightIn(min = 52.dp)
            ) {
                Text(stringResource(R.string.home_scan_again), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun HomeScanFailedContent(
    state: ScanState.Failed,
    onRequestScan: () -> Unit
) {
    Column(modifier = Modifier.padding(Spacing.md)) {
        Text(
            text = stringResource(R.string.home_scan_failed, state.message),
            style = MaterialTheme.typography.bodyLarge,
            color = Danger
        )
        Spacer(Modifier.height(Spacing.sm))
        PrimaryButton(
            text = stringResource(R.string.home_retry_scan),
            onClick = onRequestScan,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun CreateScanPresetDialog(
    onSaveScanPreset: (ScanPreset) -> Unit,
    onDismiss: () -> Unit
) {
    val nameState = remember { mutableStateOf("") }
    val minKbState = remember { mutableStateOf("100") }
    val imagesState = remember { mutableStateOf(true) }
    val videosState = remember { mutableStateOf(true) }
    val audioState = remember { mutableStateOf(true) }
    val docsState = remember { mutableStateOf(true) }
    val apksState = remember { mutableStateOf(true) }
    val ecoState = remember { mutableStateOf(false) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.home_scan_preset_dialog_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(
                    value = nameState.value,
                    onValueChange = { nameState.value = it.take(32) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.home_scan_preset_name_label)) },
                    placeholder = { Text(stringResource(R.string.home_scan_preset_name_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scan_preset_name_input")
                )
                OutlinedTextField(
                    value = minKbState.value,
                    onValueChange = { v -> minKbState.value = v.filter { it.isDigit() }.take(6) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.home_scan_preset_min_size)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        stringResource(R.string.cat_photos) to imagesState,
                        stringResource(R.string.cat_videos) to videosState,
                        stringResource(R.string.cat_audio) to audioState,
                        stringResource(R.string.cat_docs) to docsState,
                        stringResource(R.string.cat_apks) to apksState
                    ).forEach { (label, state) ->
                        FilterChip(
                            selected = state.value,
                            onClick = { state.value = !state.value },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.home_scan_preset_eco),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(
                        checked = ecoState.value,
                        onCheckedChange = { ecoState.value = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = nameState.value.trim().isNotBlank(),
                onClick = {
                    onSaveScanPreset(
                        ScanPreset(
                            name = nameState.value.trim(),
                            scanAudio = audioState.value,
                            scanImages = imagesState.value,
                            scanVideos = videosState.value,
                            scanDocuments = docsState.value,
                            scanArchivesApks = apksState.value,
                            minFileSizeKb = minKbState.value.toIntOrNull() ?: 10,
                            lowPowerMode = ecoState.value
                        )
                    )
                    onDismiss()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("scan_preset_save_btn")
            ) {
                Text(stringResource(R.string.home_scan_preset_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.home_cancel))
            }
        }
    )
}
