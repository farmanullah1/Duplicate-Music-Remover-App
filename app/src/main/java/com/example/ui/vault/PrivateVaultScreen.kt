package com.example.ui.vault

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.data.db.VaultItemEntity
import com.example.data.settings.AppSettings
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaCategory
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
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
                diagnostics = c.diagnosticsLogger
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
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val rawTotalBytes by viewModel.totalBytes.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    val items = if (isDecoyMode) emptyList() else rawItems
    val filteredItems = if (isDecoyMode) emptyList() else rawFilteredItems
    val totalBytes = if (isDecoyMode) 0L else rawTotalBytes

    var inspectingItem by remember { mutableStateOf<VaultItemEntity?>(null) }
    var itemToShred by remember { mutableStateOf<VaultItemEntity?>(null) }
    var confirmBatchShred by remember { mutableStateOf(false) }
    var pendingExportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }

    val disguiseActive = settings.vaultDisguiseEnabled && !settings.vaultPinHash.isNullOrBlank()

    // Auto-lock vault when leaving foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                inspectingItem = null
                viewModel.lock()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.lock()
        }
    }

    val visualPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importUris(uris) { onShowSnackbar(it) }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importUris(uris) { onShowSnackbar(it) }
        }
    }

    val exportArchiveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) pendingExportUri = uri
    }

    val importArchiveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingImportUri = uri
    }

    val launchBiometricPrompt: () -> Unit = {
        val activity = context as? FragmentActivity
        if (activity == null) {
            viewModel.setAuthError("Biometric host activity unavailable")
        } else {
            val bm = BiometricManager.from(context)
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            val status = bm.canAuthenticate(authenticators)
            when (status) {
                BiometricManager.BIOMETRIC_SUCCESS -> {
                    val executor = ContextCompat.getMainExecutor(context)
                    val prompt = BiometricPrompt(
                        activity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                haptics.confirm()
                                viewModel.unlock()
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                                ) {
                                    viewModel.setAuthError(errString.toString())
                                }
                            }
                        }
                    )
                    val promptInfo = BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Unlock Private Vault")
                        .setSubtitle("Verify identity to decrypt private media")
                        .setAllowedAuthenticators(authenticators)
                        .build()
                    prompt.authenticate(promptInfo)
                }
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                    viewModel.setAuthError("Set up a device screen lock or fingerprint in Android Security Settings to unlock the Private Vault.")
                }
                else -> {
                    viewModel.setAuthError("Biometric or device credential security is not available on this device.")
                }
            }
        }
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
        actions = {
            if (isUnlocked) {
                if (!isDecoyMode) {
                    IconButton(
                        onClick = { importArchiveLauncher.launch(arrayOf("*/*")) },
                        enabled = !isBusy,
                        modifier = Modifier.size(48.dp).testTag("vault_import_archive_btn")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import .safai-vault backup")
                    }
                    if (items.isNotEmpty()) {
                        IconButton(
                            onClick = { exportArchiveLauncher.launch("safai_vault_${System.currentTimeMillis()}.safai-vault") },
                            enabled = !isBusy,
                            modifier = Modifier.size(48.dp).testTag("vault_export_archive_btn")
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "Export .safai-vault backup")
                        }
                    }
                }
                IconButton(
                    onClick = {
                        haptics.tap()
                        inspectingItem = null
                        viewModel.lock()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("vault_lock_btn")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Lock Vault")
                }
            }
        },
        error = errorState,
        onRetryError = { viewModel.clearError() },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        bottomBar = {
            if (isUnlocked && selectedIds.isNotEmpty() && !isDecoyMode) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    modifier = Modifier.fillMaxWidth().testTag("vault_batch_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = "${selectedIds.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearSelection() }) {
                            Text("Clear")
                        }
                        OutlinedButton(
                            onClick = { viewModel.restoreSelected { onShowSnackbar(it) } },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("vault_batch_restore_btn")
                        ) {
                            Text("Restore")
                        }
                        Button(
                            onClick = { confirmBatchShred = true },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.testTag("vault_batch_shred_btn")
                        ) {
                            Text("Shred")
                        }
                    }
                }
            }
        },
        modifier = modifier.safaiKeyboardShortcuts(
            onSelectAll = {
                if (isUnlocked && !isDecoyMode && filteredItems.isNotEmpty()) {
                    viewModel.selectAllVisible()
                }
            },
            onDeleteSelection = {
                if (isUnlocked && !isDecoyMode && selectedIds.isNotEmpty()) {
                    confirmBatchShred = true
                }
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
                        } else {
                            false
                        }
                    },
                    onBiometricFallback = launchBiometricPrompt
                )
            } else {
                Column(
                    modifier = contentModifier.padding(Spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        modifier = Modifier.size(168.dp),
                        shape = RoundedCornerShape(32.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_vault_shield),
                            contentDescription = stringResource(R.string.vault_locked_title),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    SafetyBadgeChip(
                        text = "AES-256-GCM Hardware Keystore",
                        icon = Icons.Rounded.VerifiedUser,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        text = stringResource(R.string.vault_locked_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = stringResource(R.string.vault_locked_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = 340.dp)
                    )
                    if (authError != null) {
                        Spacer(Modifier.height(Spacing.sm))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = authError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                TextButton(
                                    onClick = {
                                        val res = com.example.core.SafeFileActions.openSystemIntent(
                                            context = context,
                                            primaryIntent = Intent(Settings.ACTION_SECURITY_SETTINGS),
                                            diagnostics = appContainer.diagnosticsLogger,
                                            errorMessage = "Could not open device security settings"
                                        )
                                        if (!res.success && res.message != null) onShowSnackbar(res.message)
                                    }
                                ) {
                                    Text("Open Security Settings")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    PrimaryButton(
                        text = stringResource(R.string.vault_unlock_btn),
                        icon = Icons.Rounded.Fingerprint,
                        onClick = launchBiometricPrompt,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp).testTag("vault_unlock_btn")
                    )
                }
            }
        } else {
            @Composable
            fun VaultGalleryPane(paneModifier: Modifier) {
                Column(
                    modifier = paneModifier.padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Spacer(Modifier.height(Spacing.xxs))
                    SafaiCard(tonal = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Encrypted Storage",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${items.size} items · ${Formatters.formatBytes(totalBytes)}",
                                    style = MonoMetricStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            SafetyBadgeChip(text = "Unlocked", icon = Icons.Rounded.LockOpen, tint = Success)
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Button(
                                onClick = {
                                    visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                },
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).testTag("vault_add_media_btn")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Photos/Videos")
                            }
                            OutlinedButton(
                                onClick = {
                                    documentPicker.launch(arrayOf("*/*"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).testTag("vault_add_docs_btn")
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Files/Docs")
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
                                        text = "Encrypt shared files immediately with Hardware Keystore.",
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
                                    onClick = onClearPendingShareUris,
                                    enabled = !isBusy
                                ) {
                                    Text("Dismiss")
                                }
                                Spacer(Modifier.width(Spacing.xs))
                                Button(
                                    onClick = {
                                        val uris = pendingShareUris
                                        onClearPendingShareUris()
                                        viewModel.importUris(uris) { onShowSnackbar(it) }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("vault_share_confirm_btn")
                                ) {
                                    Text("Encrypt & Lock")
                                }
                            }
                        }
                    }

                    if (isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (items.isNotEmpty()) {
                        val options = remember(items) {
                            listOf(
                                QuickFilterOption(VaultCategoryFilter.ALL, VaultCategoryFilter.ALL.label, items.size),
                                QuickFilterOption(VaultCategoryFilter.PHOTOS, VaultCategoryFilter.PHOTOS.label, items.count { it.mime?.startsWith("image/") == true }),
                                QuickFilterOption(VaultCategoryFilter.VIDEOS, VaultCategoryFilter.VIDEOS.label, items.count { it.mime?.startsWith("video/") == true }),
                                QuickFilterOption(VaultCategoryFilter.DOCS, VaultCategoryFilter.DOCS.label, items.count { it.mime?.startsWith("image/") != true && it.mime?.startsWith("video/") != true })
                            )
                        }
                        UnifiedFilterBar(
                            options = options,
                            selectedId = filter,
                            onSelect = { viewModel.setFilter(it) },
                            showReset = filter != VaultCategoryFilter.ALL,
                            onReset = { viewModel.resetFilter() }
                        )
                    }

                    if (items.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.Shield,
                            title = "Your Private Vault is Empty",
                            message = "Add sensitive photos, videos, or documents above. Files are encrypted locally with Android Keystore.",
                            illustrationRes = R.drawable.img_vault_shield,
                            modifier = Modifier.weight(1f)
                        )
                    } else if (filteredItems.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.FilterListOff,
                            title = "No Items Match Filter",
                            message = "Switch category or tap Reset to see all encrypted files.",
                            actionLabel = "Reset Filter",
                            onAction = { viewModel.resetFilter() },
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
                                    add(null) // stickyHeader slot
                                    folderItems.forEach { add(it.id.toString()) }
                                }
                            }
                        }
                        val vaultListState = rememberLazyListState()

                        if (selectedIds.isNotEmpty() && !isDecoyMode) {
                            RangeSelectionBar(
                                selectedCount = selectedIds.size,
                                onSelectRange = if (selectedIds.size >= 2) {
                                    { viewModel.fillSelectedRange(flatOrderedIds) }
                                } else null,
                                onSelectAll = { viewModel.selectAllVisible() },
                                onClear = { viewModel.clearSelection() }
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
                                    onSetSelected = { key, sel ->
                                        key.toLongOrNull()?.let { viewModel.setItemSelected(it, sel) }
                                    },
                                    onTick = { haptics.tap() }
                                ),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                            contentPadding = PaddingValues(bottom = Spacing.lg)
                        ) {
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
                                                viewModel.setIdsSelected(folderIds, selectAllInFolder)
                                            }
                                        } else null
                                    )
                                }
                                items(folderItems, key = { it.id }) { item ->
                                    val isChecked = item.id in selectedIds
                                    VaultItemRow(
                                        item = item,
                                        isSelected = isChecked,
                                        selectionActive = selectedIds.isNotEmpty(),
                                        loadThumb = { viewModel.loadDecryptedBytes(item) },
                                        onInspect = {
                                            if (selectedIds.isNotEmpty()) {
                                                viewModel.toggleSelection(item.id)
                                            } else {
                                                inspectingItem = item
                                            }
                                        },
                                        onToggleSelect = { viewModel.toggleSelection(item.id) },
                                        onRestore = {
                                            viewModel.restoreItem(item) { onShowSnackbar(it) }
                                        },
                                        onShred = { itemToShred = item }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            TwoPaneSplitLayout(
                modifier = contentModifier,
                primaryWeight = 0.48f,
                secondaryWeight = 0.52f,
                primaryPane = {
                    VaultGalleryPane(Modifier.fillMaxSize())
                },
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
                                        val res = com.example.core.SafeFileActions.openFile(context, tmp, active.mime, appContainer.diagnosticsLogger)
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
                compactContent = {
                    VaultGalleryPane(Modifier.fillMaxSize())
                }
            )
        }
    }

    if (!isWide && inspectingItem != null) {
        val item = inspectingItem!!
        VaultMediaViewerDialog(
            item = item,
            loadDecryptedBytes = { viewModel.loadDecryptedBytes(item) },
            decryptTempFile = { viewModel.decryptPreviewFile(item) },
            onOpenExternal = {
                scope.launch {
                    val tmp = viewModel.decryptPreviewFile(item)
                    if (tmp != null) {
                        val res = com.example.core.SafeFileActions.openFile(context, tmp, item.mime, appContainer.diagnosticsLogger)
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

    if (itemToShred != null) {
        val item = itemToShred!!
        AlertDialog(
            onDismissRequest = { itemToShred = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Danger) },
            title = { Text("Shred Encrypted File?") },
            text = { Text("This permanently erases '${item.displayName}' from Private Vault without moving it to Recycle Bin.") },
            confirmButton = {
                Button(
                    onClick = {
                        itemToShred = null
                        if (inspectingItem?.id == item.id) inspectingItem = null
                        viewModel.shredItem(item) { onShowSnackbar(it) }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Shred")
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToShred = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmBatchShred && selectedIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { confirmBatchShred = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Danger) },
            title = { Text("Shred ${selectedIds.size} Encrypted Files?") },
            text = { Text("This permanently erases the selected files from Private Vault without moving them to Recycle Bin.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmBatchShred = false
                        viewModel.shredSelected { onShowSnackbar(it) }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Shred All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmBatchShred = false }) { Text("Cancel") }
            }
        )
    }

    if (pendingExportUri != null) {
        val uri = pendingExportUri!!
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

    if (pendingImportUri != null) {
        val uri = pendingImportUri!!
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DisguisedCalculatorKeypad(
    modifier: Modifier = Modifier,
    onSubmitCode: (String) -> Boolean,
    onBiometricFallback: () -> Unit
) {
    var display by remember { mutableStateOf("0") }
    var rawDigits by remember { mutableStateOf("") }

    fun appendToken(token: String) {
        if (token.all { it.isDigit() }) {
            rawDigits = (rawDigits + token).takeLast(12)
        } else if (token in listOf("+", "-", "×", "÷")) {
            rawDigits = ""
        }
        display = if (display == "0" && token.all { it.isDigit() }) token else (display + token).take(20)
    }

    fun evaluateDisplay(expr: String): String {
        val cleaned = expr.replace('×', '*').replace('÷', '/')
        val ops = listOf('+', '-', '*', '/')
        val opIdx = cleaned.indexOfFirst { it in ops && cleaned.indexOf(it) > 0 }
        if (opIdx <= 0) return expr
        val op = cleaned[opIdx]
        val left = cleaned.substring(0, opIdx).toDoubleOrNull() ?: return expr
        val right = cleaned.substring(opIdx + 1).toDoubleOrNull() ?: return expr
        val res = when (op) {
            '+' -> left + right
            '-' -> left - right
            '*' -> left * right
            '/' -> if (right == 0.0) Double.NaN else left / right
            else -> return expr
        }
        if (res.isNaN() || res.isInfinite()) return "Error"
        return if (res % 1.0 == 0.0) res.toLong().toString() else "%.4f".format(res).trimEnd('0').trimEnd('.')
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(Spacing.md),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Standard",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onBiometricFallback,
                    modifier = Modifier.size(48.dp).testTag("calc_biometric_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = "Biometric unlock",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SafaiCard(tonal = true) {
                Text(
                    text = display,
                    style = MonoMetricStyle.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm)
                )
            }

            val rows = listOf(
                listOf("C", "⌫", "÷", "×"),
                listOf("7", "8", "9", "-"),
                listOf("4", "5", "6", "+"),
                listOf("1", "2", "3", "=")
            )

            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    row.forEach { key ->
                        val isPrimary = key == "="
                        val isOp = key in listOf("÷", "×", "-", "+", "C", "⌫")
                        if (isPrimary) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 60.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .combinedClickable(
                                        onClick = {
                                            val candidate = if (rawDigits.isNotEmpty()) rawDigits else display
                                            val unlocked = onSubmitCode(candidate)
                                            if (!unlocked) {
                                                display = evaluateDisplay(display)
                                                rawDigits = ""
                                            }
                                        },
                                        onLongClick = { onBiometricFallback() }
                                    )
                                    .testTag("calc_key_=")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("=", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    when (key) {
                                        "C" -> {
                                            display = "0"
                                            rawDigits = ""
                                        }
                                        "⌫" -> {
                                            rawDigits = rawDigits.dropLast(1)
                                            display = if (display.length <= 1) "0" else display.dropLast(1)
                                        }
                                        else -> appendToken(key)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = if (isOp) {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 60.dp)
                                    .testTag("calc_key_$key")
                            ) {
                                if (key == "⌫") {
                                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace")
                                } else {
                                    Text(key, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { appendToken("0") },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("calc_key_0")
            ) {
                Text("0", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun VaultPassphraseDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    requireConfirmation: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            VaultPassphraseFormContent(
                subtitle = subtitle,
                confirmLabel = confirmLabel,
                requireConfirmation = requireConfirmation,
                onConfirm = onConfirm,
                onDismiss = onDismiss
            )
        },
        confirmButton = {},
        dismissButton = {}
    )
}

@Composable
internal fun VaultPassphraseFormContent(
    subtitle: String,
    confirmLabel: String,
    requireConfirmation: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }

    val strength = remember(passphrase) {
        val hasMixed = passphrase.any { it.isDigit() } && passphrase.any { it.isLetter() }
        when {
            passphrase.length >= 10 && hasMixed -> 1.0f to "Strong"
            passphrase.length >= 6 -> 0.65f to "Fair"
            passphrase.isNotEmpty() -> 0.3f to "Weak"
            else -> 0f to ""
        }
    }
    val mismatch = requireConfirmation && confirmPassphrase.isNotEmpty() && passphrase != confirmPassphrase
    val valid = passphrase.length >= 4 && (!requireConfirmation || passphrase == confirmPassphrase)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = passphrase,
            onValueChange = { passphrase = it },
            label = { Text("Passphrase") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("vault_passphrase_input")
        )
        if (requireConfirmation && passphrase.isNotEmpty()) {
            val barColor = when {
                strength.first >= 0.9f -> Success
                strength.first >= 0.6f -> Warning
                else -> Danger
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                LinearProgressIndicator(
                    progress = { strength.first },
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    text = strength.second,
                    style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = barColor
                )
            }
        }
        if (requireConfirmation) {
            OutlinedTextField(
                value = confirmPassphrase,
                onValueChange = { confirmPassphrase = it },
                label = { Text("Confirm Passphrase") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                isError = mismatch,
                supportingText = if (mismatch) {
                    { Text("Passphrases do not match") }
                } else null,
                modifier = Modifier.fillMaxWidth().testTag("vault_passphrase_confirm_input")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Spacer(Modifier.width(Spacing.xs))
            Button(
                onClick = { onConfirm(passphrase) },
                enabled = valid,
                modifier = Modifier.testTag("vault_passphrase_confirm_btn")
            ) {
                Text(confirmLabel)
            }
        }
    }
}

@Composable
private fun VaultDetailInspectorPane(
    item: VaultItemEntity,
    loadDecryptedBytes: suspend () -> ByteArray?,
    decryptTempFile: suspend () -> File?,
    onOpenExternal: () -> Unit,
    onRestore: () -> Unit,
    onShred: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        SafaiCard {
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.category} · ${Formatters.formatBytes(item.sizeBytes)} · Added ${Formatters.formatDate(item.addedAt)}",
                style = MonoMetricStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.sm))
            VaultMediaViewerContent(
                item = item,
                loadDecryptedBytes = loadDecryptedBytes,
                decryptTempFile = decryptTempFile,
                onOpenExternal = onOpenExternal,
                onRestore = onRestore,
                onShred = onShred
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultItemRow(
    item: VaultItemEntity,
    isSelected: Boolean,
    selectionActive: Boolean,
    loadThumb: suspend () -> ByteArray?,
    onInspect: () -> Unit,
    onToggleSelect: () -> Unit,
    onRestore: () -> Unit,
    onShred: () -> Unit
) {
    var thumbBytes by remember(item.id) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(item.id) {
        if (item.category == MediaCategory.IMAGE.name && item.sizeBytes < 15L * 1024L * 1024L) {
            thumbBytes = loadThumb()
        }
    }

    SafaiCard(
        tonal = !isSelected,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onInspect,
                onLongClick = onToggleSelect
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (selectionActive || isSelected) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier.testTag("vault_select_${item.id}")
                )
            }
            val bmp = remember(thumbBytes) {
                thumbBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
            }
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = item.displayName,
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                IconBadge(
                    icon = when (item.category) {
                        MediaCategory.VIDEO.name -> Icons.Rounded.Videocam
                        MediaCategory.AUDIO.name -> Icons.Rounded.MusicNote
                        else -> Icons.Rounded.Lock
                    },
                    tint = MaterialTheme.colorScheme.primary,
                    size = 52.dp
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Formatters.formatBytes(item.sizeBytes)} · ${Formatters.formatDate(item.addedAt)}",
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onRestore, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Restore, contentDescription = "Restore out of Vault", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onShred, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = "Shred permanently", tint = Danger)
            }
        }
    }
}
