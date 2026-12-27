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
import com.example.ui.theme.liquidAmbientBackdrop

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
    TopLevelDestination("clean", R.string.tab_clean, Icons.Rounded.CleaningServices),
    TopLevelDestination("storage", R.string.tab_storage, Icons.Rounded.PieChart),
    TopLevelDestination("tools", R.string.tab_tools, Icons.Rounded.Widgets)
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

    val isTopLevel = currentRoute != null && TOP_LEVEL_DESTINATIONS.any { matchesRoute(currentRoute, it.route) }
    val hasCompactBottomBar = widthClass == WindowWidthSizeClass.Compact && isTopLevel

    CompositionLocalProvider(LocalHasCompactBottomBar provides hasCompactBottomBar) {
        when {
            widthClass == WindowWidthSizeClass.Expanded -> {
                PermanentNavigationDrawer(
                    drawerContent = {
                        com.example.ui.components.GlassNavigationDrawerSheet(
                            destinations = TOP_LEVEL_DESTINATIONS,
                            currentRoute = currentRoute,
                            onNavigateToDestination = onNavigateToDestination
                        )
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
                            containerColor = Color.Transparent,
                            modifier = modifier.liquidAmbientBackdrop()
                        ) { innerPadding ->
                            content(innerPadding)
                        }
                    }
                )
            }
            widthClass == WindowWidthSizeClass.Medium -> {
                Row(modifier = Modifier.fillMaxSize().liquidAmbientBackdrop()) {
                    com.example.ui.components.GlassNavigationRail(
                        destinations = TOP_LEVEL_DESTINATIONS,
                        currentRoute = currentRoute,
                        onNavigateToDestination = onNavigateToDestination
                    )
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
                        containerColor = Color.Transparent,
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
                    containerColor = Color.Transparent,
                    bottomBar = {
                        if (isTopLevel) {
                            com.example.ui.components.GlassNavigationBar(
                                destinations = TOP_LEVEL_DESTINATIONS,
                                currentRoute = currentRoute,
                                onNavigateToDestination = onNavigateToDestination
                            )
                        }
                    },
                    modifier = modifier.fillMaxSize().liquidAmbientBackdrop()
                ) { innerPadding ->
                    content(innerPadding)
                }
            }
        }
    }
}
