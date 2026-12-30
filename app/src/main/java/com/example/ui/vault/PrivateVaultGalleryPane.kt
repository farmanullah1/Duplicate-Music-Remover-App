package com.example.ui.vault

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.Formatters
import com.example.data.db.VaultItemEntity
import com.example.data.vault.VaultFolder
import com.example.data.vault.VaultNote
import com.example.ui.components.EmptyState
import com.example.ui.components.GlassProgressIndicator
import com.example.ui.components.IconBadge
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.RangeSelectionBar
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.StickyFolderHeader
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.components.rangeDragSelectable
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.SafaiHaptics
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import java.io.File

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun VaultGalleryPane(
    items: List<VaultItemEntity>,
    filteredItems: List<VaultItemEntity>,
    filter: VaultCategoryFilter,
    totalBytes: Long,
    isBusy: Boolean,
    isDecoyMode: Boolean,
    disguiseActive: Boolean = false,
    selectedIds: Set<Long>,
    pendingShareUris: List<Uri>,
    haptics: SafaiHaptics,
    onPickVisualMedia: () -> Unit,
    onPickDocuments: () -> Unit,
    onExportArchive: () -> Unit,
    showBackupBanner: Boolean = false,
    lastBackupAtMs: Long = 0L,
    hasNewItemsSinceBackup: Boolean = false,
    onSnoozeBackupBanner: () -> Unit = {},
    onDismissShareUris: () -> Unit,
    onImportPendingShareUris: () -> Unit,
    onSelectFilter: (VaultCategoryFilter) -> Unit,
    onResetFilter: () -> Unit,
    onFillSelectedRange: (List<Long>) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    onSetItemSelected: (Long, Boolean) -> Unit,
    onSetIdsSelected: (List<Long>, Boolean) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onInspectItem: (VaultItemEntity) -> Unit,
    onRestoreItem: (VaultItemEntity) -> Unit,
    onShredItem: (VaultItemEntity) -> Unit,
    loadThumb: suspend (VaultItemEntity) -> ByteArray?,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    folders: List<VaultFolder> = emptyList(),
    selectedFolderId: String? = null,
    notes: List<VaultNote> = emptyList(),
    totalNoteCount: Int = 0,
    onSearchQueryChange: (String) -> Unit = {},
    onSelectFolder: (String?) -> Unit = {},
    onNewFolderClick: () -> Unit = {},
    onNewNoteClick: () -> Unit = {},
    onOpenNote: (VaultNote) -> Unit = {},
    onDeleteNote: (String) -> Unit = {},
    onLongPressFolder: (VaultFolder) -> Unit = {},
    onMoveItemToFolder: (VaultItemEntity) -> Unit = {},
    isGridView: Boolean = true,
    onToggleViewMode: (Boolean) -> Unit = {}
) {
    Column(
        modifier = modifier.padding(horizontal = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Spacer(Modifier.height(Spacing.xxs))
        SafaiCard(tonal = true) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.w22_encrypted_storage_6e9c7),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${items.size} items · ${Formatters.formatBytes(totalBytes)}",
                        style = MonoMetricStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    if (disguiseActive && !isDecoyMode) {
                        SafetyBadgeChip(
                            text = "PIN Disguise",
                            icon = Icons.Rounded.Shield,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("vault_disguise_status_badge")
                        )
                    }
                    SafetyBadgeChip(text = "Unlocked", icon = Icons.Rounded.LockOpen, tint = Success)
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Button(
                    onClick = onPickVisualMedia,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("vault_add_media_btn")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.w22_photos_videos_4e218), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onPickDocuments,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("vault_add_docs_btn")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.w22_files_docs_59697), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!isDecoyMode) {
                Spacer(Modifier.height(Spacing.xs))
                if (lastBackupAtMs > 0L) {
                    Text(
                        text = buildString {
                            append(stringResource(R.string.vault_backup_last_date, Formatters.formatDate(lastBackupAtMs)))
                            if (hasNewItemsSinceBackup) {
                                append(" · ")
                                append(stringResource(R.string.vault_backup_banner_new_items))
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasNewItemsSinceBackup) Warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("vault_last_backup_label")
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = Warning.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, Warning.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth().testTag("vault_unlocked_recovery_note")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = Warning, modifier = Modifier.size(16.dp))
                        Text(
                            text = stringResource(R.string.w22_on_device_keystore_only_excl_6e52a),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (items.isNotEmpty()) {
                            TextButton(
                                onClick = onExportArchive,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.w22_backup_3500b), fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = !isDecoyMode && showBackupBanner && items.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
                color = Warning.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, Warning.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_backup_reminder_banner")
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        IconBadge(Icons.Rounded.Shield, Warning, size = 36.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.vault_backup_banner_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val body = if (lastBackupAtMs > 0L) {
                                stringResource(R.string.vault_backup_banner_overdue, Formatters.formatDate(lastBackupAtMs))
                            } else {
                                stringResource(R.string.vault_backup_banner_never)
                            }
                            Text(
                                text = body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hasNewItemsSinceBackup) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.vault_backup_banner_new_items),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Warning
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onSnoozeBackupBanner,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("vault_backup_snooze_btn")
                        ) {
                            Text(stringResource(R.string.vault_backup_snooze_btn), maxLines = 1)
                        }
                        Spacer(Modifier.width(Spacing.xs))
                        Button(
                            onClick = onExportArchive,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("vault_backup_export_btn")
                        ) {
                            Text(stringResource(R.string.vault_backup_export_btn), maxLines = 1)
                        }
                    }
                }
            }
        }

        if (pendingShareUris.isNotEmpty() && !isDecoyMode) {
            SafaiCard(
                tonal = false,
                modifier = Modifier.testTag("vault_share_import_banner")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    IconBadge(Icons.Rounded.Lock, MaterialTheme.colorScheme.primary, size = 40.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lock ${pendingShareUris.size} Shared Item(s)?",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.w22_encrypt_shared_files_immedia_19492),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismissShareUris,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.w22_dismiss_c8a59), maxLines = 1) }
                    Spacer(Modifier.width(Spacing.xs))
                    Button(
                        onClick = onImportPendingShareUris,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("vault_share_confirm_btn")
                    ) {
                        Text(stringResource(R.string.w22_encrypt_lock_9b803), maxLines = 1)
                    }
                }
            }
        }

        if (isBusy) {
            GlassProgressIndicator(
                progress = 1f,
                label = "Processing encrypted files…",
                height = 5.dp
            )
        }

        if (!isDecoyMode) {
            VaultSearchAndFolderBar(
                searchQuery = searchQuery,
                folders = folders,
                selectedFolderId = selectedFolderId,
                noteCount = totalNoteCount,
                onSearchQueryChange = onSearchQueryChange,
                onSelectFolder = onSelectFolder,
                onNewFolderClick = onNewFolderClick,
                onNewNoteClick = onNewNoteClick,
                onLongPressFolder = onLongPressFolder
            )
        }

        val showNotesOnly = selectedFolderId == PrivateVaultViewModel.NOTES_ONLY_FILTER_ID
        val folderNamesById = remember(folders) { folders.associate { it.id to it.name } }

        if (items.isNotEmpty() && !showNotesOnly) {
            val allLabel = stringResource(R.string.vault_filter_all)
            val photosLabel = stringResource(R.string.vault_filter_photos)
            val videosLabel = stringResource(R.string.vault_filter_videos)
            val docsLabel = stringResource(R.string.vault_filter_docs)
            val options = remember(items, allLabel, photosLabel, videosLabel, docsLabel) {
                listOf(
                    QuickFilterOption(VaultCategoryFilter.ALL, allLabel, items.size),
                    QuickFilterOption(VaultCategoryFilter.PHOTOS, photosLabel, items.count { it.mime?.startsWith("image/") == true }),
                    QuickFilterOption(VaultCategoryFilter.VIDEOS, videosLabel, items.count { it.mime?.startsWith("video/") == true }),
                    QuickFilterOption(VaultCategoryFilter.DOCS, docsLabel, items.count { it.mime?.startsWith("image/") != true && it.mime?.startsWith("video/") != true })
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                UnifiedFilterBar(
                    options = options,
                    selectedId = filter,
                    onSelect = onSelectFilter,
                    showReset = filter != VaultCategoryFilter.ALL || selectedFolderId != null || searchQuery.isNotEmpty(),
                    onReset = onResetFilter,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        haptics.tap()
                        onToggleViewMode(!isGridView)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("vault_view_mode_toggle")
                ) {
                    Icon(
                        imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = stringResource(
                            if (isGridView) R.string.vault_switch_to_list_cd else R.string.vault_switch_to_grid_cd
                        ),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (showNotesOnly) {
            if (notes.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Description,
                    title = stringResource(R.string.vault_notes_empty_title),
                    message = stringResource(R.string.vault_notes_empty_body),
                    actionLabel = stringResource(R.string.vault_new_note_btn),
                    onAction = onNewNoteClick,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    contentPadding = PaddingValues(bottom = Spacing.xxl)
                ) {
                    items(notes, key = { "note_${it.id}" }) { note ->
                        VaultNoteCard(
                            note = note,
                            folderName = note.folderId?.let { folderNamesById[it] },
                            onOpen = { onOpenNote(note) },
                            onDelete = { onDeleteNote(note.id) }
                        )
                    }
                }
            }
        } else if (items.isEmpty() && notes.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Shield,
                title = stringResource(R.string.vault_empty_title),
                message = stringResource(R.string.vault_empty_body),
                illustrationRes = R.drawable.img_vault_shield,
                modifier = Modifier.weight(1f)
            )
        } else if (filteredItems.isEmpty() && notes.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.FilterListOff,
                title = stringResource(R.string.vault_no_match_title),
                message = stringResource(R.string.vault_no_match_body),
                actionLabel = stringResource(R.string.vault_reset_filter_btn),
                onAction = onResetFilter,
                modifier = Modifier.weight(1f)
            )
        } else {
            val groupedByFolder = remember(filteredItems) {
                filteredItems.groupBy { item ->
                    File(item.originalPath).parentFile?.name?.ifBlank { "Root" } ?: "Vault"
                }
            }
            val flatOrderedIds = remember(groupedByFolder) {
                groupedByFolder.values.flatten().map { it.id }
            }
            val indexToItemKey = remember(groupedByFolder) {
                buildList<String?> {
                    groupedByFolder.forEach { (_, folderItems) ->
                        add(null)
                        folderItems.forEach { add(it.id.toString()) }
                    }
                }
            }
            val vaultListState = rememberLazyListState()

            if (selectedIds.isNotEmpty() && !isDecoyMode) {
                RangeSelectionBar(
                    selectedCount = selectedIds.size,
                    onSelectRange = if (selectedIds.size >= 2) {
                        { onFillSelectedRange(flatOrderedIds) }
                    } else null,
                    onSelectAll = onSelectAllVisible,
                    onClear = onClearSelection
                )
            }

            LazyColumn(
                state = vaultListState,
                modifier = Modifier
                    .weight(1f)
                    .rangeDragSelectable(
                        listState = vaultListState,
                        enabled = !isDecoyMode && flatOrderedIds.isNotEmpty(),
                        keyAtListIndex = { idx -> indexToItemKey.getOrNull(idx) },
                        isSelected = { key -> key.toLongOrNull()?.let { it in selectedIds } == true },
                        onSetSelected = { key, sel -> key.toLongOrNull()?.let { onSetItemSelected(it, sel) } },
                        onTick = { haptics.tap() }
                    ),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                contentPadding = PaddingValues(
                    bottom = if (selectedIds.isNotEmpty() && !isDecoyMode) 112.dp else Spacing.xxl
                )
            ) {
                if (notes.isNotEmpty() && !isDecoyMode) {
                    item(key = "vault_notes_header") {
                        Text(
                            text = stringResource(R.string.vault_notes_section_title, notes.size),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = Spacing.xs, bottom = 2.dp)
                        )
                    }
                    items(notes, key = { "inline_note_${it.id}" }) { note ->
                        VaultNoteCard(
                            note = note,
                            folderName = note.folderId?.let { folderNamesById[it] },
                            onOpen = { onOpenNote(note) },
                            onDelete = { onDeleteNote(note.id) }
                        )
                    }
                }
                groupedByFolder.forEach { (folderName, folderItems) ->
                    val folderIds = folderItems.map { it.id }
                    val folderSelected = folderIds.count { it in selectedIds }
                    stickyHeader(key = "vault_hdr_$folderName") {
                        StickyFolderHeader(
                            folderTitle = folderName,
                            itemCount = folderItems.size,
                            totalBytes = folderItems.sumOf { it.sizeBytes },
                            selectedCount = folderSelected,
                            onToggleSelectFolder = if (!isDecoyMode) {
                                {
                                    val selectAllInFolder = folderSelected < folderIds.size
                                    onSetIdsSelected(folderIds, selectAllInFolder)
                                }
                            } else null
                        )
                    }
                    if (isGridView) {
                        val rows = folderItems.chunked(3)
                        items(rows, key = { row -> "grid_${folderName}_${row.first().id}" }) { rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vault_grid_row"),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                rowItems.forEach { item ->
                                    VaultItemGridTile(
                                        item = item,
                                        isSelected = item.id in selectedIds,
                                        loadThumb = { loadThumb(item) },
                                        onInspect = {
                                            if (selectedIds.isNotEmpty()) onToggleSelection(item.id)
                                            else onInspectItem(item)
                                        },
                                        onToggleSelect = { onToggleSelection(item.id) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat((3 - rowItems.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(folderItems, key = { it.id }) { item ->
                            VaultItemRow(
                                item = item,
                                isSelected = item.id in selectedIds,
                                selectionActive = selectedIds.isNotEmpty(),
                                loadThumb = { loadThumb(item) },
                                onInspect = {
                                    if (selectedIds.isNotEmpty()) onToggleSelection(item.id)
                                    else onInspectItem(item)
                                },
                                onToggleSelect = { onToggleSelection(item.id) },
                                onRestore = { onRestoreItem(item) },
                                onShred = { onShredItem(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}
