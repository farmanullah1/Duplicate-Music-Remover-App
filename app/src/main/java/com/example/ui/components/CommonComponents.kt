package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.Formatters
import com.example.data.settings.AccentPalette
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SafaiCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    tonal: Boolean = false,
    brush: Brush? = null,
    content: @Composable ColumnScope.() -> Unit
) = GlassCard(
    modifier = modifier,
    onClick = onClick,
    level = if (tonal) GlassSurfaceLevel.TonalCard else GlassSurfaceLevel.Card,
    brush = brush,
    content = content
)

@Composable
fun SafetyBadgeChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.VerifiedUser,
    tint: Color = Success
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        action?.invoke()
    }
}

@Composable
fun StatPill(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Pill)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = style.containerColor,
        border = BorderStroke(style.borderWidth, style.borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(Sizes.iconSm)
            )
            Column {
                Text(
                    text = value,
                    style = MonoMetricStyle.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val palette = LocalAccentPalette.current
    val isDark = LocalIsDarkTheme.current
    val haptics = rememberSafaiHaptics()
    val activeBrush = brandGradientFor(palette, isDark)
    val shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
    val contentTint = if (!enabled) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        Color.White
    }
    Surface(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .then(if (enabled) Modifier.pressScaleClickable(onClick = {
                haptics.tap()
                onClick()
            }) else Modifier),
        shape = shape,
        color = if (enabled) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest,
        border = when {
            !enabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            palette == AccentPalette.MONOCHROME && isDark -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .then(if (enabled) Modifier.background(activeBrush) else Modifier)
                .padding(horizontal = Spacing.lg, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentTint,
                        modifier = Modifier.size(Sizes.icon)
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentTint,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val haptics = rememberSafaiHaptics()
    val shape = RoundedCornerShape(GlassTokens.PillCornerRadius)
    val contentTint = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .then(if (enabled) Modifier.pressScaleClickable(onClick = {
                haptics.warning()
                onClick()
            }) else Modifier),
        shape = shape,
        color = if (enabled) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(
            1.dp,
            if (enabled) Color.White.copy(alpha = 0.24f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .then(if (enabled) Modifier.background(DangerGradient) else Modifier)
                .padding(horizontal = Spacing.lg, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentTint,
                        modifier = Modifier.size(Sizes.icon)
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentTint,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.16f))
            .border(1.dp, tint.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.55f)
        )
    }
}

@Composable
fun CategoryBadge(category: MediaCategory, modifier: Modifier = Modifier) {
    val (color, name) = when (category) {
        MediaCategory.AUDIO -> CatAudio to "Audio"
        MediaCategory.IMAGE -> CatImage to "Photo"
        MediaCategory.VIDEO -> CatVideo to "Video"
        MediaCategory.DOCUMENT -> CatDocument to "Doc"
        MediaCategory.ARCHIVE -> CatArchive to "Archive"
        MediaCategory.APK -> CatApk to "APK"
        MediaCategory.OTHER -> CatOther to "Other"
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ConfidenceBadge(score: Float, modifier: Modifier = Modifier) {
    val (label, color) = when {
        score >= 0.95f -> "Certain" to Success
        score >= 0.70f -> "Likely" to Warning
        else -> "Review" to Danger
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    @DrawableRes illustrationRes: Int? = null
) = GlassEmptyState(
    icon = icon,
    title = title,
    message = message,
    modifier = modifier,
    actionLabel = actionLabel,
    onAction = onAction,
    illustrationRes = illustrationRes
)

data class QuickFilterOption<T>(
    val id: T,
    val label: String,
    val count: Int? = null
)

@Composable
fun safaiFilterChipColors(): SelectableChipColors = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    labelColor = MaterialTheme.colorScheme.onSurface,
    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
fun safaiFilterChipBorder(selected: Boolean): BorderStroke = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = MaterialTheme.colorScheme.outlineVariant,
    selectedBorderColor = MaterialTheme.colorScheme.primary
)

@Composable
fun <T> FloatingFilterChipsBar(
    options: List<QuickFilterOption<T>>,
    selectedId: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    showReset: Boolean = false,
    onReset: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val haptics = rememberSafaiHaptics()
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Recessed)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_filter_chips"),
        shape = RoundedCornerShape(18.dp),
        color = style.containerColor,
        border = BorderStroke(style.borderWidth, style.borderColor)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showReset && onReset != null) {
                item(key = "__reset__") {
                    AssistChip(
                        onClick = {
                            haptics.tap()
                            onReset()
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Reset filters",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.primary,
                            leadingIconContentColor = MaterialTheme.colorScheme.primary
                        ),
                        border = AssistChipDefaults.assistChipBorder(
                            enabled = true,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        ),
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("filter_reset_chip")
                    )
                }
            }
            items(options, key = { it.label }) { option ->
                val isSelected = option.id == selectedId
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        haptics.tap()
                        onSelect(option.id)
                    },
                    label = {
                        val suffix = if (option.count != null) " (${option.count})" else ""
                        Text(
                            text = "${option.label}$suffix",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(isSelected),
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .minimumInteractiveComponentSize()
                )
            }
            if (trailingContent != null) {
                item(key = "__trailing__") {
                    trailingContent()
                }
            }
        }
    }
}

@Composable
fun <T> UnifiedFilterBar(
    options: List<QuickFilterOption<T>>,
    selectedId: T,
    onSelect: (T) -> Unit,
    showReset: Boolean,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) = FloatingFilterChipsBar(
    options = options,
    selectedId = selectedId,
    onSelect = onSelect,
    modifier = modifier.testTag("unified_filter_bar"),
    showReset = showReset,
    onReset = onReset,
    trailingContent = trailingContent
)

@Composable
fun PermissionCard(
    title: String,
    text: String,
    buttonLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) = GlassPermissionCard(
    title = title,
    text = text,
    buttonLabel = buttonLabel,
    onClick = onClick,
    modifier = modifier
)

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
            // Track
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            // Segments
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
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.displayLarge,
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
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .shimmer()
    )
}

@Composable
fun SelectionBottomBar(
    count: Int,
    size: Long,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Clean"
) = GlassSelectionBar(
    count = count,
    size = size,
    onClear = onClear,
    onDelete = onDelete,
    modifier = modifier,
    label = label
)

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
    val shape = RoundedCornerShape(12.dp)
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
                                    r.setDataSource(context, contentUri!!)
                                }
                                val pic = r.embeddedPicture
                                pic?.let { AudioAlbumArtCache.decodeSampled(it, targetPx) }?.also {
                                    AudioAlbumArtCache.put(cacheKey, it)
                                }
                            } catch (t: Throwable) {
                                if (t is kotlinx.coroutines.CancellationException) throw t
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
                androidx.compose.foundation.Image(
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
