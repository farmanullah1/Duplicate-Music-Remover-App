package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.Formatters
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.shimmer
import com.example.ui.theme.CatOther
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Motion
import com.example.ui.theme.Sizes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ProgressRing(
    progress: Float,
    segments: List<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
    centerContent: @Composable () -> Unit
) {
    val reduce = LocalReduceMotion.current
    var hasAppeared by remember { mutableStateOf(reduce) }
    LaunchedEffect(Unit) { hasAppeared = true }
    val animProgress by animateFloatAsState(
        targetValue = if (hasAppeared) progress.coerceIn(0f, 1f) else 0f,
        animationSpec = if (reduce) tween(0) else tween(900, easing = Motion.Emphasized),
        label = "ring_progress"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            val stroke = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            var currentStart = -90f
            for ((segFraction, segColor) in segments) {
                val sweep = 360f * segFraction * animProgress
                if (sweep > 0f) {
                    drawArc(
                        color = segColor,
                        startAngle = currentStart,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = stroke
                    )
                    currentStart += sweep
                }
            }
        }
        centerContent()
    }
}

@Composable
fun AnimatedCounterText(
    value: Long,
    modifier: Modifier = Modifier,
    format: (Long) -> String = { Formatters.formatBytes(it) },
    style: TextStyle = MaterialTheme.typography.displayLarge,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val animValue by animateFloatAsState(
        targetValue = value.toFloat(),
        animationSpec = tween(700, easing = Motion.Emphasized),
        label = "counter"
    )
    Text(
        text = format(animValue.toLong()),
        style = style,
        color = color,
        modifier = modifier
    )
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .shimmer()
    )
}

private object AudioAlbumArtCache {
    private val cache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        if (bitmap.byteCount <= 2 * 1024 * 1024) {
            cache.put(key, bitmap)
        }
    }

    fun decodeSampled(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val req = targetPx.coerceAtLeast(64)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= req && bounds.outHeight / (sample * 2) >= req) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}

@Composable
fun ThumbnailImage(
    file: MediaFile,
    modifier: Modifier = Modifier,
    size: Dp = Sizes.thumb
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = remember(size, density.density) {
        with(density) { size.roundToPx().coerceAtLeast(64) }
    }
    val shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius)
    val base = modifier
        .size(size)
        .clip(shape)

    when (file.category) {
        MediaCategory.IMAGE -> {
            val request = remember(file.uri, file.path, targetPx, context) {
                ImageRequest.Builder(context)
                    .data(file.uri ?: file.path)
                    .size(targetPx)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = file.name,
                modifier = base,
                contentScale = ContentScale.Crop
            )
        }
        MediaCategory.VIDEO -> {
            val request = remember(file.uri, file.path, targetPx, context) {
                ImageRequest.Builder(context)
                    .data(file.uri ?: file.path)
                    .size(targetPx)
                    .crossfade(false)
                    .build()
            }
            Box(
                modifier = base,
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = "Video",
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(size * 0.45f)
                    )
                }
            }
        }
        MediaCategory.AUDIO -> {
            val cacheKey = "${file.path}:${file.modifiedMs}:$targetPx"
            var albumArt by remember(cacheKey) { mutableStateOf(AudioAlbumArtCache.get(cacheKey)) }
            LaunchedEffect(cacheKey) {
                if (albumArt == null) {
                    val decoded = withContext(Dispatchers.IO) {
                        AudioAlbumArtCache.get(cacheKey) ?: run {
                            val diskFile = File(file.path)
                            val hasDisk = diskFile.exists() && diskFile.isFile
                            val contentUri = if (!hasDisk) {
                                val rawUri = file.uri?.takeIf { it.startsWith("content://", ignoreCase = true) }
                                    ?: file.path.takeIf { it.startsWith("content://", ignoreCase = true) }
                                rawUri?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
                            } else null
                            if (!hasDisk && contentUri == null) return@run null

                            val r = MediaMetadataRetriever()
                            try {
                                if (hasDisk) {
                                    r.setDataSource(file.path)
                                } else {
                                    val safeUri = contentUri ?: return@run null
                                    r.setDataSource(context, safeUri)
                                }
                                val pic = r.embeddedPicture
                                pic?.let { AudioAlbumArtCache.decodeSampled(it, targetPx) }?.also {
                                    AudioAlbumArtCache.put(cacheKey, it)
                                }
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                android.util.Log.d("ThumbnailImage", "Album art read skipped for ${file.name}", t)
                                null
                            } finally {
                                runCatching { r.release() }
                            }
                        }
                    }
                    albumArt = decoded
                }
            }

            val artBitmap = albumArt
            if (artBitmap != null) {
                Image(
                    bitmap = artBitmap.asImageBitmap(),
                    contentDescription = file.name,
                    modifier = base,
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = base.background(CatAudio.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = CatAudio,
                        modifier = Modifier.size(size * 0.5f)
                    )
                }
            }
        }
        MediaCategory.DOCUMENT -> {
            val ext = file.extension.uppercase().take(4)
            Box(
                modifier = base.background(CatDocument.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ext,
                    style = MaterialTheme.typography.labelSmall,
                    color = CatDocument,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        MediaCategory.ARCHIVE -> {
            Box(
                modifier = base.background(CatArchive.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderZip,
                    contentDescription = null,
                    tint = CatArchive,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }
        MediaCategory.APK -> {
            Box(
                modifier = base.background(CatApk.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = null,
                    tint = CatApk,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }
        else -> {
            Box(
                modifier = base.background(CatOther.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = CatOther,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }
    }
}
