package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.MediaFile
import com.example.ui.theme.CatAudio
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchMetadataAndRenameDialog(
    files: List<MediaFile>,
    onApplyRenames: (Map<String, String>) -> Unit,
    onApplyMetadata: (paths: List<String>, artist: String?, album: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    // Rename state
    var stripSuffixes by remember { mutableStateOf(true) }
    var applyTitleCase by remember { mutableStateOf(false) }
    var addNumbering by remember { mutableStateOf(false) }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }

    // Metadata state
    var commonArtist by remember { mutableStateOf("") }
    var commonAlbum by remember { mutableStateOf("") }

    // Compute live previews
    fun computeNewName(file: MediaFile, index: Int): String {
        val ext = if (file.extension.isNotEmpty()) ".${file.extension}" else ""
        var base = file.name.substringBeforeLast('.')

        if (stripSuffixes) {
            base = base.replace(Regex("(?i)\\s*\\([0-9]+\\)"), "")
                .replace(Regex("(?i)\\s*[-_]\\s*(copy|duplicate|320kbps|128kbps|official video)"), "")
                .trim()
        }

        if (findText.isNotEmpty()) {
            base = base.replace(findText, replaceText)
        }

        if (applyTitleCase) {
            base = base.split(" ").joinToString(" ") { word ->
                word.lowercase().replaceFirstChar { it.uppercase() }
            }
        }

        if (addNumbering) {
            val num = String.format(java.util.Locale.US, "%02d - ", index + 1)
            base = num + base.trimStart { it.isDigit() || it == '.' || it == '-' || it == ' ' }
        }

        return base.trim() + ext
    }

    val plannedRenames = remember(files, stripSuffixes, applyTitleCase, addNumbering, findText, replaceText) {
        files.mapIndexed { idx, f ->
            f.path to computeNewName(f, idx)
        }.toMap()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .imePadding()
                .navigationBarsPadding()
                .clip(RoundedCornerShape(GlassTokens.CardCornerRadius))
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(GlassTokens.CardCornerRadius)),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        IconBadge(
                            icon = Icons.Rounded.DriveFileRenameOutline,
                            tint = MaterialTheme.colorScheme.primary,
                            size = 40.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.batch_tools_title, files.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.batch_tools_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.dup_card_close))
                    }
                }

                // Tabs
                GlassSegmentedControl(
                    options = listOf(
                        0 to stringResource(R.string.batch_tools_tab_rename),
                        1 to stringResource(R.string.batch_tools_tab_tags)
                    ),
                    selectedId = selectedTab,
                    onSelect = { selectedTab = it }
                )

                if (selectedTab == 0) {
                    // Quick Action Presets
                    Text(stringResource(R.string.batch_tools_quick_rules), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        AssistChip(
                            onClick = { stripSuffixes = !stripSuffixes },
                            label = { Text(stringResource(R.string.batch_tools_rule_strip), maxLines = 1) },
                            leadingIcon = {
                                if (stripSuffixes) Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        AssistChip(
                            onClick = { applyTitleCase = !applyTitleCase },
                            label = { Text(stringResource(R.string.batch_tools_rule_title_case), maxLines = 1) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        AssistChip(
                            onClick = { addNumbering = !addNumbering },
                            label = { Text(stringResource(R.string.batch_tools_rule_numbers), maxLines = 1) },
                            leadingIcon = {
                                if (addNumbering) Icon(Icons.Rounded.FormatListNumbered, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }

                    // Find and Replace
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        OutlinedTextField(
                            value = findText,
                            onValueChange = { findText = it },
                            label = { Text(stringResource(R.string.batch_tools_find_label)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                        )
                        OutlinedTextField(
                            value = replaceText,
                            onValueChange = { replaceText = it },
                            label = { Text(stringResource(R.string.batch_tools_replace_label)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                        )
                    }

                    // Live Preview Table
                    Text(stringResource(R.string.batch_tools_preview_header, files.size), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            files.take(6).forEach { file ->
                                val newName = plannedRenames[file.path] ?: file.name
                                val isChanged = newName != file.name
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isChanged) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isChanged) {
                                        Text(" ➔ ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = newName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Success,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            if (files.size > 6) {
                                Text(
                                    text = stringResource(R.string.batch_tools_preview_more, files.size - 6),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    // ID3 Tag Metadata Fields
                    Text(stringResource(R.string.batch_tools_tags_header), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)

                    OutlinedTextField(
                        value = commonArtist,
                        onValueChange = { commonArtist = it },
                        label = { Text(stringResource(R.string.batch_tools_common_artist)) },
                        placeholder = { Text(stringResource(R.string.batch_tools_common_artist_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                    )

                    OutlinedTextField(
                        value = commonAlbum,
                        onValueChange = { commonAlbum = it },
                        label = { Text(stringResource(R.string.batch_tools_common_album)) },
                        placeholder = { Text(stringResource(R.string.batch_tools_common_album_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
                    )

                    AssistChip(
                        onClick = {
                            val sample = files.firstOrNull()?.name?.substringBeforeLast('.') ?: ""
                            if (sample.contains(" - ")) {
                                commonArtist = sample.split(" - ")[0].trim()
                            }
                        },
                        label = { Text(stringResource(R.string.batch_tools_auto_artist), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                    ) {
                        Text(stringResource(R.string.dup_dialog_cancel), maxLines = 1)
                    }

                    Button(
                        onClick = {
                            if (selectedTab == 0) {
                                onApplyRenames(plannedRenames)
                            } else {
                                onApplyMetadata(files.map { it.path }, commonArtist.takeIf { it.isNotBlank() }, commonAlbum.takeIf { it.isNotBlank() })
                            }
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(if (selectedTab == 0) R.string.batch_tools_rename_confirm else R.string.batch_tools_save_tags_confirm),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
