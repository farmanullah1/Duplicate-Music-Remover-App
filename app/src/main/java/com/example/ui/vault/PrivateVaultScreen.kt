package com.example.ui.vault

import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.data.db.VaultItemEntity
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.domain.model.MediaCategory
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun PrivateVaultScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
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

    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val filteredItems by viewModel.filteredItems.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val totalBytes by viewModel.totalBytes.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()

    var inspectingItem by remember { mutableStateOf<VaultItemEntity?>(null) }
    var itemToShred by remember { mutableStateOf<VaultItemEntity?>(null) }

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

    SafaiScreenScaffold(
        title = stringResource(R.string.vault_title),
        subtitle = if (isUnlocked) "${items.size} encrypted items · ${Formatters.formatBytes(totalBytes)}" else "Locked",
        onNavigateBack = onNavigateBack,
        actions = {
            if (isUnlocked) {
                IconButton(
                    onClick = {
                        haptics.tap()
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
        modifier = modifier
    ) { contentModifier ->
        if (!isUnlocked) {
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
                    modifier = Modifier.fillMaxWidth().testTag("vault_unlock_btn")
                )
            }
        } else {
            Column(
                modifier = contentModifier.padding(horizontal = Spacing.md),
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
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        contentPadding = PaddingValues(bottom = Spacing.lg)
                    ) {
                        items(filteredItems, key = { it.id }) { item ->
                            VaultItemRow(
                                item = item,
                                loadThumb = { viewModel.loadDecryptedBytes(item) },
                                onInspect = { inspectingItem = item },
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

    if (inspectingItem != null) {
        val item = inspectingItem!!
        var imageBytes by remember(item.id) { mutableStateOf<ByteArray?>(null) }
        LaunchedEffect(item.id) {
            if (item.category == MediaCategory.IMAGE.name) {
                imageBytes = viewModel.loadDecryptedBytes(item)
            }
        }
        AlertDialog(
            onDismissRequest = { inspectingItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(item.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    val bmp = remember(imageBytes) {
                        imageBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = item.displayName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Text(
                            text = "Encrypted ${item.category.lowercase()} file (${Formatters.formatBytes(item.sizeBytes)}). Open securely or restore to storage.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val tmp = viewModel.decryptPreviewFile(item)
                        if (tmp != null) {
                            val res = com.example.core.SafeFileActions.openFile(context, tmp, item.mime, appContainer.diagnosticsLogger)
                            if (!res.success && res.message != null) onShowSnackbar(res.message)
                        } else {
                            onShowSnackbar("Could not decrypt preview")
                        }
                    }
                }) {
                    Text("Open Preview")
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectingItem = null }) { Text("Close") }
            }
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
}

@Composable
private fun VaultItemRow(
    item: VaultItemEntity,
    loadThumb: suspend () -> ByteArray?,
    onInspect: () -> Unit,
    onRestore: () -> Unit,
    onShred: () -> Unit
) {
    var thumbBytes by remember(item.id) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(item.id) {
        if (item.category == MediaCategory.IMAGE.name && item.sizeBytes < 15L * 1024L * 1024L) {
            thumbBytes = loadThumb()
        }
    }

    SafaiCard(tonal = true, onClick = onInspect) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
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
