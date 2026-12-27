package com.example.ui.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.data.settings.FolderColorTag
import com.example.data.vault.VaultFolder
import com.example.data.vault.VaultNote
import com.example.ui.components.GlassDialog
import com.example.ui.components.SafaiCard
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VaultSearchAndFolderBar(
    searchQuery: String,
    folders: List<VaultFolder>,
    selectedFolderId: String?,
    noteCount: Int,
    onSearchQueryChange: (String) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onNewFolderClick: () -> Unit,
    onNewNoteClick: () -> Unit,
    onLongPressFolder: (VaultFolder) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.vault_search_placeholder)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.vault_search_clear_cd)
                        )
                    }
                }
            },
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vault_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedFolderId == null,
                onClick = { onSelectFolder(null) },
                label = { Text(stringResource(R.string.vault_folder_all), maxLines = 1) },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            )

            FilterChip(
                selected = selectedFolderId == PrivateVaultViewModel.NOTES_ONLY_FILTER_ID,
                onClick = {
                    val next = if (selectedFolderId == PrivateVaultViewModel.NOTES_ONLY_FILTER_ID) null
                    else PrivateVaultViewModel.NOTES_ONLY_FILTER_ID
                    onSelectFolder(next)
                },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Rounded.StickyNote2, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = {
                    Text(
                        stringResource(R.string.vault_notes_chip, noteCount),
                        maxLines = 1
                    )
                },
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("vault_notes_filter_chip")
            )

            folders.forEach { folder ->
                val isSelected = selectedFolderId == folder.id
                val dotColor = Color(folder.colorHex)
                Surface(
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                        .combinedClickable(
                            onClick = { onSelectFolder(if (isSelected) null else folder.id) },
                            onLongClick = { onLongPressFolder(folder) }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onNewFolderClick,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("vault_new_folder_btn")
            ) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.vault_new_folder_btn), maxLines = 1)
            }

            OutlinedButton(
                onClick = onNewNoteClick,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("vault_new_note_btn")
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.vault_new_note_btn), maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VaultNoteCard(
    note: VaultNote,
    folderName: String?,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    SafaiCard(
        tonal = true,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.CardCornerRadius))
            .combinedClickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Surface(
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (note.body.isNotBlank()) {
                    Text(
                        text = note.body.replace('\n', ' '),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Formatters.formatDate(note.updatedAtMs),
                        style = MonoMetricStyle.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!folderName.isNullOrBlank()) {
                        Text(
                            text = "· $folderName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.vault_note_delete_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun CreateVaultFolderDialog(
    onConfirm: (name: String, colorHex: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedHex by remember { mutableLongStateOf(FolderColorTag.TEAL.hex) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.vault_create_folder_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.vault_folder_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_folder_name_input")
                )
                Text(
                    text = stringResource(R.string.vault_folder_color_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FolderColorTag.entries.forEach { tag ->
                        val active = tag.hex == selectedHex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(onClick = { selectedHex = tag.hex })
                                .semantics { contentDescription = tag.label },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(tag.hex)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (active) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), selectedHex) },
                enabled = name.trim().isNotEmpty(),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.vault_create_btn), maxLines = 1)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel), maxLines = 1)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VaultNoteEditorDialog(
    initialNote: VaultNote?,
    folders: List<VaultFolder>,
    defaultFolderId: String?,
    onSave: (noteId: String?, title: String, body: String, folderId: String?) -> Unit,
    onDelete: ((String) -> Unit)?,
    onDismiss: () -> Unit
) {
    var title by remember(initialNote?.id) { mutableStateOf(initialNote?.title.orEmpty()) }
    var body by remember(initialNote?.id) { mutableStateOf(initialNote?.body.orEmpty()) }
    var folderId by remember(initialNote?.id) { mutableStateOf(initialNote?.folderId ?: defaultFolderId) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = stringResource(
            if (initialNote == null) R.string.vault_note_new_title else R.string.vault_note_edit_title
        ),
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.vault_note_encryption_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text(stringResource(R.string.vault_note_title_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_note_title_input")
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it.take(20_000) },
                    label = { Text(stringResource(R.string.vault_note_body_label)) },
                    minLines = 4,
                    maxLines = 10,
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_note_body_input")
                )
                if (folders.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.vault_note_folder_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = folderId == null,
                            onClick = { folderId = null },
                            label = { Text(stringResource(R.string.vault_folder_none), maxLines = 1) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        folders.forEach { folder ->
                            FilterChip(
                                selected = folderId == folder.id,
                                onClick = { folderId = folder.id },
                                label = { Text(folder.name, maxLines = 1) },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(initialNote?.id, title, body, folderId) },
                enabled = title.isNotBlank() || body.isNotBlank(),
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp).testTag("vault_note_save_btn")
            ) {
                Text(stringResource(R.string.action_save), maxLines = 1)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialNote != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(initialNote.id) },
                        colors = ButtonDefaults.textButtonColors(contentColor = Danger),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.action_delete), maxLines = 1)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), maxLines = 1)
                }
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AssignVaultFolderDialog(
    itemName: String,
    folders: List<VaultFolder>,
    currentFolderId: String?,
    onAssign: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.vault_move_folder_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = itemName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = if (currentFolderId == null) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .combinedClickable(onClick = { onAssign(null) })
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.vault_folder_none), fontWeight = FontWeight.Medium)
                    }
                }
                folders.forEach { folder ->
                    val active = currentFolderId == folder.id
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                            .combinedClickable(onClick = { onAssign(folder.id) })
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(folder.colorHex))
                            )
                            Text(folder.name, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            if (active) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_cancel), maxLines = 1)
            }
        }
    )
}
