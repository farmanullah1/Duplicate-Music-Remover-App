package com.example.ui.duplicates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.Formatters
import com.example.domain.model.DuplicateGroupUi
import com.example.ui.components.DangerButton
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassDialog
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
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

    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.DeleteSweep,
        title = stringResource(R.string.dup_dialog_clean_group_title),
        text = {
            Text(
                stringResource(
                    R.string.dup_dialog_clean_group_body,
                    filesToRemove.size,
                    Formatters.formatBytes(toRemoveBytes),
                    group.files.firstOrNull()?.file?.name.orEmpty()
                )
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirmClean(group) },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(R.string.dup_dialog_clean_group_btn))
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

@Composable
internal fun DeleteForeverConfirmDialog(
    selectedCount: Int,
    selectedBytes: Long,
    onConfirmDeleteForever: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.DeleteForever,
        title = stringResource(R.string.dup_dialog_delete_forever_title),
        text = {
            Text(
                stringResource(
                    R.string.dup_dialog_delete_forever_body,
                    selectedCount,
                    Formatters.formatBytes(selectedBytes)
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDeleteForever,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(R.string.dup_dialog_delete_forever_btn))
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DuplicatesReviewBottomSheet(
    selectedCount: Int,
    selectedBytes: Long,
    onMoveToRecycleBin: () -> Unit,
    onRequestDeleteForever: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = stringResource(R.string.dup_sheet_review_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            SafetyBadgeChip(text = stringResource(R.string.dup_sheet_safe_badge))
            Text(
                text = stringResource(
                    R.string.dup_sheet_review_body,
                    selectedCount,
                    Formatters.formatBytes(selectedBytes)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        text = stringResource(R.string.dup_sheet_options_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.dup_sheet_options_body),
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
                    text = stringResource(R.string.dup_sheet_to_bin),
                    onClick = onMoveToRecycleBin,
                    icon = Icons.Rounded.DeleteOutline,
                    modifier = Modifier.weight(1f)
                )

                DangerButton(
                    text = stringResource(R.string.dup_sheet_delete_forever),
                    onClick = onRequestDeleteForever,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun RulePresetPreviewDialog(
    preview: RulePresetPreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.DeleteSweep,
        title = stringResource(R.string.dup_rule_preview_title, preview.preset.label),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = preview.preset.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_preset_preview_dialog")
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.dup_rule_preview_impact, preview.totalGroupsCount),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.dup_rule_preview_changing, preview.changedGroupsCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                R.string.dup_rule_preview_removing,
                                preview.removeFilesCount,
                                Formatters.formatBytes(preview.reclaimBytes)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (preview.protectedKeptCount > 0) {
                            Text(
                                text = stringResource(R.string.dup_rule_preview_protected, preview.protectedKeptCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("rule_preset_confirm_btn")
            ) {
                Text(stringResource(R.string.dup_rule_preview_apply))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("rule_preset_cancel_btn")
            ) {
                Text(stringResource(R.string.dup_dialog_cancel))
            }
        }
    )
}

