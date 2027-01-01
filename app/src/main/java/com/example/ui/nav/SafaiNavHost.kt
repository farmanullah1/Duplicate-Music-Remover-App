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
import com.example.ui.folders.SafeFolderOrganizerScreen
import com.example.ui.history.CleanupHistoryScreen
import com.example.ui.home.HomeScreen
import com.example.ui.inspector.ApkInspectorScreen
import com.example.ui.inspector.CorruptMediaScreen
import com.example.ui.privacy.ExifPrivacyCleanerScreen
import com.example.ui.junk.JunkScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.recyclebin.RecycleBinScreen
import com.example.ui.rules.SmartCleanRulesScreen
import com.example.ui.screens.AiMusicStudioScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.social.SocialCleanerScreen
import com.example.ui.storage.StorageScreen
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Motion
import com.example.ui.tools.ToolsHubScreen
import com.example.ui.vault.PrivateVaultScreen
import kotlinx.coroutines.launch

internal fun NavHostController.navigateSafely(
    route: String,
    popToHomeIfPresent: Boolean = false,
    restore: Boolean = false
) {
    runCatching {
        val hasHome = popToHomeIfPresent && runCatching { getBackStackEntry(Route.Home.path) }.isSuccess
        navigate(route) {
            if (hasHome) {
                popUpTo(Route.Home.path) { saveState = restore }
            }
            launchSingleTop = true
            if (restore && hasHome) {
                restoreState = true
            }
        }
    }
}

