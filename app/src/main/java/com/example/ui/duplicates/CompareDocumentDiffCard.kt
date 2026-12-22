package com.example.ui.duplicates

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.data.scan.DiffLine
import com.example.data.scan.DiffLineKind
import com.example.data.scan.DocumentDiffEngine
import com.example.data.scan.DocumentDiffResult
import com.example.domain.model.MediaFile
import com.example.ui.components.SafaiCard
import com.example.ui.components.ThumbnailImage
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.CatDocument
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning

private enum class DocDiffViewMode {
    SIDE_BY_SIDE,
    UNIFIED,
    CHANGES_ONLY
}

private data class SideBySideDiffRow(
    val left: DiffLine?,
    val right: DiffLine?
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompareDocumentDiffCard(
    fileA: MediaFile,
    fileB: MediaFile,
    onOpenFile: (MediaFile) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var viewMode by rememberSaveable { mutableStateOf(DocDiffViewMode.SIDE_BY_SIDE) }

    val diffState by produceState<DocumentDiffResult?>(
        initialValue = null,
        key1 = fileA.path,
        key2 = fileB.path
    ) {
        value = DocumentDiffEngine.compareFiles(context, fileA, fileB)
    }

    SafaiCard(modifier = modifier.fillMaxWidth().testTag("compare_doc_diff_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Difference,
                    contentDescription = null,
                    tint = CatDocument,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.doc_diff_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val currentDiff = diffState
                if (currentDiff != null && currentDiff.hasReadableText) {
                    val badgeColor = if (currentDiff.similarityPercent >= 90) Success else Warning
                    Surface(
                        color = badgeColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = stringResource(R.string.doc_diff_subtitle_match, currentDiff.similarityPercent),
                            style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = badgeColor,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("doc_diff_overlap_badge")
                        )
                    }
                }
            }

            // Document A & B quick cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                DocumentDiffHeaderTile(
                    label = stringResource(R.string.doc_diff_label_a),
                    file = fileA,
                    onOpen = { onOpenFile(fileA) },
                    modifier = Modifier.weight(1f)
                )
                DocumentDiffHeaderTile(
                    label = stringResource(R.string.doc_diff_label_b),
                    file = fileB,
                    onOpen = { onOpenFile(fileB) },
                    modifier = Modifier.weight(1f)
                )
            }

            val diff = diffState
            if (diff == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.doc_diff_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (!diff.hasReadableText) {
                DiffInfoNotice(
                    text = stringResource(R.string.doc_diff_unavailable_notice),
                    modifier = Modifier.testTag("doc_diff_unavailable_notice")
                )
            } else {
                // Diff metrics pills
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    DiffStatPill(
                        text = stringResource(R.string.doc_diff_added_count, diff.addedCount),
                        color = Success
                    )
                    DiffStatPill(
                        text = stringResource(R.string.doc_diff_removed_count, diff.removedCount),
                        color = Danger
                    )
                    DiffStatPill(
                        text = stringResource(R.string.doc_diff_unchanged_count, diff.unchangedCount),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (diff.isPdfExtracted) {
                    DiffInfoNotice(text = stringResource(R.string.doc_diff_pdf_notice))
                }
                if (diff.truncated) {
                    DiffInfoNotice(
                        text = stringResource(
                            R.string.doc_diff_truncated_notice,
                            DocumentDiffEngine.DEFAULT_MAX_LINES
                        )
                    )
                }

                // Mode chips (48dp touch target)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    FilterChip(
                        selected = viewMode == DocDiffViewMode.SIDE_BY_SIDE,
                        onClick = { viewMode = DocDiffViewMode.SIDE_BY_SIDE },
                        label = { Text(stringResource(R.string.doc_diff_mode_side_by_side), fontSize = 11.sp, maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(viewMode == DocDiffViewMode.SIDE_BY_SIDE),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("doc_diff_mode_side_by_side")
                    )
                    FilterChip(
                        selected = viewMode == DocDiffViewMode.UNIFIED,
                        onClick = { viewMode = DocDiffViewMode.UNIFIED },
                        label = { Text(stringResource(R.string.doc_diff_mode_unified), fontSize = 11.sp, maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(viewMode == DocDiffViewMode.UNIFIED),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("doc_diff_mode_unified")
                    )
                    FilterChip(
                        selected = viewMode == DocDiffViewMode.CHANGES_ONLY,
                        onClick = { viewMode = DocDiffViewMode.CHANGES_ONLY },
                        label = { Text(stringResource(R.string.doc_diff_mode_changes_only), fontSize = 11.sp, maxLines = 1) },
                        colors = safaiFilterChipColors(),
                        border = safaiFilterChipBorder(viewMode == DocDiffViewMode.CHANGES_ONLY),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("doc_diff_mode_changes_only")
                    )
                }

                // Diff Viewport
                val visibleLines = remember(diff, viewMode) {
                    if (viewMode == DocDiffViewMode.CHANGES_ONLY) {
                        diff.lines.filter { it.kind != DiffLineKind.UNCHANGED }
                    } else {
                        diff.lines
                    }
                }
                val sideBySideRows = remember(diff) { buildSideBySideRows(diff.lines) }

                if (!diff.hasDifferences && viewMode == DocDiffViewMode.CHANGES_ONLY) {
                    DiffInfoNotice(text = stringResource(R.string.doc_diff_no_changes_visible))
                } else {
                    if (!diff.hasDifferences) {
                        Text(
                            text = stringResource(R.string.doc_diff_identical_notice),
                            style = MaterialTheme.typography.labelSmall,
                            color = Success,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(vScroll)
                        ) {
                            if (viewMode == DocDiffViewMode.SIDE_BY_SIDE) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.doc_diff_line_header_a)}: ${fileA.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${stringResource(R.string.doc_diff_line_header_b)}: ${fileB.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(hScroll)
                                ) {
                                    sideBySideRows.forEach { row ->
                                        SideBySideDiffLineRow(row = row)
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(hScroll)
                                ) {
                                    visibleLines.forEach { line ->
                                        UnifiedDiffLineRow(line = line)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentDiffHeaderTile(
    label: String,
    file: MediaFile,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val openCd = stringResource(R.string.doc_diff_open_cd, file.name)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        ThumbnailImage(file = file, size = 44.dp)
        Text(
            text = file.name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${file.extension.uppercase()} · ${Formatters.formatBytes(file.sizeBytes)}",
            style = MonoMetricStyle.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Button(
            onClick = onOpen,
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = openCd }
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.doc_diff_open_btn), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun DiffStatPill(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
    ) {
        Text(
            text = text,
            style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun DiffInfoNotice(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun UnifiedDiffLineRow(line: DiffLine) {
    val bg = when (line.kind) {
        DiffLineKind.ADDED -> Success.copy(alpha = 0.14f)
        DiffLineKind.REMOVED -> Danger.copy(alpha = 0.14f)
        DiffLineKind.UNCHANGED -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val marker = when (line.kind) {
        DiffLineKind.ADDED -> "+"
        DiffLineKind.REMOVED -> "-"
        DiffLineKind.UNCHANGED -> " "
    }
    val markerColor = when (line.kind) {
        DiffLineKind.ADDED -> Success
        DiffLineKind.REMOVED -> Danger
        DiffLineKind.UNCHANGED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val numA = line.lineNumberA?.toString()?.padStart(3) ?: "   "
    val numB = line.lineNumberB?.toString()?.padStart(3) ?: "   "

    Row(
        modifier = Modifier
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "$numA $numB",
            style = MonoMetricStyle.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            softWrap = false,
            maxLines = 1
        )
        Text(
            text = marker,
            style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = markerColor,
            softWrap = false,
            maxLines = 1
        )
        Text(
            text = line.text.ifEmpty { " " },
            style = MonoMetricStyle.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurface,
            softWrap = false,
            maxLines = 1
        )
    }
}

@Composable
private fun SideBySideDiffLineRow(row: SideBySideDiffRow) {
    Row(
        modifier = Modifier.padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SideBySideCell(line = row.left, isLeft = true)
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(18.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        )
        SideBySideCell(line = row.right, isLeft = false)
    }
}

@Composable
private fun SideBySideCell(line: DiffLine?, isLeft: Boolean) {
    val bg = when (line?.kind) {
        DiffLineKind.ADDED -> Success.copy(alpha = 0.14f)
        DiffLineKind.REMOVED -> Danger.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val numText = if (isLeft) line?.lineNumberA else line?.lineNumberB
    val prefixColor = when (line?.kind) {
        DiffLineKind.ADDED -> Success
        DiffLineKind.REMOVED -> Danger
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val marker = when (line?.kind) {
        DiffLineKind.ADDED -> "+"
        DiffLineKind.REMOVED -> "-"
        else -> " "
    }
    Row(
        modifier = Modifier
            .width(236.dp)
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = numText?.toString()?.padStart(3) ?: "   ",
            style = MonoMetricStyle.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            softWrap = false,
            maxLines = 1
        )
        Text(
            text = marker,
            style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
            color = prefixColor,
            softWrap = false,
            maxLines = 1
        )
        Text(
            text = line?.text.orEmpty().ifEmpty { " " },
            style = MonoMetricStyle.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun buildSideBySideRows(lines: List<DiffLine>): List<SideBySideDiffRow> {
    val rows = ArrayList<SideBySideDiffRow>(lines.size)
    var i = 0
    while (i < lines.size) {
        val current = lines[i]
        when (current.kind) {
            DiffLineKind.UNCHANGED -> {
                rows.add(SideBySideDiffRow(left = current, right = current))
                i++
            }
            DiffLineKind.REMOVED -> {
                val removedBatch = ArrayList<DiffLine>()
                while (i < lines.size && lines[i].kind == DiffLineKind.REMOVED) {
                    removedBatch.add(lines[i])
                    i++
                }
                val addedBatch = ArrayList<DiffLine>()
                while (i < lines.size && lines[i].kind == DiffLineKind.ADDED) {
                    addedBatch.add(lines[i])
                    i++
                }
                val maxLen = maxOf(removedBatch.size, addedBatch.size)
                for (k in 0 until maxLen) {
                    rows.add(
                        SideBySideDiffRow(
                            left = removedBatch.getOrNull(k),
                            right = addedBatch.getOrNull(k)
                        )
                    )
                }
            }
            DiffLineKind.ADDED -> {
                rows.add(SideBySideDiffRow(left = null, right = current))
                i++
            }
        }
    }
    return rows
}
