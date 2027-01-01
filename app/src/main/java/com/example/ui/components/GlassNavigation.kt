package com.example.ui.components

import com.example.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Formatters
import com.example.data.settings.NavBarStyle
import com.example.data.settings.NavLabelMode
import com.example.ui.nav.TopLevelDestination
import com.example.ui.nav.matchesRoute
import com.example.ui.theme.*

val LocalOpenGlobalSearch = staticCompositionLocalOf<(() -> Unit)?> { null }
val LocalOpenSettings = staticCompositionLocalOf<(() -> Unit)?> { null }

data class TopBarOverflowAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val isDestructive: Boolean = false,
    val enabled: Boolean = true
)

@Composable
fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onNavigateBack: (() -> Unit)? = null,
    showQuickActionsButton: Boolean = true,
    showSearchButton: Boolean = true,
    showSettingsButton: Boolean = true,
    overflowActions: List<TopBarOverflowAction> = emptyList(),
    consolidateGlobalActionsToOverflow: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val openQuickActions = LocalOpenQuickActions.current
    val openGlobalSearch = LocalOpenGlobalSearch.current
    val openSettings = LocalOpenSettings.current
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Chrome, allowBlur = true)
    var overflowExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        // Dedicated translucent chrome backdrop without redundant blur on a flat tint layer
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(style.containerColor)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                if (onNavigateBack != null) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("top_bar_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = if (onNavigateBack == null) {
                            MaterialTheme.typography.headlineMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MonoMetricStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    actions()
                    if (!consolidateGlobalActionsToOverflow) {
                        if (showSearchButton && openGlobalSearch != null) {
                            IconButton(
                                onClick = openGlobalSearch,
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("top_bar_search_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Global Search",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (showSettingsButton && openSettings != null) {
                            IconButton(
                                onClick = openSettings,
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("top_bar_settings_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (showQuickActionsButton && openQuickActions != null) {
                            IconButton(
                                onClick = openQuickActions,
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("top_bar_quick_actions")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GridView,
                                    contentDescription = "Quick Actions Hub",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    val hasGlobalOverflowItems = consolidateGlobalActionsToOverflow && (
                        (showSearchButton && openGlobalSearch != null) ||
                            (showQuickActionsButton && openQuickActions != null) ||
                            (showSettingsButton && openSettings != null)
                        )
                    if (overflowActions.isNotEmpty() || hasGlobalOverflowItems) {
                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("top_bar_overflow_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More actions",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                overflowActions.forEach { item ->
                                    val tint = if (item.isDestructive) Danger else MaterialTheme.colorScheme.onSurface
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = item.label,
                                                color = if (item.enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = null,
                                                tint = if (item.enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        enabled = item.enabled,
                                        onClick = {
                                            overflowExpanded = false
                                            item.onClick()
                                        },
                                        modifier = Modifier.testTag("top_bar_overflow_${item.id}")
                                    )
                                }
                                if (overflowActions.isNotEmpty() && hasGlobalOverflowItems) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                }
                                if (consolidateGlobalActionsToOverflow) {
                                    if (showSearchButton && openGlobalSearch != null) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.w22_search_files_tools_f446c)) },
                                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                            onClick = {
                                                overflowExpanded = false
                                                openGlobalSearch()
                                            },
                                            modifier = Modifier.testTag("top_bar_search_btn")
                                        )
                                    }
                                    if (showQuickActionsButton && openQuickActions != null) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.w22_quick_actions_hub_8893d)) },
                                            leadingIcon = { Icon(Icons.Rounded.GridView, contentDescription = null) },
                                            onClick = {
                                                overflowExpanded = false
                                                openQuickActions()
                                            },
                                            modifier = Modifier.testTag("top_bar_quick_actions")
                                        )
                                    }
                                    if (showSettingsButton && openSettings != null) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.w22_settings_f4f70)) },
                                            leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                            onClick = {
                                                overflowExpanded = false
                                                openSettings()
                                            },
                                            modifier = Modifier.testTag("top_bar_settings_btn")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(
                thickness = style.borderWidth,
                color = style.borderColor
            )
        }
    }
}

