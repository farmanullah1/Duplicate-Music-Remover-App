package com.example.ui.vault

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.core.Formatters
import com.example.data.db.VaultItemEntity
import com.example.data.vault.VaultRepository
import com.example.domain.model.MediaCategory
import com.example.ui.components.SafaiCard
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

private enum class VaultViewerKind {
    IMAGE,
    VIDEO,
    AUDIO,
    PDF,
    TEXT,
    BINARY
}

private fun classifyVaultItem(item: VaultItemEntity): VaultViewerKind {
    val ext = item.displayName.substringAfterLast('.', "").lowercase()
    val mime = item.mime.orEmpty().lowercase()
    return when {
        item.category == MediaCategory.IMAGE.name || mime.startsWith("image/") -> VaultViewerKind.IMAGE
        item.category == MediaCategory.VIDEO.name || mime.startsWith("video/") -> VaultViewerKind.VIDEO
        item.category == MediaCategory.AUDIO.name || mime.startsWith("audio/") -> VaultViewerKind.AUDIO
        mime == "application/pdf" || ext == "pdf" -> VaultViewerKind.PDF
        mime.startsWith("text/") || ext in setOf("txt", "md", "csv", "json", "xml", "log", "ini", "yaml", "yml") ->
            VaultViewerKind.TEXT
        else -> VaultViewerKind.BINARY
    }
}

@UnstableApi
private class VaultMemoryDataSource(
    private val data: ByteArray
) : BaseDataSource(/* isNetwork = */ false) {
    private var uri: Uri? = null
    private var readPosition = 0
    private var bytesRemaining = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val pos = dataSpec.position.toInt().coerceIn(0, data.size)
        readPosition = pos
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            min(dataSpec.length.toInt(), data.size - pos)
        } else {
            data.size - pos
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0) return C.RESULT_END_OF_INPUT
        val readCount = min(length, bytesRemaining)
        System.arraycopy(data, readPosition, buffer, offset, readCount)
        readPosition += readCount
        bytesRemaining -= readCount
        bytesTransferred(readCount)
        return readCount
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}

