package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.core.configureAppCheck
import com.example.data.settings.AppSettings
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LocalOpenGlobalSearch
import com.example.ui.components.LocalOpenQuickActions
import com.example.ui.components.LocalOpenSettings
import com.example.ui.components.QuickActionsModalSheet
import com.example.ui.nav.*
import com.example.ui.theme.SafaiTheme
import com.example.ui.theme.Spacing
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    companion object {
        const val EXTRA_ROUTE = "route"
        const val LEGACY_EXTRA_ROUTE = "launch_route"

        fun extractRouteFromIntent(intent: Intent?): String? {
            if (intent == null) return null
            return intent.getStringExtra(EXTRA_ROUTE)?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra(LEGACY_EXTRA_ROUTE)?.takeIf { it.isNotBlank() }
        }
    }

    private var pendingRouteState by mutableStateOf<String?>(null)
    private var pendingShareUrisState by mutableStateOf<List<Uri>>(emptyList())
    private var autoOpenSmartCleanState by mutableStateOf(false)
    private var autoFocusSearchState by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )

        val container = (application as SafaiApp).container
        val settingsRepository = container.settingsRepository

        val (recoveredCrash, crashMessage) = SafaiApp.checkAndClearCrashMarker(this)
        if (recoveredCrash) {
            container.diagnosticsLogger.logWarning(
                DiagnosticsSubsystem.STORAGE,
                "Recovered from previous unexpected closure",
                crashMessage
            )
        }

        consumeIncomingIntent(intent)

        setContent {
            val settings by settingsRepository.flow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val windowSizeClass = calculateWindowSizeClass(this)
            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }
            val coroutineScope = rememberCoroutineScope()

            var showQuickActionsSheet by remember { mutableStateOf(false) }
            var crashRecoveryBanner by remember {
                mutableStateOf(
                    if (recoveredCrash) {
                        UiError(
                            subsystem = DiagnosticsSubsystem.STORAGE,
                            title = "Safai Recovered Safely",
                            message = "Your previous session closed unexpectedly. No files were deleted.",
                            detail = crashMessage,
                            canRetry = false
                        )
                    } else null
                )
            }

            val startDest = if (!settings.onboardingDone) Route.Onboarding.path else Route.Home.path

            LaunchedEffect(pendingRouteState, pendingShareUrisState, settings.onboardingDone) {
                if (!settings.onboardingDone) return@LaunchedEffect
                if (pendingShareUrisState.isNotEmpty()) {
                    navController.navigate(Route.PrivateVault.path) {
                        launchSingleTop = true
                    }
                    pendingRouteState = null
                    return@LaunchedEffect
                }
                val route = pendingRouteState
                if (!route.isNullOrBlank()) {
                    when (route) {
                        "smart_clean" -> {
                            autoOpenSmartCleanState = true
                            navController.navigate(Route.Home.path) {
                                launchSingleTop = true
                            }
                        }
                        "home", "scan" -> navController.navigate(Route.Home.path)
                        "clean" -> navController.navigate(Route.Clean.path)
                        "tools" -> navController.navigate(Route.Tools.path)
                        "duplicates" -> navController.navigate(Route.Duplicates.path)
                        "junk" -> navController.navigate(Route.Junk.path)
                        "storage" -> navController.navigate(Route.Storage.path)
                        "recycle_bin" -> navController.navigate(Route.RecycleBin.path)
                        "studio", "sound_studio", "ai_music_studio" -> navController.navigate(Route.AiMusicStudio.path)
                        "social_cleaner" -> navController.navigate(Route.SocialCleaner.path)
                        "compressor" -> navController.navigate(Route.Compressor.path)
                        "photo_audit" -> navController.navigate(Route.PhotoAudit.path)
                        "private_vault", "vault" -> navController.navigate(Route.PrivateVault.path)
                        "apk_inspector" -> navController.navigate(Route.ApkInspector.path)
                        "quick_folders" -> navController.navigate(Route.QuickFolders.path)
                        "cleanup_history" -> navController.navigate(Route.CleanupHistory.path)
                        "smart_rules" -> navController.navigate(Route.SmartRules.path)
                        "settings" -> navController.navigate(Route.Settings.path)
                    }
                    pendingRouteState = null
                }
            }

            CompositionLocalProvider(
                com.example.di.LocalAppContainer provides container,
                LocalWindowWidthSizeClass provides windowSizeClass.widthSizeClass,
                LocalOpenQuickActions provides if (settings.onboardingDone) {
                    { showQuickActionsSheet = true }
                } else null,
                LocalOpenGlobalSearch provides if (settings.onboardingDone) {
                    {
                        autoFocusSearchState = true
                        navController.navigate(Route.Home.path) {
                            popUpTo(Route.Home.path) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                } else null,
                LocalOpenSettings provides if (settings.onboardingDone) {
                    {
                        navController.navigate(Route.Settings.path) {
                            popUpTo(Route.Home.path) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                } else null
            ) {
                SafaiTheme(settings = settings) {
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route

                    AdaptiveScaffold(
                        currentRoute = currentRoute,
                        onNavigateToDestination = { destRoute ->
                            navController.navigate(destRoute) {
                                popUpTo(Route.Home.path) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        snackbarHostState = snackbarHostState
                    ) { innerPadding ->
                        Column {
                            crashRecoveryBanner?.let { err ->
                                ErrorBanner(
                                    error = err,
                                    onRetry = null,
                                    onDismiss = { crashRecoveryBanner = null },
                                    onOpenDiagnostics = {
                                        crashRecoveryBanner = null
                                        navController.navigate(Route.Settings.path) {
                                            popUpTo(Route.Home.path) { saveState = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    modifier = Modifier
                                        .statusBarsPadding()
                                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                                )
                            }
                            SafaiNavHost(
                                navController = navController,
                                startDestination = startDest,
                                snackbarHostState = snackbarHostState,
                                innerPadding = innerPadding,
                                autoOpenSmartClean = autoOpenSmartCleanState,
                                onConsumeAutoSmartClean = { autoOpenSmartCleanState = false },
                                onTriggerSmartClean = {
                                    autoOpenSmartCleanState = true
                                    navController.navigate(Route.Home.path) {
                                        popUpTo(Route.Home.path) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                autoFocusSearch = autoFocusSearchState,
                                onConsumeAutoFocusSearch = { autoFocusSearchState = false },
                                pendingShareUris = pendingShareUrisState,
                                onClearPendingShareUris = { pendingShareUrisState = emptyList() }
                            )
                        }

                        QuickActionsModalSheet(
                            visible = showQuickActionsSheet,
                            currentRoute = currentRoute,
                            settings = settings,
                            onDismiss = { showQuickActionsSheet = false },
                            onNavigateRoute = { dest ->
                                navController.navigate(dest) {
                                    popUpTo(Route.Home.path) { saveState = true }
                                    launchSingleTop = true
                                }
                            },
                            onChangeThemeMode = { mode ->
                                coroutineScope.launch {
                                    settingsRepository.update { it.copy(themeMode = mode) }
                                }
                            },
                            onChangeAccent = { palette ->
                                coroutineScope.launch {
                                    settingsRepository.update { it.copy(accentPalette = palette) }
                                }
                            },
                            onOpenSettings = {
                                navController.navigate(Route.Settings.path) {
                                    popUpTo(Route.Home.path) { saveState = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIncomingIntent(intent)
    }

    private fun consumeIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val extractedUris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> {
                listOfNotNull(
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                )
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.filterNotNull()
                    .orEmpty()
            }
            else -> emptyList()
        }
        if (extractedUris.isNotEmpty()) {
            pendingShareUrisState = extractedUris
        } else {
            extractRouteFromIntent(intent)?.let {
                pendingRouteState = it
            }
        }
    }
}
