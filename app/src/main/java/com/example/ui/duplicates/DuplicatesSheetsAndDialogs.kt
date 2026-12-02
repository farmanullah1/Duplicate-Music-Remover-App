package com.example.ui.duplicates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.domain.model.DuplicateGroupUi
import com.example.ui.components.DangerButton
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.Danger
import com.example.ui.theme.Spacing

@Composable
internal fun CleanSingleGroupDialog(
    group: DuplicateGroupUi,
    fileKeepOverrides: Map<String, Boolean>,
    onConfirmClean: (DuplicateGroupUi) -> Unit,
    onDismiss: () -> Unit
) {
    var filesToRemove = group.files.filter { !(fileKeepOverrides[it.file.path] ?: it.recommendedKeep) }
    if (filesToRemove.isEmpty() && group.files.size > 1) {
        val keeper = group.files.firstOrNull { it.recommendedKeep } ?: group.files.first()
        filesToRemove = group.files.filter { it.file.path != keeper.file.path }
    }
    val toRemoveBytes = filesToRemove.sumOf { it.file.sizeBytes }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Danger) },
        title = { Text("Clean Duplicate Group?") },
        text = {
            Text(
                "You are about to remove ${filesToRemove.size} duplicate copies (${Formatters.formatBytes(toRemoveBytes)}) from \"${group.files.firstOrNull()?.file?.name}\".\n\n" +
                    "At least one original file will be safely kept. Redundant copies will be moved to your Recycle Bin."
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirmClean(group) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Clean Group")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun DeleteForeverConfirmDialog(
    selectedCount: Int,
    selectedBytes: Long,
    onConfirmDeleteForever: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Danger) },
        title = { Text("Delete Files Permanently?") },
        text = {
            Text(
                "You are about to permanently delete $selectedCount file(s) (${Formatters.formatBytes(selectedBytes)}).\n\n" +
                    "These files will not be moved to the Recycle Bin and cannot be recovered. Are you sure you want to proceed?"
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDeleteForever,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Delete Permanently")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DuplicatesReviewBottomSheet(
    selectedCount: Int,
    selectedBytes: Long,
    onMoveToRecycleBin: () -> Unit,
    onRequestDeleteForever: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = "Review Clean Selection",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            SafetyBadgeChip(text = "Safe auto-selection · Originals preserved")
            Text(
                text = "You are about to remove $selectedCount duplicate copies (${Formatters.formatBytes(selectedBytes)}). Every duplicate set will keep at least one original copy.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        text = "Safe Deletion Options",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "• Move to Recycle Bin: safe for 30 days with instant 1-tap restore.\n• Delete permanently: removes files immediately to free hardware storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                PrimaryButton(
                    text = "To Recycle Bin",
                    onClick = onMoveToRecycleBin,
                    icon = Icons.Rounded.DeleteOutline,
                    modifier = Modifier.weight(1f)
                )

                DangerButton(
                    text = "Delete Forever",
                    onClick = onRequestDeleteForever,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
