package com.example.ui.nav

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.ui.audit.PhotoAuditScreen
import com.example.ui.clean.CleanHubScreen
import com.example.ui.duplicates.CompareScreen
import com.example.ui.duplicates.DuplicatesScreen
import com.example.ui.folders.QuickFolderCleanerScreen
import com.example.ui.history.CleanupHistoryScreen
import com.example.ui.home.HomeScreen
import com.example.ui.inspector.ApkInspectorScreen
import com.example.ui.junk.JunkScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.recyclebin.RecycleBinScreen
import com.example.ui.rules.SmartCleanRulesScreen
import com.example.ui.screens.AiMusicStudioScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.social.SocialCleanerScreen
import com.example.ui.storage.StorageScreen
import com.example.ui.tools.ToolsHubScreen
import com.example.ui.vault.PrivateVaultScreen
import kotlinx.coroutines.launch

@Composable
fun SafaiNavHost(
    navController: NavHostController,
    startDestination: String,
    snackbarHostState: SnackbarHostState,
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
    autoOpenSmartClean: Boolean = false,
    onConsumeAutoSmartClean: () -> Unit = {},
    onTriggerSmartClean: () -> Unit = {},
    autoFocusSearch: Boolean = false,
    onConsumeAutoFocusSearch: () -> Unit = {},
    pendingShareUris: List<android.net.Uri> = emptyList(),
    onClearPendingShareUris: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()

    fun showSnackbar(message: String) {
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    fun showSnackbarWithAction(message: String, actionLabel: String, onAction: () -> Unit) {
        coroutineScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                onAction()
            }
        }
    }

    fun navigateToSettings() {
        navController.navigate(Route.Settings.path) {
            popUpTo(Route.Home.path) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            fadeIn(tween(260)) + slideInHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow,
                    visibilityThreshold = IntOffset.VisibilityThreshold
                )
            ) { it / 12 }
        },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = {
            fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240))
        },
        popExitTransition = {
            fadeOut(tween(180)) + scaleOut(targetScale = 0.92f, animationSpec = tween(180)) + slideOutHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessMedium,
                    visibilityThreshold = IntOffset.VisibilityThreshold
                )
            ) { it / 12 }
        },
        modifier = modifier.padding(innerPadding)
    ) {
        composable(Route.Onboarding.path) {
            OnboardingScreen(
                onFinished = { startScan ->
                    navController.navigate(Route.Home.path) {
                        popUpTo(Route.Onboarding.path) { inclusive = true }
                    }
                }
            )
        }

        composable(Route.Home.path) {
            HomeScreen(
                onNavigateToDuplicates = { cat ->
                    if (cat != null) navController.navigate("duplicates?category=$cat")
                    else navController.navigate(Route.Duplicates.path)
                },
                onNavigateToJunk = { navController.navigate(Route.Junk.path) },
                onNavigateToStorage = { navController.navigate(Route.Storage.path) },
                onNavigateToRecycleBin = { navController.navigate(Route.RecycleBin.path) },
                onNavigateToStudio = { navController.navigate(Route.AiMusicStudio.path) },
                onNavigateToCompressor = { navController.navigate(Route.Compressor.path) },
                onNavigateToSocialCleaner = { navController.navigate(Route.SocialCleaner.path) },
                onNavigateToPhotoAudit = { navController.navigate(Route.PhotoAudit.path) },
                onNavigateToPrivateVault = { navController.navigate(Route.PrivateVault.path) },
                onNavigateToApkInspector = { navController.navigate(Route.ApkInspector.path) },
                onNavigateToQuickFolders = { navController.navigate(Route.QuickFolders.path) },
                onNavigateToRoute = { route -> navController.navigate(route.path) },
                onOpenDiagnostics = { navigateToSettings() },
                autoOpenSmartClean = autoOpenSmartClean,
                onConsumeAutoSmartClean = onConsumeAutoSmartClean,
                autoFocusSearch = autoFocusSearch,
                onConsumeAutoFocusSearch = onConsumeAutoFocusSearch,
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.Clean.path) {
            CleanHubScreen(
                onSmartClean = onTriggerSmartClean,
                onNavigateToDuplicates = { cat ->
                    if (cat != null) navController.navigate("duplicates?category=$cat")
                    else navController.navigate(Route.Duplicates.path)
                },
                onNavigateToPhotoAudit = { navController.navigate(Route.PhotoAudit.path) },
                onNavigateToJunk = { navController.navigate(Route.Junk.path) },
                onNavigateToQuickFolders = { navController.navigate(Route.QuickFolders.path) },
                onNavigateToSocialCleaner = { navController.navigate(Route.SocialCleaner.path) },
                onNavigateToApkInspector = { navController.navigate(Route.ApkInspector.path) },
                onNavigateToScan = {
                    navController.navigate(Route.Home.path) {
                        popUpTo(Route.Home.path) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        composable(Route.Tools.path) {
            ToolsHubScreen(
                onNavigateToPrivateVault = { navController.navigate(Route.PrivateVault.path) },
                onNavigateToCompressor = { navController.navigate(Route.Compressor.path) },
                onNavigateToStudio = { navController.navigate(Route.AiMusicStudio.path) },
                onNavigateToRecycleBin = { navController.navigate(Route.RecycleBin.path) },
                onNavigateToSmartRules = { navController.navigate(Route.SmartRules.path) },
                onNavigateToCleanupHistory = { navController.navigate(Route.CleanupHistory.path) },
                onNavigateToSettings = { navigateToSettings() }
            )
        }

        composable(
            route = "duplicates?category={category}",
            arguments = listOf(navArgument("category") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            })
        ) { backStackEntry ->
            val cat = backStackEntry.arguments?.getString("category")
            DuplicatesScreen(
                initialCategory = cat,
                onNavigateToCompare = { groupId ->
                    navController.navigate(Route.Compare.go(groupId))
                },
                onNavigateToScan = { navController.navigate(Route.Home.path) },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(
            route = Route.Compare().path,
            arguments = listOf(navArgument("groupId") { type = NavType.StringType })
        ) { backStackEntry ->
            val groupId = backStackEntry.arguments?.getString("groupId")?.toLongOrNull() ?: -1L
            CompareScreen(
                groupId = groupId,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Duplicates.path) {
                            popUpTo(Route.Home.path)
                        }
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.Compressor.path) {
            com.example.ui.compress.MediaCompressorScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.AiMusicStudio.path) {
            AiMusicStudioScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.SocialCleaner.path) {
            SocialCleanerScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.QuickFolders.path) {
            QuickFolderCleanerScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.PhotoAudit.path) {
            PhotoAuditScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onNavigateToScan = { navController.navigate(Route.Home.path) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.PrivateVault.path) {
            PrivateVaultScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) },
                pendingShareUris = pendingShareUris,
                onClearPendingShareUris = onClearPendingShareUris
            )
        }

        composable(Route.ApkInspector.path) {
            ApkInspectorScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.Junk.path) {
            JunkScreen(
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) },
                onNavigateToApkInspector = { navController.navigate(Route.ApkInspector.path) },
                onNavigateToQuickFolders = { navController.navigate(Route.QuickFolders.path) },
                onOpenDiagnostics = { navigateToSettings() }
            )
        }

        composable(Route.Storage.path) {
            StorageScreen(
                onNavigateBack = null,
                onNavigateToCompressor = { navController.navigate(Route.Compressor.path) },
                onNavigateToDuplicates = { cat ->
                    if (cat != null) navController.navigate("duplicates?category=$cat")
                    else navController.navigate(Route.Duplicates.path)
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.RecycleBin.path) {
            RecycleBinScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onOpenHistory = { navController.navigate(Route.CleanupHistory.path) },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.CleanupHistory.path) {
            CleanupHistoryScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.SmartRules.path) {
            SmartCleanRulesScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.Settings.path) {
            SettingsScreen(
                onShowSnackbar = { showSnackbar(it) },
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Route.Home.path)
                    }
                }
            )
        }
    }
}
