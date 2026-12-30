package com.example.ui.components

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.Formatters
import com.example.domain.model.MediaFile
import com.example.ui.theme.CatImage
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import kotlin.math.roundToInt

/**
 * Interactive Split-Screen Curtain Wipe and Synchronized Zoom Photo Comparison.
 * Allows pixel-level scrutiny of sharpness, exposure, blur, and compression between duplicate/burst photos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageCurtainComparison(
    fileA: MediaFile,
    fileB: MediaFile,
    onOpenFile: (MediaFile) -> Unit,
    modifier: Modifier = Modifier
) {
    var viewMode by remember { mutableIntStateOf(0) } // 0: Curtain Wipe Slider, 1: Side by Side
    var dividerFraction by remember { mutableFloatStateOf(0.5f) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var loupeEnabled by remember { mutableStateOf(false) }
    var loupeNorm by remember { mutableStateOf(Offset(0.5f, 0.5f)) }

    val transformableState = rememberTransformableState { zoomChange, offsetChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale > 1f) offset + offsetChange else Offset.Zero
    }

    SafaiCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Header Row with Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = null,
                        tint = CatImage,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.w22_photo_detail_comparison_6e45e),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (scale > 1.05f) {
                    IconButton(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        },
                        modifier = Modifier.size(48.dp).testTag("compare_zoom_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset Zoom",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = viewMode == 0,
                    onClick = { viewMode = 0 },
                    label = { Text(stringResource(R.string.w22_curtain_wipe_93f69), fontSize = 11.sp, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(viewMode == 0),
                    modifier = Modifier.heightIn(min = 48.dp)
                )

                FilterChip(
                    selected = viewMode == 1,
                    onClick = { viewMode = 1 },
                    label = { Text(stringResource(R.string.w22_side_by_side_8c2d8), fontSize = 11.sp, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.ViewColumn, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(viewMode == 1),
                    modifier = Modifier.heightIn(min = 48.dp)
                )

                FilterChip(
                    selected = loupeEnabled,
                    onClick = { loupeEnabled = !loupeEnabled },
                    label = { Text(stringResource(R.string.w22_2_5x_loupe_379d0), fontSize = 11.sp, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.ZoomIn, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = safaiFilterChipColors(),
                    border = safaiFilterChipBorder(loupeEnabled),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("compare_loupe_toggle")
                )
            }

            // Main Interactive Display Viewport
            if (viewMode == 0) {
                // Curtain Wipe Viewport
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .transformable(state = transformableState)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    scale = if (scale > 1.5f) 1f else 2.5f
                                    offset = Offset.Zero
                                }
                            )
                        }
                ) {
                    val containerWidth = maxWidth
                    val containerHeight = maxHeight
                    val density = LocalDensity.current
                    val widthPx = with(density) { containerWidth.toPx() }
                    val heightPx = with(density) { containerHeight.toPx() }

                    // Layer 1: Photo B (Full width background)
                    AsyncImage(
                        model = fileB.uri ?: fileB.path,
                        contentDescription = fileB.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            ),
                        contentScale = ContentScale.Fit
                    )

                    // Layer 2: Photo A (Clipped foreground based on divider)
                    val clipWidth = containerWidth * dividerFraction
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(clipWidth)
                            .clipToBounds()
                    ) {
                        AsyncImage(
                            model = fileA.uri ?: fileA.path,
                            contentDescription = fileA.name,
                            modifier = Modifier
                                .width(containerWidth)
                                .fillMaxHeight()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                ),
                            contentScale = ContentScale.Fit
                        )
                    }

                    // Divider Line
                    val dividerX = with(density) { (widthPx * dividerFraction).toDp() }
                    Box(
                        modifier = Modifier
                            .offset(x = dividerX - 1.dp, y = 0.dp)
                            .fillMaxHeight()
                            .width(2.dp)
                            .background(Color.White.copy(alpha = 0.9f))
                    )

                    // Draggable Center Handle
                    val handleSize = 44.dp
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = ((widthPx * dividerFraction) - with(density) { handleSize.toPx() } / 2f).roundToInt(),
                                    y = ((heightPx - with(density) { handleSize.toPx() }) / 2f).roundToInt()
                                )
                            }
                            .size(handleSize)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(2.dp, Color.White, CircleShape)
                            .pointerInput(widthPx) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val newFraction = (dividerFraction + (dragAmount.x / widthPx)).coerceIn(0.05f, 0.95f)
                                    dividerFraction = newFraction
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "Drag to compare",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Loupe focal reticle overlay (draggable)
                    if (loupeEnabled) {
                        val reticleSize = 44.dp
                        val reticlePx = with(density) { reticleSize.toPx() }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = ((widthPx * loupeNorm.x) - reticlePx / 2f).roundToInt(),
                                        y = ((heightPx * loupeNorm.y) - reticlePx / 2f).roundToInt()
                                    )
                                }
                                .size(reticleSize)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .pointerInput(widthPx, heightPx) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        loupeNorm = Offset(
                                            x = (loupeNorm.x + dragAmount.x / widthPx.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f),
                                            y = (loupeNorm.y + dragAmount.y / heightPx.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color.White, CircleShape)
                            )
                        }
                    }

                    // Overlay Labels (Photo A Left, Photo B Right)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = "Photo A: ${fileA.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = "Photo B: ${fileB.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CatImage,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Instruction tooltip on bottom
                    Text(
                        text = if (loupeEnabled) {
                            "Drag target reticle to inspect 2.5x crops · Pinch (${String.format(java.util.Locale.US, "%.1f", scale)}x)"
                        } else {
                            "Slide center bar to wipe · Pinch to zoom (${String.format(java.util.Locale.US, "%.1f", scale)}x)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp)
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else {
                // Side by Side View (synchronized pinch-to-zoom & pan)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .transformable(state = transformableState),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(fileA to MaterialTheme.colorScheme.primary, fileB to CatImage).forEachIndexed { idx, (file, tint) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black)
                                .clickable { onOpenFile(file) }
                        ) {
                            AsyncImage(
                                model = file.uri ?: file.path,
                                contentDescription = file.name,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = scale,
                                        scaleY = scale,
                                        translationX = offset.x,
                                        translationY = offset.y
                                    ),
                                contentScale = ContentScale.Fit
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = if (idx == 0) "Photo A" else "Photo B",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tint,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Synchronized 2.5x Diff Loupe Strip
            AnimatedVisibility(visible = loupeEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compare_loupe_strip"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "2.5x Synchronized Diff Loupe (${(loupeNorm.x * 100).toInt()}%, ${(loupeNorm.y * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.w22_drag_crop_to_pan_6f78c),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(118.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple(fileA, "A · 2.5x", MaterialTheme.colorScheme.primary),
                            Triple(fileB, "B · 2.5x", CatImage)
                        ).forEach { (file, label, tint) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clipToBounds()
                                    .background(Color.Black)
                                    .border(1.5.dp, tint.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            loupeNorm = Offset(
                                                x = (loupeNorm.x - dragAmount.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f),
                                                y = (loupeNorm.y - dragAmount.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                                            )
                                        }
                                    }
                            ) {
                                val loupeScale = 2.5f * scale
                                AsyncImage(
                                    model = file.uri ?: file.path,
                                    contentDescription = "$label magnified crop of ${file.name}",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(
                                            scaleX = loupeScale,
                                            scaleY = loupeScale,
                                            transformOrigin = TransformOrigin(loupeNorm.x, loupeNorm.y)
                                        ),
                                    contentScale = ContentScale.Fit
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.Black.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MonoMetricStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = tint,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Specs Comparison Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PhotoSpecPill(file = fileA, label = "Photo A", accentColor = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                PhotoSpecPill(file = fileB, label = "Photo B", accentColor = CatImage, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PhotoSpecPill(
    file: MediaFile,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Text(
                    text = file.extension.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val res = if ((file.width ?: 0) > 0 && (file.height ?: 0) > 0) {
                val mp = ((file.width ?: 0) * (file.height ?: 0)) / 1_000_000f
                "${file.width}×${file.height} (${String.format(java.util.Locale.US, "%.1f MP", mp)})"
            } else "—"
            Text(
                text = res,
                style = MonoMetricStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.formatBytes(file.sizeBytes),
                style = MonoMetricStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            PhotoQualityBadge(filePath = file.path)
        }
    }
}