@Composable
fun GlassNavigationBar(
    destinations: List<TopLevelDestination>,
    currentRoute: String?,
    onNavigateToDestination: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isDark = LocalIsDarkTheme.current
    val navStyle = LocalNavBarStyle.current
    val labelMode = LocalNavLabelMode.current
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Chrome, allowBlur = false)
    val reduceMotion = LocalReduceMotion.current
    val isDocked = navStyle == NavBarStyle.DOCKED_BAR
    val isCompact = navStyle == NavBarStyle.COMPACT_CAPSULE
    val capsuleShape = if (isDocked) RoundedCornerShape(0.dp) else RoundedCornerShape(GlassTokens.PillCornerRadius)
    val itemPillShape = RoundedCornerShape(GlassTokens.PillCornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isDocked) {
                    Modifier
                        .background(style.containerColor.copy(alpha = (style.containerColor.alpha + 0.14f).coerceAtMost(0.98f)))
                        .windowInsetsPadding(
                            WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                } else {
                    Modifier
                        .windowInsetsPadding(
                            WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                        .padding(
                            horizontal = if (isCompact) Spacing.xl else Spacing.md,
                            vertical = if (isCompact) 6.dp else 10.dp
                        )
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    when {
                        isDocked -> Modifier
                        isCompact -> Modifier.widthIn(max = 360.dp)
                        else -> Modifier.widthIn(max = 460.dp)
                    }
                )
                .testTag("glass_floating_nav_capsule"),
            shape = capsuleShape,
            color = if (isDocked) Color.Transparent else style.containerColor,
            border = if (isDocked) BorderStroke(0.dp, Color.Transparent) else BorderStroke(style.borderWidth, style.borderColor),
            shadowElevation = if (isDark || isDocked) 0.dp else 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!isDocked) {
                            Modifier.glassSpecularRim(
                                cornerRadius = GlassTokens.PillCornerRadius,
                                topColor = style.specularTopColor,
                                bottomColor = style.specularBottomColor,
                                strokeWidth = style.borderWidth,
                                topSheenAlpha = 0.12f
                            )
                        } else {
                            Modifier.drawBehind {
                                drawLine(
                                    color = style.borderColor,
                                    start = Offset(0f, 0f),
                                    end = Offset(size.width, 0f),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }
                    )
                    .heightIn(min = if (isCompact || labelMode == NavLabelMode.ICONS_ONLY) 52.dp else 62.dp)
                    .padding(horizontal = if (isCompact) 4.dp else 6.dp, vertical = if (isCompact) 4.dp else 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.forEach { dest ->
                    val isSelected = matchesRoute(currentRoute, dest.route)
                    val labelText = stringResource(dest.labelRes)
                    val navShortDur = com.example.ui.theme.rememberScaledDuration(Motion.Short)
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.88f else 0.92f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(navShortDur),
                        label = "glass_nav_pill_${dest.route}"
                    )
                    val tintColor = if (isSelected) {
                        if (isDark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    val activeBorderColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.42f else 0.32f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(navShortDur),
                        label = "glass_nav_border_${dest.route}"
                    )

                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigateToDestination(dest.route)
                        },
                        shape = itemPillShape,
                        color = pillColor,
                        border = BorderStroke(1.dp, activeBorderColor),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                            }
                            .testTag("nav_tab_${dest.route}")
                    ) {
                        val showLabel = when (labelMode) {
                            NavLabelMode.ALWAYS -> true
                            NavLabelMode.ACTIVE_ONLY -> isSelected
                            NavLabelMode.ICONS_ONLY -> false
                        }
                        val iconStyle = LocalNavIconStyle.current
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = if (isCompact) 4.dp else 6.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (iconStyle == com.example.data.settings.NavIconStyle.MINIMAL) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = tintColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Icon(
                                    imageVector = when (iconStyle) {
                                        com.example.data.settings.NavIconStyle.OUTLINED -> dest.outlinedIcon
                                        else -> if (isSelected) dest.icon else dest.outlinedIcon
                                    },
                                    contentDescription = labelText,
                                    tint = tintColor,
                                    modifier = Modifier.size(if (labelMode == NavLabelMode.ICONS_ONLY) 22.dp else 20.dp)
                                )
                                if (showLabel) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = labelText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = tintColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (isSelected) (if (iconStyle == com.example.data.settings.NavIconStyle.MINIMAL) 6.dp else 16.dp) else 0.dp)
                                    .height(if (iconStyle == com.example.data.settings.NavIconStyle.MINIMAL) 6.dp else 2.5.dp)
                                    .clip(itemPillShape)
                                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GlassNavigationRail(
    destinations: List<TopLevelDestination>,
    currentRoute: String?,
    onNavigateToDestination: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Chrome, allowBlur = true)

    NavigationRail(
        modifier = modifier
            .width(Sizes.railWidth)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)),
        containerColor = style.containerColor
    ) {
        Spacer(Modifier.height(Spacing.lg))
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(Sizes.iconLg)
        )
        Spacer(Modifier.height(Spacing.xl))
        destinations.forEach { dest ->
            val labelText = stringResource(dest.labelRes)
            val isSelected = matchesRoute(currentRoute, dest.route)
            NavigationRailItem(
                icon = { Icon(dest.icon, contentDescription = labelText) },
                label = { Text(labelText, fontSize = 11.sp, maxLines = 1) },
                selected = isSelected,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNavigateToDestination(dest.route)
                },
                modifier = Modifier.testTag("nav_tab_${dest.route}")
            )
        }
    }
}

@Composable
fun GlassNavigationDrawerSheet(
    destinations: List<TopLevelDestination>,
    currentRoute: String?,
    onNavigateToDestination: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val style = GlassTokens.resolveStyle(level = GlassSurfaceLevel.Chrome, allowBlur = true)

    PermanentDrawerSheet(
        modifier = modifier.width(Sizes.drawerWidth),
        drawerContainerColor = style.containerColor
    ) {
        Spacer(Modifier.height(Spacing.xl))
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(Sizes.iconLg)
            )
            Text(
                text = "Safai",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(Spacing.xl))
        destinations.forEach { dest ->
            val labelText = stringResource(dest.labelRes)
            NavigationDrawerItem(
                icon = { Icon(dest.icon, contentDescription = null) },
                label = { Text(labelText) },
                selected = matchesRoute(currentRoute, dest.route),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNavigateToDestination(dest.route)
                },
                modifier = Modifier
                    .padding(horizontal = Spacing.sm, vertical = 2.dp)
                    .testTag("nav_tab_${dest.route}")
            )
        }
    }
}

@Composable
fun GlassSelectionBar(
    count: Int,
    size: Long,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Clean"
) {
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        level = GlassSurfaceLevel.Chrome,
        allowBlur = true,
        shape = RoundedCornerShape(GlassTokens.CardCornerRadius)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$count files · ${Formatters.formatBytes(size)}",
                    style = MonoMetricStyle.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(
                    onClick = onClear,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.w22_clear_selection_80fff),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            GlassButton(
                text = "$label ${Formatters.formatBytes(size)}",
                onClick = onDelete,
                tone = GlassButtonTone.Danger,
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}