@Composable
fun VaultMediaViewerDialog(
    item: VaultItemEntity,
    loadDecryptedBytes: suspend () -> ByteArray?,
    decryptTempFile: suspend () -> File?,
    onOpenExternal: () -> Unit,
    onRestore: () -> Unit,
    onShred: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
                .testTag("vault_media_viewer_dialog"),
            shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Zero-Leak Viewer · ${Formatters.formatBytes(item.sizeBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp).testTag("vault_viewer_close_btn")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close viewer")
                    }
                }

                VaultMediaViewerContent(
                    item = item,
                    loadDecryptedBytes = loadDecryptedBytes,
                    decryptTempFile = decryptTempFile,
                    onOpenExternal = onOpenExternal,
                    onRestore = onRestore,
                    onShred = onShred,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultMediaViewerContent(
    item: VaultItemEntity,
    loadDecryptedBytes: suspend () -> ByteArray?,
    decryptTempFile: suspend () -> File?,
    onOpenExternal: () -> Unit,
    onRestore: () -> Unit,
    onShred: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kind = remember(item.id) { classifyVaultItem(item) }
    var isLoading by remember(item.id) { mutableStateOf(true) }
    var errorMessage by remember(item.id) { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        when (kind) {
            VaultViewerKind.IMAGE -> {
                var bmp by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
                var zoom by remember(item.id) { mutableFloatStateOf(1f) }
                val tooLargeMsg = stringResource(R.string.vault_viewer_image_too_large)
                val decryptFailedMsg = stringResource(R.string.vault_viewer_image_decrypt_failed)
                LaunchedEffect(item.id) {
                    isLoading = true
                    errorMessage = null
                    bmp = null
                    if (item.sizeBytes > VaultRepository.DEFAULT_MAX_IN_MEMORY_BYTES) {
                        errorMessage = tooLargeMsg
                        isLoading = false
                        return@LaunchedEffect
                    }
                    val raw = loadDecryptedBytes()
                    if (raw == null) {
                        errorMessage = decryptFailedMsg
                        isLoading = false
                        return@LaunchedEffect
                    }
                    bmp = try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            VaultRepository.decodeDownsampledBitmap(raw, maxWidth = 1600, maxHeight = 1600)?.asImageBitmap()
                        }
                    } finally {
                        raw.fill(0)
                    }
                    isLoading = false
                }
                val loadedBmp = bmp
                when {
                    isLoading -> ViewerLoadingBox("Decrypting image in RAM…")
                    loadedBmp != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 380.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black.copy(alpha = 0.85f))
                                .pointerInput(item.id) {
                                    detectTapGestures(
                                        onDoubleTap = { zoom = if (zoom > 1.2f) 1f else 2f }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = loadedBmp,
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(scaleX = zoom, scaleY = zoom)
                            )
                        }
                        Text(
                            text = if (zoom > 1.1f) "Double-tap to reset zoom" else "Decrypted strictly in RAM · Double-tap to zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> ViewerErrorCard(errorMessage ?: "Image format unsupported")
                }
            }

            VaultViewerKind.VIDEO, VaultViewerKind.AUDIO -> {
                val context = LocalContext.current
                var decryptedBytes by remember(item.id) { mutableStateOf<ByteArray?>(null) }
                var tempMediaFile by remember(item.id) { mutableStateOf<File?>(null) }

                LaunchedEffect(item.id) {
                    isLoading = true
                    errorMessage = null
                    if (item.sizeBytes <= 24L * 1024L * 1024L) {
                        decryptedBytes = loadDecryptedBytes()
                        if (decryptedBytes == null) errorMessage = "Unable to decrypt media"
                    } else {
                        tempMediaFile = decryptTempFile()
                        if (tempMediaFile == null) errorMessage = "Unable to decrypt media"
                    }
                    isLoading = false
                }

                DisposableEffect(item.id) {
                    onDispose {
                        decryptedBytes?.fill(0)
                        runCatching { tempMediaFile?.delete() }
                    }
                }

                when {
                    isLoading -> ViewerLoadingBox("Decrypting ${kind.name.lowercase()} stream…")
                    decryptedBytes != null || tempMediaFile != null -> {
                        val player = remember(item.id, decryptedBytes, tempMediaFile) {
                            val bytes = decryptedBytes
                            val file = tempMediaFile
                            runCatching {
                                if (bytes != null) {
                                    val dataSourceFactory = DataSource.Factory { VaultMemoryDataSource(bytes) }
                                    val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                                        .createMediaSource(MediaItem.fromUri(Uri.parse("vault://${item.id}")))
                                    ExoPlayer.Builder(context).build().apply {
                                        setMediaSource(mediaSource)
                                        prepare()
                                        playWhenReady = true
                                    }
                                } else if (file != null) {
                                    ExoPlayer.Builder(context).build().apply {
                                        setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                                        prepare()
                                        playWhenReady = true
                                    }
                                } else {
                                    null
                                }
                            }.getOrNull()
                        }

                        DisposableEffect(player) {
                            onDispose { runCatching { player?.release() } }
                        }

                        if (player == null) {
                            ViewerErrorCard("Unable to initialize encrypted media player")
                        } else if (kind == VaultViewerKind.VIDEO) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        this.player = player
                                        useController = true
                                        layoutParams = FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    }
                                },
                                update = { view -> view.player = player },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black)
                            )
                        } else {
                            SafaiCard(tonal = true) {
                                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Audiotrack,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Column {
                                            Text(stringResource(R.string.w22_private_audio_playback_97501), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(stringResource(R.string.w22_decrypted_in_sandboxed_playe_ed6a2), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    AndroidView(
                                        factory = { ctx ->
                                            PlayerView(ctx).apply {
                                                this.player = player
                                                useController = true
                                                controllerShowTimeoutMs = 0
                                            }
                                        },
                                        update = { view -> view.player = player },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(100.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                            }
                        }
                    }
                    else -> ViewerErrorCard(errorMessage ?: "Playback unavailable")
                }
            }

            VaultViewerKind.PDF -> {
                var pdfFile by remember(item.id) { mutableStateOf<File?>(null) }
                var pageCount by remember(item.id) { mutableIntStateOf(0) }
                var currentPage by remember(item.id) { mutableIntStateOf(0) }
                var pageBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }

                LaunchedEffect(item.id) {
                    isLoading = true
                    errorMessage = null
                    val f = decryptTempFile()
                    pdfFile = f
                    if (f == null) {
                        errorMessage = "Unable to decrypt PDF"
                    }
                    isLoading = false
                }

                LaunchedEffect(pdfFile, currentPage) {
                    val f = pdfFile ?: return@LaunchedEffect
                    withContext(Dispatchers.IO) {
                        runCatching {
                            ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                                PdfRenderer(pfd).use { renderer ->
                                    pageCount = renderer.pageCount
                                    if (renderer.pageCount > 0) {
                                        val safeIdx = currentPage.coerceIn(0, renderer.pageCount - 1)
                                        renderer.openPage(safeIdx).use { page ->
                                            val scale = (960f / page.width.coerceAtLeast(1)).coerceIn(1f, 2f)
                                            val w = (page.width * scale).toInt().coerceAtLeast(1)
                                            val h = (page.height * scale).toInt().coerceAtLeast(1)
                                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                            Canvas(bmp).drawColor(AndroidColor.WHITE)
                                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                            pageBitmap = bmp
                                        }
                                    } else {
                                        errorMessage = "Empty PDF document"
                                    }
                                }
                            }
                        }.onFailure { err ->
                            errorMessage = err.localizedMessage ?: "Could not render PDF"
                        }
                    }
                }

                DisposableEffect(item.id) {
                    onDispose {
                        runCatching { pdfFile?.delete() }
                    }
                }

                val activePageBitmap = pageBitmap
                when {
                    isLoading -> ViewerLoadingBox("Rendering private PDF…")
                    activePageBitmap != null -> {
                        val imgBmp = remember(activePageBitmap) { activePageBitmap.asImageBitmap() }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                        ) {
                            Image(
                                bitmap = imgBmp,
                                contentDescription = "PDF page ${currentPage + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = { if (currentPage > 0) currentPage -= 1 },
                                enabled = currentPage > 0,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = null)
                                Text(stringResource(R.string.w22_prev_14230), maxLines = 1)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Page ${currentPage + 1} of ${pageCount.coerceAtLeast(1)}",
                                    style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                            TextButton(
                                onClick = { if (currentPage + 1 < pageCount) currentPage += 1 },
                                enabled = currentPage + 1 < pageCount,
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.w22_next_10ac3), maxLines = 1)
                                Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = null)
                            }
                        }
                    }
                    else -> ViewerErrorCard(errorMessage ?: "Unable to open PDF")
                }
            }

            VaultViewerKind.TEXT -> {
                var textContent by remember(item.id) { mutableStateOf<String?>(null) }
                LaunchedEffect(item.id) {
                    isLoading = true
                    errorMessage = null
                    val bytes = loadDecryptedBytes()
                    if (bytes != null) {
                        val maxLen = min(bytes.size, 128 * 1024)
                        val decoded = bytes.copyOfRange(0, maxLen).toString(Charsets.UTF_8)
                        textContent = if (bytes.size > maxLen) "$decoded\n\n… (truncated at 128 KB)" else decoded
                        bytes.fill(0)
                    } else {
                        errorMessage = "Unable to decrypt text document"
                    }
                    isLoading = false
                }

                val activeText = textContent
                when {
                    isLoading -> ViewerLoadingBox("Decrypting document text…")
                    activeText != null -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 340.dp)
                        ) {
                            Text(
                                text = activeText,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(Spacing.md)
                            )
                        }
                    }
                    else -> ViewerErrorCard(errorMessage ?: "Text unreadable")
                }
            }

            VaultViewerKind.BINARY -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().height(150.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(stringResource(R.string.w22_encrypted_aes_256_gcm_contai_4c6d6), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.w22_tap_open_external_to_decrypt_2f95c), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            OutlinedButton(
                onClick = onOpenExternal,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(stringResource(R.string.w22_external_b206a), maxLines = 1)
            }
            Button(
                onClick = onRestore,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(stringResource(R.string.w22_restore_2bd33), maxLines = 1)
            }
            OutlinedButton(
                onClick = onShred,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Danger, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(stringResource(R.string.w22_shred_3b634), color = Danger, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ViewerLoadingBox(label: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().height(180.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(Spacing.sm))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ViewerErrorCard(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(Spacing.md)
        )
    }
}
