package com.example.ui.vault

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import com.example.data.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.db.VaultItemEntity
import com.example.domain.model.MediaCategory
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassProgressIndicator
import com.example.ui.components.IconBadge
import com.example.ui.components.SafaiCard
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import java.io.File

@Composable
internal fun VaultPassphraseDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    requireConfirmation: Boolean = false,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = title,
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
        modifier = modifier
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = passphrase,
            onValueChange = { passphrase = it },
            label = { Text(stringResource(R.string.w22_passphrase_7d9a6)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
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
                GlassProgressIndicator(
                    progress = strength.first,
                    modifier = Modifier.weight(1f),
                    height = 6.dp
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
                label = { Text(stringResource(R.string.w22_confirm_passphrase_5a043)) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                isError = mismatch,
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                supportingText = if (mismatch) {
                    { Text(stringResource(R.string.w22_passphrases_do_not_match_aa0ba)) }
                } else null,
                modifier = Modifier.fillMaxWidth().testTag("vault_passphrase_confirm_input")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.w22_cancel_ea478)) }
            Spacer(Modifier.width(Spacing.xs))
            Button(
                onClick = { onConfirm(passphrase) },
                enabled = valid,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp).testTag("vault_passphrase_confirm_btn")
            ) {
                Text(confirmLabel, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun VaultDetailInspectorPane(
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
            .verticalScroll(rememberScrollState())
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
internal fun VaultItemRow(
    item: VaultItemEntity,
    isSelected: Boolean,
    selectionActive: Boolean,
    loadThumb: suspend () -> ByteArray?,
    onInspect: () -> Unit,
    onToggleSelect: () -> Unit,
    onRestore: () -> Unit,
    onShred: () -> Unit
) {
    val density = LocalDensity.current
    val thumbPx = remember(density.density) { with(density) { 52.dp.roundToPx().coerceAtLeast(64) } }
    var bmp by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.id, thumbPx) {
        if (item.category == MediaCategory.IMAGE.name && item.sizeBytes < 15L * 1024L * 1024L) {
            val raw = loadThumb() ?: return@LaunchedEffect
            bmp = try {
                withContext(Dispatchers.Default) {
                    VaultRepository.decodeDownsampledBitmap(raw, maxWidth = thumbPx, maxHeight = thumbPx)?.asImageBitmap()
                }
            } finally {
                raw.fill(0)
            }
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
            val decodedThumb = bmp
            if (decodedThumb != null) {
                Image(
                    bitmap = decodedThumb,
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

@Composable
internal fun VaultSingleShredDialog(
    displayName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.DeleteForever,
        title = "Shred Encrypted File?",
        text = { Text("This permanently erases '$displayName' from Private Vault without moving it to Recycle Bin.") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.w22_shred_3b634), maxLines = 1) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.w22_cancel_ea478)) }
        }
    )
}

@Composable
internal fun VaultBatchShredDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.DeleteForever,
        title = "Shred $count Encrypted Files?",
        text = { Text(stringResource(R.string.w22_this_permanently_erases_the_d81e7)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.w22_shred_all_ecd26), maxLines = 1) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(stringResource(R.string.w22_cancel_ea478)) }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VaultItemGridTile(
    item: VaultItemEntity,
    isSelected: Boolean,
    loadThumb: suspend () -> ByteArray?,
    onInspect: () -> Unit,
    onToggleSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val thumbPx = remember(density.density) { with(density) { 128.dp.roundToPx().coerceAtLeast(160) } }
    var bmp by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.id, thumbPx) {
        if (item.category == MediaCategory.IMAGE.name && item.sizeBytes < 15L * 1024L * 1024L) {
            val raw = loadThumb() ?: return@LaunchedEffect
            bmp = try {
                withContext(Dispatchers.Default) {
                    VaultRepository.decodeDownsampledBitmap(raw, maxWidth = thumbPx, maxHeight = thumbPx)?.asImageBitmap()
                }
            } finally {
                raw.fill(0)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onInspect,
                onLongClick = onToggleSelect
            )
            .testTag("vault_grid_tile_${item.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val decoded = bmp
            if (decoded != null) {
                Image(
                    bitmap = decoded,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    IconBadge(
                        icon = when (item.category) {
                            MediaCategory.VIDEO.name -> Icons.Rounded.Videocam
                            MediaCategory.AUDIO.name -> Icons.Rounded.MusicNote
                            else -> Icons.Rounded.Lock
                        },
                        tint = MaterialTheme.colorScheme.primary,
                        size = 44.dp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = androidx.compose.ui.graphics.Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                )
            }
        }
    }
}

