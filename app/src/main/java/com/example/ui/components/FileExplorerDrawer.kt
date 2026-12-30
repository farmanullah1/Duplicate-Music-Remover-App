package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import com.example.ui.theme.GlassTokens
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.core.StorageAccess
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatDocument
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FileExplorerDrawer(
    initialDirectory: File? = null,
    preselectedPaths: Set<String> = emptySet(),
    initialMoveMode: Boolean = false,
    onDismiss: () -> Unit,
    onShareFiles: (List<File>) -> Unit,
    onMoveFiles: (paths: List<String>, targetDir: File) -> Unit,
    onTrashPaths: (List<String>) -> Unit,
    onOpenFile: (File) -> Unit = {}
) {
    val context = LocalContext.current
    val root = remember(context) { StorageAccess.primaryExternalRoot(context) ?: context.filesDir }
    var currentDir by remember {
        mutableStateOf(initialDirectory?.takeIf { it.exists() && it.isDirectory } ?: root)
    }
    var selectedPaths by remember { mutableStateOf(preselectedPaths) }
    var pickingDestination by remember { mutableStateOf(initialMoveMode && preselectedPaths.isNotEmpty()) }
    var pathsToMove by remember { mutableStateOf(if (initialMoveMode) preselectedPaths.toList() else emptyList()) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var refreshTick by remember { mutableStateOf(0) }

    val children by produceState(
        initialValue = emptyList<File>(),
        key1 = currentDir.absolutePath,
        key2 = pickingDestination,
        key3 = refreshTick
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val all = currentDir.listFiles()?.toList().orEmpty()
                all.filter { !it.name.startsWith(".") && (!pickingDestination || it.isDirectory) }
                    .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            }.getOrDefault(emptyList())
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    GlassBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("file_explorer_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    val canGoUp = currentDir.parentFile != null && currentDir.absolutePath != root.absolutePath
                    if (canGoUp) {
                        IconButton(
                            onClick = { currentDir = currentDir.parentFile ?: root },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Parent folder")
                        }
                    }
                    Column {
                        Text(
                            text = if (pickingDestination) "Pick Destination Folder" else "In-App File Explorer",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = currentDir.absolutePath.removePrefix(root.absolutePath).ifBlank { "/Internal Storage" },
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showNewFolderDialog = true },
                        modifier = Modifier.size(48.dp).testTag("explorer_new_folder_btn")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New folder")
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close explorer")
                    }
                }
            }

            if (pickingDestination) {
                Surface(
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = "Moving ${pathsToMove.size} file(s) here",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            TextButton(
                                onClick = {
                                    pickingDestination = false
                                    pathsToMove = emptyList()
                                },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.w22_cancel_ea478), maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    onMoveFiles(pathsToMove, currentDir)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("explorer_confirm_move_btn")
                            ) {
                                Text(stringResource(R.string.w22_move_here_6ba41), maxLines = 1)
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                contentPadding = PaddingValues(vertical = Spacing.xxs)
            ) {
                if (children.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Folder,
                            title = if (pickingDestination) "No Subfolders" else "Empty Folder",
                            message = if (pickingDestination) "Use Move Here or create a new folder above." else "No visible files or subfolders in this directory."
                        )
                    }
                } else {
                    items(children, key = { it.absolutePath }) { entry ->
                        val isSelected = entry.absolutePath in selectedPaths
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                                .combinedClickable(
                                    onClick = {
                                        if (entry.isDirectory) {
                                            currentDir = entry
                                        } else if (selectedPaths.isNotEmpty()) {
                                            selectedPaths = if (isSelected) selectedPaths - entry.absolutePath else selectedPaths + entry.absolutePath
                                        } else {
                                            onOpenFile(entry)
                                        }
                                    },
                                    onLongClick = {
                                        if (entry.isFile && !pickingDestination) {
                                            selectedPaths = if (isSelected) selectedPaths - entry.absolutePath else selectedPaths + entry.absolutePath
                                        }
                                    }
                                ),
                            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                if (entry.isFile && !pickingDestination) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = {
                                            selectedPaths = if (isSelected) selectedPaths - entry.absolutePath else selectedPaths + entry.absolutePath
                                        }
                                    )
                                } else {
                                    IconBadge(
                                        icon = if (entry.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        tint = if (entry.isDirectory) CatArchive else CatDocument,
                                        size = 36.dp
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (entry.isDirectory) "Folder" else Formatters.formatBytes(entry.length()),
                                        style = MonoMetricStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!pickingDestination && selectedPaths.isNotEmpty()) {
                val selectedFiles = selectedPaths.map { File(it) }.filter { it.isFile && it.exists() }
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        text = "${selectedPaths.size} item(s) selected",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                pathsToMove = selectedFiles.map { it.absolutePath }
                                pickingDestination = true
                            },
                            enabled = selectedFiles.isNotEmpty(),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("explorer_batch_move_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.w22_move_6bc36), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                onShareFiles(selectedFiles)
                            },
                            enabled = selectedFiles.isNotEmpty(),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("explorer_batch_share_btn")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.w22_share_5a95a), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = {
                                onTrashPaths(selectedPaths.toList())
                                selectedPaths = emptySet()
                                onDismiss()
                            },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("explorer_batch_trash_btn")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.w22_trash_a7e25), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        GlassDialog(
            onDismissRequest = { showNewFolderDialog = false },
            icon = Icons.Rounded.CreateNewFolder,
            title = "Create Folder",
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text(stringResource(R.string.w22_folder_name_71041)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newFolderName.trim()
                        if (trimmed.isNotEmpty() && !trimmed.contains('/')) {
                            val dir = File(currentDir, trimmed)
                            dir.mkdirs()
                            refreshTick++
                        }
                        newFolderName = ""
                        showNewFolderDialog = false
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.w22_create_686e6))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showNewFolderDialog = false },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.w22_cancel_ea478))
                }
            }
        )
    }
}
