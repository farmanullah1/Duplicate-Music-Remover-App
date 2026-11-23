package com.example.ui.components

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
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
) {
    val shape = MaterialTheme.shapes.large
    val highContrast = LocalHighContrast.current
    val borderWidth = if (highContrast) 1.5.dp else 1.dp
    val borderColor = if (highContrast) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressScaleClickable(onClick = onClick) else Modifier),
        shape = shape,
        color = if (brush != null) Color.Transparent else if (tonal) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (brush != null) Modifier.background(brush) else Modifier)
                    .padding(Spacing.md),
                content = content
            )
        }
    }
}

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
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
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
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
    val shape = RoundedCornerShape(16.dp)
    val contentTint = if (!enabled) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        Color.White
    }
    Surface(
        modifier = modifier
            .height(52.dp)
            .clip(shape)
            .then(if (enabled) Modifier.pressScaleClickable(onClick = {
                haptics.tap()
                onClick()
            }) else Modifier),
        shape = shape,
        color = if (enabled) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest,
        border = if (enabled && palette == AccentPalette.MONOCHROME && isDark) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        } else null
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (enabled) Modifier.background(activeBrush) else Modifier)
                .padding(horizontal = Spacing.lg),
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
                    fontWeight = FontWeight.Bold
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
    val shape = RoundedCornerShape(16.dp)
    val contentTint = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .height(52.dp)
            .clip(shape)
            .then(if (enabled) Modifier.pressScaleClickable(onClick = {
                haptics.warning()
                onClick()
            }) else Modifier),
        shape = shape,
        color = if (enabled) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (enabled) Modifier.background(DangerGradient) else Modifier)
                .padding(horizontal = Spacing.lg),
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
                    fontWeight = FontWeight.Bold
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
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (illustrationRes != null) {
            Surface(
                modifier = Modifier.size(width = 180.dp, height = 132.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp
            ) {
                Image(
                    painter = painterResource(id = illustrationRes),
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                IconBadge(icon = icon, tint = MaterialTheme.colorScheme.primary, size = Sizes.iconHero)
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 340.dp)
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(Spacing.lg))
            PrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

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
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_filter_chips"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                        shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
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
) {
    SafaiCard(
        modifier = modifier,
        tonal = true
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            IconBadge(
                icon = Icons.Rounded.Security,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Spacing.sm))
                Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}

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
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "$count files · ${Formatters.formatBytes(size)}",
                    style = MonoMetricStyle.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onClear,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                ) {
                    Text(
                        text = "Clear selection",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            DangerButton(
                text = "$label ${Formatters.formatBytes(size)}",
                onClick = onDelete,
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}

@Composable
fun ThumbnailImage(
    file: MediaFile,
    modifier: Modifier = Modifier,
    size: Dp = Sizes.thumb
) {
    val shape = RoundedCornerShape(12.dp)
    val base = modifier
        .size(size)
        .clip(shape)

    when (file.category) {
        MediaCategory.IMAGE -> {
            AsyncImage(
                model = file.uri ?: file.path,
                contentDescription = file.name,
                modifier = base,
                contentScale = ContentScale.Crop
            )
        }
        MediaCategory.VIDEO -> {
            Box(
                modifier = base,
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = file.uri ?: file.path,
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
            var albumArt by remember(file.path) { mutableStateOf<android.graphics.Bitmap?>(null) }
            LaunchedEffect(file.path) {
                withContext(Dispatchers.IO) {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(file.path)
                        val pic = r.embeddedPicture
                        if (pic != null) {
                            albumArt = BitmapFactory.decodeByteArray(pic, 0, pic.size)
                        }
                    } catch (e: Exception) {
                        android.util.Log.d("ThumbnailImage", "Album art read skipped for ${file.name}", e)
                    } finally {
                        runCatching { r.release() }
                    }
                }
            }

            if (albumArt != null) {
                androidx.compose.foundation.Image(
                    bitmap = albumArt!!.asImageBitmap(),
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