@Composable
fun SafaiNavHost(
    navController: NavHostController,
    startDestination: String,
    snackbarHostState: SnackbarHostState,
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
    autoOpenSmartClean: Boolean = false,
    onConsumeAutoSmartClean: () -> Unit = {},
    autoStartScan: Boolean = false,
    onConsumeAutoStartScan: () -> Unit = {},
    onTriggerAutoScan: () -> Unit = {},
    onTriggerSmartClean: () -> Unit = {},
    autoFocusSearch: Boolean = false,
    onConsumeAutoFocusSearch: () -> Unit = {},
    pendingShareUris: List<android.net.Uri> = emptyList(),
    onClearPendingShareUris: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val pendingCompressorPaths = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<Set<String>>(emptySet())
    }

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
        navController.navigateSafely(Route.Settings.path, popToHomeIfPresent = true, restore = true)
    }

    val reduceMotion = LocalReduceMotion.current
    val enterDur = com.example.ui.theme.rememberScaledDuration(Motion.Medium)
    val shortDur = com.example.ui.theme.rememberScaledDuration(Motion.Short)
    val popEnterDur = com.example.ui.theme.rememberScaledDuration(240)

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            if (reduceMotion) EnterTransition.None
            else fadeIn(tween(enterDur)) + slideInHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow,
                    visibilityThreshold = IntOffset.VisibilityThreshold
                )
            ) { it / 14 }
        },
        exitTransition = {
            if (reduceMotion) ExitTransition.None
            else fadeOut(tween(shortDur))
        },
        popEnterTransition = {
            if (reduceMotion) EnterTransition.None
            else fadeIn(tween(popEnterDur)) + scaleIn(initialScale = 0.97f, animationSpec = tween(popEnterDur))
        },
        popExitTransition = {
            if (reduceMotion) ExitTransition.None
            else fadeOut(tween(shortDur)) + scaleOut(targetScale = 0.95f, animationSpec = tween(shortDur)) + slideOutHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessMedium,
                    visibilityThreshold = IntOffset.VisibilityThreshold
                )
            ) { it / 14 }
        },
        modifier = modifier.padding(innerPadding)
    ) {
        composable(Route.Onboarding.path) {
            OnboardingScreen(
                onFinished = { startScan ->
                    if (startScan) {
                        onTriggerAutoScan()
                    }
                    runCatching {
                        navController.navigate(Route.Home.path) {
                            popUpTo(Route.Onboarding.path) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        composable(Route.Home.path) {
            HomeScreen(
                onNavigateToDuplicates = { cat ->
                    if (cat != null) navController.navigateSafely("duplicates?category=$cat")
                    else navController.navigateSafely(Route.Duplicates.path)
                },
                onNavigateToExactDuplicates = {
                    navController.navigateSafely("duplicates?matchType=EXACT_CONTENT")
                },
                onNavigateToJunk = { navController.navigateSafely(Route.Junk.path) },
                onNavigateToStorage = { navController.navigateSafely(Route.Storage.path) },
                onNavigateToRecycleBin = { navController.navigateSafely(Route.RecycleBin.path) },
                onNavigateToStudio = { navController.navigateSafely(Route.AiMusicStudio.path) },
                onNavigateToCompressor = { navController.navigateSafely(Route.Compressor.path) },
                onNavigateToSocialCleaner = { navController.navigateSafely(Route.SocialCleaner.path) },
                onNavigateToPhotoAudit = { navController.navigateSafely(Route.PhotoAudit.path) },
                onNavigateToPrivateVault = { navController.navigateSafely(Route.PrivateVault.path) },
                onNavigateToApkInspector = { navController.navigateSafely(Route.ApkInspector.path) },
                onNavigateToQuickFolders = { navController.navigateSafely(Route.QuickFolders.path) },
                onNavigateToRoute = { route -> navController.navigateSafely(route.path) },
                onOpenDiagnostics = { navigateToSettings() },
                autoOpenSmartClean = autoOpenSmartClean,
                onConsumeAutoSmartClean = onConsumeAutoSmartClean,
                autoStartScan = autoStartScan,
                onConsumeAutoStartScan = onConsumeAutoStartScan,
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
                    if (cat != null) navController.navigateSafely("duplicates?category=$cat")
                    else navController.navigateSafely(Route.Duplicates.path)
                },
                onNavigateToPhotoAudit = { navController.navigateSafely(Route.PhotoAudit.path) },
                onNavigateToJunk = { navController.navigateSafely(Route.Junk.path) },
                onNavigateToQuickFolders = { navController.navigateSafely(Route.QuickFolders.path) },
                onNavigateToSocialCleaner = { navController.navigateSafely(Route.SocialCleaner.path) },
                onNavigateToApkInspector = { navController.navigateSafely(Route.ApkInspector.path) },
                onNavigateToScan = {
                    navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true, restore = true)
                }
            )
        }

        composable(Route.Tools.path) {
            ToolsHubScreen(
                onNavigateToPrivateVault = { navController.navigateSafely(Route.PrivateVault.path) },
                onNavigateToCompressor = { navController.navigateSafely(Route.Compressor.path) },
                onNavigateToStudio = { navController.navigateSafely(Route.AiMusicStudio.path) },
                onNavigateToRecycleBin = { navController.navigateSafely(Route.RecycleBin.path) },
                onNavigateToSmartRules = { navController.navigateSafely(Route.SmartRules.path) },
                onNavigateToCleanupHistory = { navController.navigateSafely(Route.CleanupHistory.path) },
                onNavigateToCorruptMedia = { navController.navigateSafely(Route.CorruptMedia.path) },
                onNavigateToFolderOrganizer = { navController.navigateSafely(Route.FolderOrganizer.path) },
                onNavigateToExifCleaner = { navController.navigateSafely(Route.ExifCleaner.path) },
                onNavigateToScreenshotHub = { navController.navigateSafely(Route.ScreenshotHub.path) },
                onNavigateToMediaAnalyzer = { navController.navigateSafely(Route.MediaAnalyzer.path) },
                onNavigateToRoute = { route -> navController.navigateSafely(route.path) },
                onNavigateToSettings = { navigateToSettings() }
            )
        }

        composable(
            route = "duplicates?category={category}&matchType={matchType}",
            arguments = listOf(
                navArgument("category") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("matchType") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val cat = backStackEntry.arguments?.getString("category")
            val matchType = backStackEntry.arguments?.getString("matchType")
            DuplicatesScreen(
                initialCategory = cat,
                initialMatchType = matchType,
                onNavigateToCompare = { groupId ->
                    navController.navigateSafely(Route.Compare.go(groupId))
                },
                onNavigateToScan = { navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true) },
                onOpenHistory = { navController.navigateSafely(Route.CleanupHistory.path) },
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
                        navController.navigateSafely(Route.Duplicates.path, popToHomeIfPresent = true)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.Compressor.path) {
            val preselect = androidx.compose.runtime.remember { pendingCompressorPaths.value }
            androidx.compose.runtime.LaunchedEffect(Unit) { pendingCompressorPaths.value = emptySet() }
            com.example.ui.compress.MediaCompressorScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) },
                initialPreselectedPaths = preselect,
                onOpenAnalyzer = { navController.navigateSafely(Route.MediaAnalyzer.path) }
            )
        }

        composable(Route.ScreenshotHub.path) {
            com.example.ui.screenshots.ScreenshotHubScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Tools.path, popToHomeIfPresent = true)
                    }
                },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.MediaAnalyzer.path) {
            com.example.ui.analyzer.MediaAnalyzerScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Tools.path, popToHomeIfPresent = true)
                    }
                },
                onQueueInCompressor = { paths ->
                    pendingCompressorPaths.value = paths.toSet()
                    navController.navigateSafely(Route.Compressor.path)
                },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.AiMusicStudio.path) {
            AiMusicStudioScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
                    }
                },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.SocialCleaner.path) {
            SocialCleanerScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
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
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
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
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
                    }
                },
                onNavigateToScan = { navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.PrivateVault.path) {
            PrivateVaultScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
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
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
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
                onNavigateToApkInspector = { navController.navigateSafely(Route.ApkInspector.path) },
                onNavigateToQuickFolders = { navController.navigateSafely(Route.QuickFolders.path) },
                onOpenDiagnostics = { navigateToSettings() }
            )
        }

        composable(Route.Storage.path) {
            StorageScreen(
                onNavigateBack = null,
                onNavigateToCompressor = { navController.navigateSafely(Route.Compressor.path) },
                onNavigateToDuplicates = { cat ->
                    if (cat != null) navController.navigateSafely("duplicates?category=$cat")
                    else navController.navigateSafely(Route.Duplicates.path)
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
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
                    }
                },
                onOpenHistory = { navController.navigateSafely(Route.CleanupHistory.path) },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.CleanupHistory.path) {
            CleanupHistoryScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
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
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
                    }
                },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.CorruptMedia.path) {
            CorruptMediaScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Tools.path, popToHomeIfPresent = true)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.FolderOrganizer.path) {
            SafeFolderOrganizerScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Tools.path, popToHomeIfPresent = true)
                    }
                },
                onShowSnackbar = { showSnackbar(it) }
            )
        }

        composable(Route.ExifCleaner.path) {
            ExifPrivacyCleanerScreen(
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Tools.path, popToHomeIfPresent = true)
                    }
                },
                onOpenDiagnostics = { navigateToSettings() },
                onShowSnackbar = { showSnackbar(it) },
                onShowSnackbarWithAction = { msg, act, fn -> showSnackbarWithAction(msg, act, fn) }
            )
        }

        composable(Route.Settings.path) {
            SettingsScreen(
                onShowSnackbar = { showSnackbar(it) },
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true)
                    }
                }
            )
        }
    }
}
