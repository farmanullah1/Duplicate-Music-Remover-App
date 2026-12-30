package com.example.ui.duplicates

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.SafeFileActions
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MediaFile
import com.example.ui.components.DangerButton
import com.example.ui.components.EmptyState
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import java.io.File

/**
 * Wide-screen / tablet inline master-detail comparison pane for DuplicatesScreen.
 * Reuses [CompareGroupPreviewSection] (including Audio AB-loop, Synchronized Video Compare,
 * Image Curtain Compare, and Wave 2 offline Document Diff) plus [ComparisonMatrixCard].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DuplicatesInlineComparePane(
    group: DuplicateGroupUi?,
    groupIndex: Int,
    totalGroups: Int,
    fileKeepOverrides: Map<String, Boolean>,
    protectedFolders: Set<String>,
    diagnostics: DiagnosticsLogger,
    onStepGroup: (Int) -> Unit,
    onOpenFullCompare: (Long) -> Unit,
    onToggleKeep: (DuplicateGroupUi, String) -> Unit,
    onSelectStrategy: (DuplicateGroupUi, KeepStrategy) -> Unit,
    onEditTags: (MediaFile) -> Unit,
    onNotDuplicate: (DuplicateGroupUi) -> Unit,
    onCleanGroup: (DuplicateGroupUi) -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (group == null) {
        EmptyState(
            icon = Icons.Rounded.Compare,
            title = stringResource(R.string.dup_inline_compare_empty_title),
            message = stringResource(R.string.dup_inline_compare_empty_body),
            modifier = modifier.fillMaxSize().testTag("dup_inline_compare_empty")
        )
        return
    }

    val context = LocalContext.current
    val coordinator = remember(context) { PlayerCoordinator(context) }
    val playerState by coordinator.state.collectAsStateWithLifecycle()

    DisposableEffect(coordinator, group.id) {
        coordinator.pause()
        onDispose { coordinator.pause() }
    }
    DisposableEffect(coordinator) {
        onDispose { coordinator.release() }
    }

    val removeCount = group.files.count { member ->
        val isProt = DuplicatesViewModel.isPathProtected(member.file.path, protectedFolders)
        val keep = fileKeepOverrides[member.file.path] ?: if (isProt) true else member.recommendedKeep
        !keep && !isProt
    }
    val copiedMsg = stringResource(R.string.compare_path_copied)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.sm)
            .padding(top = Spacing.xs, bottom = Spacing.xxl)
            .testTag("dup_inline_compare_pane"),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        // Navigation header: Prev / Counter / Next / Full Compare
        SafaiCard(tonal = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                IconButton(
                    onClick = { onStepGroup(-1) },
                    enabled = groupIndex > 0,
                    modifier = Modifier.size(48.dp).testTag("dup_inline_prev_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(R.string.dup_inline_compare_prev_cd)
                    )
                }
                Text(
                    text = stringResource(R.string.dup_inline_compare_position, groupIndex + 1, totalGroups),
                    style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onStepGroup(1) },
                    enabled = groupIndex in 0 until totalGroups - 1,
                    modifier = Modifier.size(48.dp).testTag("dup_inline_next_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.dup_inline_compare_next_cd)
                    )
                }
                OutlinedButton(
                    onClick = { onOpenFullCompare(group.id) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("dup_inline_full_compare_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.dup_inline_compare_open_full), maxLines = 1, fontSize = 12.sp)
                }
            }
        }

        // Rich category-specific preview (Audio AB-loop / Video Sync / Image Curtain / Document Diff)
        CompareGroupPreviewSection(
            group = group,
            playerState = playerState,
            coordinator = coordinator,
            onEditTags = onEditTags,
            onOpenFile = { file ->
                val res = SafeFileActions.openFile(context, File(file.path), file.mime, diagnostics, uriString = file.uri)
                if (!res.success && res.message != null) onShowSnackbar(res.message)
            }
        )

        // Decision & strategy controls
        SafaiCard(tonal = true) {
            Text(
                text = stringResource(R.string.dup_inline_compare_keep_header),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(Spacing.xxs))
            SafetyBadgeChip(text = stringResource(R.string.dup_inline_compare_safe_note))
            Spacer(Modifier.height(Spacing.xs))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                listOf(
                    KeepStrategy.NEWEST to stringResource(R.string.dup_preset_newest),
                    KeepStrategy.OLDEST to stringResource(R.string.dup_preset_oldest),
                    KeepStrategy.LARGEST to stringResource(R.string.dup_preset_best_quality)
                ).forEach { (strategy, label) ->
                    AssistChip(
                        onClick = { onSelectStrategy(group, strategy) },
                        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Spacer(Modifier.height(Spacing.xs))
            group.files.forEach { member ->
                val isProt = DuplicatesViewModel.isPathProtected(member.file.path, protectedFolders)
                val isKeep = fileKeepOverrides[member.file.path] ?: if (isProt) true else member.recommendedKeep
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = member.file.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = Spacing.xs)
                    )
                    KeepRemoveToggle(
                        isKeep = isKeep,
                        onToggle = { onToggleKeep(group, member.file.path) }
                    )
                }
            }

            Spacer(Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                OutlinedButton(
                    onClick = { onNotDuplicate(group) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dup_inline_compare_not_dup),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DangerButton(
                    text = stringResource(R.string.dup_inline_compare_clean_btn, removeCount.coerceAtLeast(1)),
                    onClick = { onCleanGroup(group) },
                    modifier = Modifier.weight(1f).testTag("dup_inline_clean_set_btn")
                )
            }
        }

        // Metadata matrix
        ComparisonMatrixCard(
            group = group,
            onCopyPath = { path ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.w22_file_path_5da9d), path))
                onShowSnackbar(copiedMsg)
            },
            onEditTags = onEditTags
        )
    }
}
