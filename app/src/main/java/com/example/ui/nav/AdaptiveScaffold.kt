package com.example.ui.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.Sizes
import com.example.ui.theme.Spacing

val LocalWindowWidthSizeClass = staticCompositionLocalOf { WindowWidthSizeClass.Compact }
val LocalHasCompactBottomBar = staticCompositionLocalOf { false }

fun matchesRoute(currentRoute: String?, targetRoute: String): Boolean {
    if (currentRoute == null) return false
    val c = currentRoute.substringBefore('?').substringBefore('/')
    val t = targetRoute.substringBefore('?').substringBefore('/')
    return c == t
}

data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
)

val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination("home", R.string.tab_home, Icons.Rounded.Home),
    TopLevelDestination("duplicates", R.string.tab_duplicates, Icons.Rounded.ContentCopy),
    TopLevelDestination("junk", R.string.tab_junk, Icons.Rounded.CleaningServices),
    TopLevelDestination("settings", R.string.tab_settings, Icons.Rounded.Settings)
)

@Composable
fun AdaptiveScaffold(
    currentRoute: String?,
    onNavigateToDestination: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val widthClass = LocalWindowWidthSizeClass.current
    val haptic = LocalHapticFeedback.current

    val isTopLevel = currentRoute != null && TOP_LEVEL_DESTINATIONS.any { matchesRoute(currentRoute, it.route) }
    val hasCompactBottomBar = widthClass == WindowWidthSizeClass.Compact && isTopLevel

    CompositionLocalProvider(LocalHasCompactBottomBar provides hasCompactBottomBar) {
        when {
            widthClass == WindowWidthSizeClass.Expanded -> {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(
                            modifier = Modifier.width(Sizes.drawerWidth),
                            drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Spacer(Modifier.height(Spacing.xl))
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.lg),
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
                            TOP_LEVEL_DESTINATIONS.forEach { dest ->
                                NavigationDrawerItem(
                                    icon = { Icon(dest.icon, contentDescription = null) },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    selected = matchesRoute(currentRoute, dest.route),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onNavigateToDestination(dest.route)
                                    },
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    content = {
                        Scaffold(
                            snackbarHost = {
                                SnackbarHost(
                                    hostState = snackbarHostState,
                                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                )
                            },
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            containerColor = MaterialTheme.colorScheme.background,
                            modifier = modifier
                        ) { innerPadding ->
                            content(innerPadding)
                        }
                    }
                )
            }
            widthClass == WindowWidthSizeClass.Medium -> {
                Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    NavigationRail(
                        modifier = Modifier.width(Sizes.railWidth),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Spacer(Modifier.height(Spacing.lg))
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(Sizes.iconLg)
                        )
                        Spacer(Modifier.height(Spacing.xl))
                        TOP_LEVEL_DESTINATIONS.forEach { dest ->
                            NavigationRailItem(
                                icon = { Icon(dest.icon, contentDescription = null) },
                                label = { Text(stringResource(dest.labelRes), fontSize = 11.sp) },
                                selected = matchesRoute(currentRoute, dest.route),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNavigateToDestination(dest.route)
                                }
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(1.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Scaffold(
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            )
                        },
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        containerColor = MaterialTheme.colorScheme.background,
                        modifier = modifier.weight(1f)
                    ) { innerPadding ->
                        content(innerPadding)
                    }
                }
            }
            else -> {
                Scaffold(
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = if (!hasCompactBottomBar) {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            } else {
                                Modifier
                            }
                        )
                    },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (isTopLevel) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                )
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    tonalElevation = 0.dp,
                                    windowInsets = NavigationBarDefaults.windowInsets,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    TOP_LEVEL_DESTINATIONS.forEach { dest ->
                                        val selected = matchesRoute(currentRoute, dest.route)
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onNavigateToDestination(dest.route)
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = dest.icon,
                                                    contentDescription = stringResource(dest.labelRes)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(dest.labelRes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    },
                    modifier = modifier.fillMaxSize()
                ) { innerPadding ->
                    content(innerPadding)
                }
            }
        }
    }
}
