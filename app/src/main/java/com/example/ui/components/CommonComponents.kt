package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.settings.AccentPalette
import com.example.domain.model.MediaCategory
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatArchive
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatVideo
import com.example.ui.theme.Danger
import com.example.ui.theme.DangerGradient
import com.example.ui.theme.GlassSurfaceLevel
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalAccentPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Sizes
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import com.example.ui.theme.brandGradientFor
import com.example.ui.theme.primaryButtonContentColorFor
import com.example.ui.theme.pressScaleClickable
import com.example.ui.theme.rememberSafaiHaptics

@Composable
fun SafaiCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    tonal: Boolean = false,
    brush: Brush? = null,
    contentPadding: PaddingValues = PaddingValues(Spacing.md),
    content: @Composable ColumnScope.() -> Unit
) = GlassCard(
    modifier = modifier,
    onClick = onClick,
    level = if (tonal) GlassSurfaceLevel.TonalCard else GlassSurfaceLevel.Card,
    brush = brush,
    contentPadding = contentPadding,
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
        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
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
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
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
        primaryButtonContentColorFor(palette, isDark)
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
            palette == AccentPalette.HONEY && !isDark -> BorderStroke(1.dp, Color(0xFFCFA73C).copy(alpha = 0.45f))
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
            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
            .background(tint.copy(alpha = 0.16f))
            .border(1.dp, tint.copy(alpha = 0.3f), RoundedCornerShape(GlassTokens.RecessedCornerRadius)),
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
