package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.settings.AccentPalette
import com.example.ui.theme.*

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    level: GlassSurfaceLevel = GlassSurfaceLevel.Card,
    allowBlur: Boolean = false,
    shape: Shape? = null,
    tintOverride: Color? = null,
    brush: Brush? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val style = GlassTokens.resolveStyle(
        level = level,
        allowBlur = allowBlur,
        tintOverride = tintOverride
    )
    val resolvedShape = shape ?: RoundedCornerShape(style.cornerRadius)
    Surface(
        modifier = modifier,
        shape = resolvedShape,
        color = if (brush != null) Color.Transparent else style.containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(style.borderWidth, style.borderColor),
        shadowElevation = style.shadowElevation
    ) {
        Box(
            modifier = Modifier
                .clip(resolvedShape)
                .then(if (brush != null) Modifier.background(brush) else Modifier)
                .glassSpecularRim(
                    cornerRadius = style.cornerRadius,
                    topColor = style.specularTopColor,
                    bottomColor = style.specularBottomColor,
                    strokeWidth = style.borderWidth
                ),
            content = content
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    level: GlassSurfaceLevel = GlassSurfaceLevel.Card,
    tintOverride: Color? = null,
    brush: Brush? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val style = GlassTokens.resolveStyle(
        level = level,
        allowBlur = false,
        tintOverride = tintOverride
    )
    val spacingScale = com.example.ui.theme.LocalSpacingScaleOverride.current
    val resolvedPadding = contentPadding ?: PaddingValues((Spacing.md.value * spacingScale).coerceIn(8f, 32f).dp)
    val shape = RoundedCornerShape(style.cornerRadius)
    val clickableModifier = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .pressScaleClickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(clickableModifier),
        shape = shape,
        color = if (brush != null) Color.Transparent else style.containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(style.borderWidth, style.borderColor),
        shadowElevation = style.shadowElevation
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (brush != null) Modifier.background(brush) else Modifier)
                    .glassSpecularRim(
                        cornerRadius = style.cornerRadius,
                        topColor = style.specularTopColor,
                        bottomColor = style.specularBottomColor,
                        strokeWidth = style.borderWidth
                    )
                    .padding(resolvedPadding),
                content = content
            )
        }
    }
}

enum class GlassButtonTone {
    Primary,
    Tonal,
    Outlined,
    Danger
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tone: GlassButtonTone = GlassButtonTone.Primary
) {
    val palette = LocalAccentPalette.current
    val isDark = LocalIsDarkTheme.current
    val haptics = rememberSafaiHaptics()
    val pillShape = RoundedCornerShape(GlassTokens.PillCornerRadius)
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Pill)

    val (containerColor, contentTint, fillBrush) = when {
        !enabled -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            null
        )
        tone == GlassButtonTone.Primary -> Triple(
            Color.Transparent,
            primaryButtonContentColorFor(palette, isDark),
            brandGradientFor(palette, isDark)
        )
        tone == GlassButtonTone.Danger -> Triple(
            Color.Transparent,
            Color.White,
            DangerGradient
        )
        tone == GlassButtonTone.Tonal -> Triple(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
            MaterialTheme.colorScheme.onPrimaryContainer,
            null
        )
        else -> Triple(
            style.containerColor,
            MaterialTheme.colorScheme.onSurface,
            null
        )
    }

    val borderStroke = when {
        !enabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        tone == GlassButtonTone.Outlined -> BorderStroke(style.borderWidth, style.borderColor)
        tone == GlassButtonTone.Tonal -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
        tone == GlassButtonTone.Primary && palette == AccentPalette.HONEY && !isDark ->
            BorderStroke(1.dp, Color(0xFFCFA73C).copy(alpha = 0.45f))
        tone == GlassButtonTone.Primary && palette == AccentPalette.MONOCHROME && isDark ->
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
    }

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(pillShape)
            .then(
                if (enabled) {
                    Modifier.pressScaleClickable(
                        onClick = {
                            if (tone == GlassButtonTone.Danger) haptics.warning() else haptics.tap()
                            onClick()
                        }
                    )
                } else {
                    Modifier
                }
            ),
        shape = pillShape,
        color = containerColor,
        border = borderStroke
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .then(if (fillBrush != null) Modifier.background(fillBrush) else Modifier)
                .padding(horizontal = Spacing.lg, vertical = 12.dp),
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
                        modifier = Modifier.size(Sizes.iconSm)
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    active: Boolean = false
) {
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Pill)
    val haptics = rememberSafaiHaptics()
    Surface(
        onClick = {
            haptics.tap()
            onClick()
        },
        modifier = modifier
            .size(48.dp)
            .minimumInteractiveComponentSize(),
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else style.containerColor,
        border = BorderStroke(
            style.borderWidth,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else style.borderColor
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) MaterialTheme.colorScheme.primary else tint,
                modifier = Modifier.size(Sizes.icon)
            )
        }
    }
}

@Composable
fun GlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onActiveChange: (Boolean) -> Unit = {},
    onClearOrClose: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null
) {
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Pill)
    var isFocused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (isFocused || active) MaterialTheme.colorScheme.primary else style.borderColor,
        animationSpec = tween(com.example.ui.theme.rememberScaledDuration(Motion.Short)),
        label = "glass_search_border"
    )
    OutlinedTextField(
        value = query,
        onValueChange = {
            if (!active) onActiveChange(true)
            onQueryChange(it)
        },
        modifier = modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused && !active) onActiveChange(true)
            },
        placeholder = {
            Text(
                text = placeholder,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingIcon = {
            if ((active || query.isNotEmpty()) && onClearOrClose != null) {
                IconButton(
                    onClick = onClearOrClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search"
                    )
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onActiveChange(true) }),
        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = style.containerColor,
            unfocusedContainerColor = style.containerColor.copy(alpha = 0.85f),
            focusedBorderColor = borderColor,
            unfocusedBorderColor = borderColor
        )
    )
}

@Composable
fun <T> GlassSegmentedControl(
    options: List<Pair<T, String>>,
    selectedId: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Recessed)
    val haptics = rememberSafaiHaptics()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
        color = style.containerColor,
        border = BorderStroke(style.borderWidth, style.borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { (id, label) ->
                val isSelected = id == selectedId
                Surface(
                    onClick = {
                        haptics.tap()
                        onSelect(id)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent,
                    border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    label: String? = null,
    metricText: String? = null,
    height: Dp = 8.dp
) {
    val progDur = com.example.ui.theme.rememberScaledDuration(Motion.Medium)
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(progDur, easing = Motion.Emphasized),
        label = "glass_progress"
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (label != null || metricText != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (label != null) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (metricText != null) {
                    Text(
                        text = metricText,
                        style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .clip(RoundedCornerShape(999.dp))
                    .background(brandGradientFor(LocalAccentPalette.current, LocalIsDarkTheme.current))
            )
        }
    }
}

@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val haptics = rememberSafaiHaptics()
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Pill)
    Surface(
        onClick = {
            haptics.tap()
            onClick()
        },
        modifier = modifier
            .heightIn(min = 48.dp)
            .minimumInteractiveComponentSize()
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f) else style.containerColor,
        border = BorderStroke(
            style.borderWidth,
            if (selected) MaterialTheme.colorScheme.primary else style.borderColor
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlassStatCard(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null
) {
    GlassCard(
        modifier = modifier,
        onClick = onClick,
        level = GlassSurfaceLevel.Card,
        contentPadding = PaddingValues(Spacing.sm)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            IconBadge(icon = icon, tint = tint, size = 38.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MonoMetricStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
