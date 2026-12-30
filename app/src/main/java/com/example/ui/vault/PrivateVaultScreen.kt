package com.example.ui.vault

import android.app.Activity
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.data.db.VaultItemEntity
import com.example.data.settings.AppSettings
import com.example.data.settings.CustomizationDefaults
import com.example.data.vault.VaultFolder
import com.example.data.vault.VaultNote
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.EmptyState
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.TopBarOverflowAction
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.rememberIsWideLayout
import com.example.ui.components.safaiKeyboardShortcuts
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivateVaultScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    pendingShareUris: List<Uri> = emptyList(),
    onClearPendingShareUris: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    viewModel: PrivateVaultViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            PrivateVaultViewModel(
                vaultRepository = c.vaultRepository,
                statsRepository = c.statsRepository,
                diagnostics = c.diagnosticsLogger,
                stringResolver = c.stringResolver,
                settingsRepository = c.settingsRepository
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberSafaiHaptics()
    val scope = rememberCoroutineScope()
    val isWide = rememberIsWideLayout()

    val settings by appContainer.settingsRepository.flow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val isDecoyMode by viewModel.isDecoyMode.collectAsStateWithLifecycle()
    val rawItems by viewModel.items.collectAsStateWithLifecycle()
    val rawFilteredItems by viewModel.filteredItems.collectAsStateWithLifecycle()
    val rawFilteredNotes by viewModel.filteredNotes.collectAsStateWithLifecycle()
    val workspace by viewModel.workspace.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val rawTotalBytes by viewModel.totalBytes.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    val items = if (isDecoyMode) emptyList() else rawItems
    val filteredItems = if (isDecoyMode) emptyList() else rawFilteredItems
    val filteredNotes = if (isDecoyMode) emptyList() else rawFilteredNotes
    val totalBytes = if (isDecoyMode) 0L else rawTotalBytes

    var inspectingItem by remember { mutableStateOf<VaultItemEntity?>(null) }
    var itemToShred by remember { mutableStateOf<VaultItemEntity?>(null) }
    var confirmBatchShred by remember { mutableStateOf(false) }
    var pendingExportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var folderToDelete by remember { mutableStateOf<VaultFolder?>(null) }
    var editingNote by remember { mutableStateOf<VaultNote?>(null) }
    var showNoteEditor by remember { mutableStateOf(false) }
    var itemToMoveFolder by remember { mutableStateOf<VaultItemEntity?>(null) }

    val disguiseActive = settings.vaultDisguiseEnabled && !settings.vaultPinHash.isNullOrBlank()
    val nowForBackup = remember(isUnlocked, settings.lastVaultBackupAtMs, settings.vaultBackupBannerDismissedAtMs, settings.vaultBackupReminderDays) {
        System.currentTimeMillis()
    }
    val showBackupBanner = !isDecoyMode &&
        items.isNotEmpty() &&
        settings.isVaultBackupOverdue(nowForBackup) &&
        !settings.isVaultBackupBannerSnoozed(nowForBackup)
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        val hadSecureFlag = ((window?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_SECURE) != 0
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (!hadSecureFlag) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val autoLockSeconds = CustomizationDefaults.normalizeVaultAutoLockSeconds(settings.vaultAutoLockSeconds)
    var backgroundedAtMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner, autoLockSeconds) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (autoLockSeconds == 0) {
                        inspectingItem = null
                        viewModel.lock()
                    } else if (autoLockSeconds > 0) {
                        backgroundedAtMs = System.currentTimeMillis()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    val leftAt = backgroundedAtMs
                    backgroundedAtMs = 0L
                    if (autoLockSeconds > 0 && leftAt > 0L) {
                        val elapsedMs = System.currentTimeMillis() - leftAt
                        if (elapsedMs >= autoLockSeconds * 1000L) {
                            inspectingItem = null
                            viewModel.lock()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (autoLockSeconds >= 0) viewModel.lock()
        }
    }

    LaunchedEffect(isUnlocked, lastInteractionMs, autoLockSeconds) {
        if (isUnlocked && autoLockSeconds > 0) {
            delay(autoLockSeconds * 1000L)
            inspectingItem = null
            viewModel.lock()
            onShowSnackbar("Private Vault locked after inactivity")
        }
    }

    val visualPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importUris(uris) { onShowSnackbar(it) }
    }

    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importUris(uris) { onShowSnackbar(it) }
    }

    val exportArchiveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) pendingExportUri = uri }

    val importArchiveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) pendingImportUri = uri }

    val triggerBiometric: () -> Unit = {
        launchVaultBiometricPrompt(
            context = context,
            onAuthenticated = {
                haptics.confirm()
                viewModel.unlock()
            },
            onAuthError = viewModel::setAuthError
        )
    }

    BackHandler { onNavigateBack() }

    val scaffoldTitle = when {
        isUnlocked -> stringResource(R.string.vault_title)
        disguiseActive -> "Calculator"
        else -> stringResource(R.string.vault_title)
    }
    val scaffoldSubtitle = when {
        isUnlocked -> "${items.size} encrypted items · ${Formatters.formatBytes(totalBytes)}"
        disguiseActive -> null
        else -> "Locked"
    }

    SafaiScreenScaffold(
        title = scaffoldTitle,
        subtitle = scaffoldSubtitle,
        onNavigateBack = onNavigateBack,
        overflowActions = buildList {
            if (isUnlocked && !isDecoyMode) {
                if (selectedIds.size == 1 && workspace.folders.isNotEmpty()) {
                    val onlyId = selectedIds.first()
                    items.firstOrNull { it.id == onlyId }?.let { onlyItem ->
                        add(
                            TopBarOverflowAction(
                                id = "vault_move_folder",
                                label = stringResource(R.string.vault_move_folder_title),
                                icon = Icons.Rounded.Lock,
                                enabled = !isBusy,
                                onClick = { itemToMoveFolder = onlyItem }
                            )
                        )
                    }
                }
                add(
                    TopBarOverflowAction(
                        id = "vault_import_archive",
                        label = "Import .safai-vault Backup",
                        icon = Icons.Rounded.FileUpload,
                        enabled = !isBusy,
                        onClick = { importArchiveLauncher.launch(arrayOf("*/*")) }
                    )
                )
                if (items.isNotEmpty()) {
                    add(
                        TopBarOverflowAction(
                            id = "vault_export_archive",
                            label = "Export .safai-vault Backup",
                            icon = Icons.Rounded.FileDownload,
                            enabled = !isBusy,
                            onClick = { exportArchiveLauncher.launch("safai_vault_${System.currentTimeMillis()}.safai-vault") }
                        )
                    )
                }
            }
        },
        actions = {
            if (isUnlocked) {
                IconButton(
                    onClick = {
                        haptics.tap()
                        inspectingItem = null
                        viewModel.lock()
                    },
                    modifier = Modifier.size(48.dp).testTag("vault_lock_btn")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Lock Vault")
                }
            }
        },
        error = errorState,
        onRetryError = viewModel::clearError,
        onDismissError = viewModel::clearError,
        onOpenDiagnostics = onOpenDiagnostics,
        bottomBar = {
            if (isUnlocked && selectedIds.isNotEmpty() && !isDecoyMode) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(
                        topStart = GlassTokens.CardCornerRadius,
                        topEnd = GlassTokens.CardCornerRadius
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("vault_batch_bar")
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = "${selectedIds.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            TextButton(
                                onClick = viewModel::clearSelection,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text(stringResource(R.string.w22_clear_dc30b), maxLines = 1) }
                            if (selectedIds.size == 1 && workspace.folders.isNotEmpty()) {
                                val onlyId = selectedIds.first()
                                items.firstOrNull { it.id == onlyId }?.let { onlyItem ->
                                    OutlinedButton(
                                        onClick = { itemToMoveFolder = onlyItem },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("vault_batch_move_btn")
                                    ) { Text(stringResource(R.string.vault_move_btn), maxLines = 1) }
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.restoreSelected { onShowSnackbar(it) } },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("vault_batch_restore_btn")
                            ) { Text(stringResource(R.string.w22_restore_2bd33), maxLines = 1) }
                            Button(
                                onClick = { confirmBatchShred = true },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("vault_batch_shred_btn")
                            ) { Text(stringResource(R.string.w22_shred_3b634), maxLines = 1) }
                        }
                    }
                }
            }
        },
        modifier = modifier
            .pointerInput(isUnlocked) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        if (isUnlocked) lastInteractionMs = System.currentTimeMillis()
                    }
                }
            }
            .safaiKeyboardShortcuts(
                onSelectAll = {
                    if (isUnlocked && !isDecoyMode && filteredItems.isNotEmpty()) viewModel.selectAllVisible()
                },
                onDeleteSelection = {
                    if (isUnlocked && !isDecoyMode && selectedIds.isNotEmpty()) confirmBatchShred = true
                },
                onEscape = {
                    when {
                        inspectingItem != null -> inspectingItem = null
                        selectedIds.isNotEmpty() -> viewModel.clearSelection()
                    }
                },
                isTextInputActive = { pendingExportUri != null || pendingImportUri != null }
            )
    ) { contentModifier ->
        if (!isUnlocked) {
            if (disguiseActive) {
                DisguisedCalculatorKeypad(
                    modifier = contentModifier,
                    onSubmitCode = { code ->
                        if (viewModel.unlockWithPin(code, settings)) {
                            haptics.confirm()
                            true
                        } else false
                    },
                    onBiometricFallback = triggerBiometric
                )
            } else {
                VaultLockedView(
                    context = context,
                    diagnostics = appContainer.diagnosticsLogger,
                    authError = authError,
                    onUnlockClick = triggerBiometric,
                    onShowSnackbar = onShowSnackbar,
                    modifier = contentModifier
                )
            }
        } else {
            val galleryPane: @Composable (Modifier) -> Unit = { paneMod ->
                VaultGalleryPane(
                    items = items,
                    filteredItems = filteredItems,
                    filter = filter,
                    totalBytes = totalBytes,
                    isBusy = isBusy,
                    isDecoyMode = isDecoyMode,
                    disguiseActive = disguiseActive,
                    selectedIds = selectedIds,
                    pendingShareUris = pendingShareUris,
                    haptics = haptics,
                    onPickVisualMedia = {
                        visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    onPickDocuments = { documentPicker.launch(arrayOf("*/*")) },
                    onExportArchive = { exportArchiveLauncher.launch("safai_vault_${System.currentTimeMillis()}.safai-vault") },
                    showBackupBanner = showBackupBanner,
                    lastBackupAtMs = if (isDecoyMode) 0L else settings.lastVaultBackupAtMs,
                    hasNewItemsSinceBackup = !isDecoyMode && settings.hasNewVaultItemsSinceBackup,
                    onSnoozeBackupBanner = {
                        viewModel.snoozeBackupBanner()
                        onShowSnackbar(context.getString(R.string.vault_backup_snoozed_snack))
                    },
                    onDismissShareUris = onClearPendingShareUris,
                    onImportPendingShareUris = {
                        val uris = pendingShareUris
                        onClearPendingShareUris()
                        viewModel.importUris(uris) { onShowSnackbar(it) }
                    },
                    onSelectFilter = viewModel::setFilter,
                    onResetFilter = viewModel::resetFilter,
                    onFillSelectedRange = viewModel::fillSelectedRange,
                    onSelectAllVisible = viewModel::selectAllVisible,
                    onClearSelection = viewModel::clearSelection,
                    onSetItemSelected = viewModel::setItemSelected,
                    onSetIdsSelected = viewModel::setIdsSelected,
                    onToggleSelection = viewModel::toggleSelection,
                    onInspectItem = { inspectingItem = it },
                    onRestoreItem = { item -> viewModel.restoreItem(item) { onShowSnackbar(it) } },
                    onShredItem = { itemToShred = it },
                    loadThumb = { item -> viewModel.loadDecryptedBytes(item) },
                    searchQuery = searchQuery,
                    folders = if (isDecoyMode) emptyList() else workspace.folders,
                    selectedFolderId = selectedFolderId,
                    notes = filteredNotes,
                    totalNoteCount = if (isDecoyMode) 0 else workspace.notes.size,
                    onSearchQueryChange = viewModel::setSearchQuery,
                    onSelectFolder = viewModel::setSelectedFolder,
                    onNewFolderClick = { showCreateFolderDialog = true },
                    onNewNoteClick = {
                        editingNote = null
                        showNoteEditor = true
                    },
                    onOpenNote = { note ->
                        editingNote = note
                        showNoteEditor = true
                    },
                    onDeleteNote = { noteId ->
                        viewModel.deleteNote(noteId)
                        onShowSnackbar(context.getString(R.string.vault_note_deleted_snack))
                    },
                    onLongPressFolder = { folder -> folderToDelete = folder },
                    onMoveItemToFolder = { item -> itemToMoveFolder = item },
                    isGridView = settings.vaultGridView,
                    onToggleViewMode = { grid ->
                        scope.launch {
                            appContainer.settingsRepository.update { it.copy(vaultGridView = grid) }
                        }
                    },
                    modifier = paneMod
                )
            }

            TwoPaneSplitLayout(
                modifier = contentModifier,
                primaryWeight = 0.48f,
                secondaryWeight = 0.52f,
                primaryPane = { galleryPane(Modifier.fillMaxSize()) },
                secondaryPane = {
                    val active = inspectingItem ?: filteredItems.firstOrNull()
                    if (active == null) {
                        EmptyState(
                            icon = Icons.Rounded.VerifiedUser,
                            title = "Encrypted Vault Inspector",
                            message = "Select an encrypted file on the left to decrypt and preview it safely in memory.",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        VaultDetailInspectorPane(
                            item = active,
                            loadDecryptedBytes = { viewModel.loadDecryptedBytes(active) },
                            decryptTempFile = { viewModel.decryptPreviewFile(active) },
                            onOpenExternal = {
                                scope.launch {
                                    val tmp = viewModel.decryptPreviewFile(active)
                                    if (tmp != null) {
                                        val res = SafeFileActions.openFile(context, tmp, active.mime, appContainer.diagnosticsLogger)
                                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                                    } else {
                                        onShowSnackbar("Could not decrypt preview")
                                    }
                                }
                            },
                            onRestore = { viewModel.restoreItem(active) { onShowSnackbar(it) } },
                            onShred = { itemToShred = active }
                        )
                    }
                },
                compactContent = { galleryPane(Modifier.fillMaxSize()) }
            )
        }
    }

    if (!isWide) {
        inspectingItem?.let { item ->
        VaultMediaViewerDialog(
            item = item,
            loadDecryptedBytes = { viewModel.loadDecryptedBytes(item) },
            decryptTempFile = { viewModel.decryptPreviewFile(item) },
            onOpenExternal = {
                scope.launch {
                    val tmp = viewModel.decryptPreviewFile(item)
                    if (tmp != null) {
                        val res = SafeFileActions.openFile(context, tmp, item.mime, appContainer.diagnosticsLogger)
                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                    } else {
                        onShowSnackbar("Could not decrypt preview")
                    }
                }
            },
            onRestore = {
                inspectingItem = null
                viewModel.restoreItem(item) { onShowSnackbar(it) }
            },
            onShred = {
                inspectingItem = null
                itemToShred = item
            },
            onDismiss = { inspectingItem = null }
        )
        }
    }

    itemToShred?.let { item ->
        VaultSingleShredDialog(
            displayName = item.displayName,
            onConfirm = {
                itemToShred = null
                if (inspectingItem?.id == item.id) inspectingItem = null
                viewModel.shredItem(item) { onShowSnackbar(it) }
            },
            onDismiss = { itemToShred = null }
        )
    }

    if (confirmBatchShred && selectedIds.isNotEmpty()) {
        VaultBatchShredDialog(
            count = selectedIds.size,
            onConfirm = {
                confirmBatchShred = false
                viewModel.shredSelected { onShowSnackbar(it) }
            },
            onDismiss = { confirmBatchShred = false }
        )
    }

    pendingExportUri?.let { uri ->
        VaultPassphraseDialog(
            title = "Encrypt Vault Backup (${items.size} items)",
            subtitle = "Create a strong passphrase (min 4 chars). Without this passphrase, your encrypted .safai-vault bundle cannot be decrypted.",
            confirmLabel = "Export Encrypted",
            requireConfirmation = true,
            onConfirm = { pass ->
                pendingExportUri = null
                viewModel.exportVaultArchive(uri, pass) { onShowSnackbar(it) }
            },
            onDismiss = { pendingExportUri = null }
        )
    }

    pendingImportUri?.let { uri ->
        VaultPassphraseDialog(
            title = "Restore Vault Backup",
            subtitle = "Enter the backup passphrase used when exporting your .safai-vault or .sfvault archive. Existing duplicates are skipped safely.",
            confirmLabel = "Decrypt & Restore",
            requireConfirmation = false,
            onConfirm = { pass ->
                pendingImportUri = null
                viewModel.importVaultArchive(uri, pass) { onShowSnackbar(it) }
            },
            onDismiss = { pendingImportUri = null }
        )
    }

    if (showCreateFolderDialog) {
        CreateVaultFolderDialog(
            onConfirm = { name, colorHex ->
                showCreateFolderDialog = false
                viewModel.createFolder(name, colorHex)
                onShowSnackbar(context.getString(R.string.vault_folder_created_snack, name))
            },
            onDismiss = { showCreateFolderDialog = false }
        )
    }

    folderToDelete?.let { folder ->
        com.example.ui.components.GlassDialog(
            onDismissRequest = { folderToDelete = null },
            title = stringResource(R.string.vault_delete_folder_title, folder.name),
            text = { Text(stringResource(R.string.vault_delete_folder_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteFolder(folder.id)
                        folderToDelete = null
                        onShowSnackbar(context.getString(R.string.vault_folder_deleted_snack, folder.name))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_delete), maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { folderToDelete = null },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), maxLines = 1)
                }
            }
        )
    }

    if (showNoteEditor) {
        VaultNoteEditorDialog(
            initialNote = editingNote,
            folders = workspace.folders,
            defaultFolderId = selectedFolderId?.takeIf { it != PrivateVaultViewModel.NOTES_ONLY_FILTER_ID },
            onSave = { noteId, title, body, folderId ->
                showNoteEditor = false
                editingNote = null
                viewModel.saveNote(noteId, title, body, folderId)
                onShowSnackbar(context.getString(R.string.vault_note_saved_snack))
            },
            onDelete = { noteId ->
                showNoteEditor = false
                editingNote = null
                viewModel.deleteNote(noteId)
                onShowSnackbar(context.getString(R.string.vault_note_deleted_snack))
            },
            onDismiss = {
                showNoteEditor = false
                editingNote = null
            }
        )
    }

    itemToMoveFolder?.let { item ->
        AssignVaultFolderDialog(
            itemName = item.displayName,
            folders = workspace.folders,
            currentFolderId = workspace.itemFolderMap[item.id],
            onAssign = { targetFolderId ->
                itemToMoveFolder = null
                viewModel.assignItemToFolder(item.id, targetFolderId)
                viewModel.clearSelection()
                onShowSnackbar(context.getString(R.string.vault_item_moved_snack))
            },
            onDismiss = { itemToMoveFolder = null }
        )
    }
}
