package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
            return runCatching {
                intent.getStringExtra(EXTRA_ROUTE)?.takeIf { it.isNotBlank() }
                    ?: intent.getStringExtra(LEGACY_EXTRA_ROUTE)?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
    }

    private var pendingRouteState by mutableStateOf<String?>(null)
    private var pendingShareUrisState by mutableStateOf<List<Uri>>(emptyList())
    private var autoOpenSmartCleanState by mutableStateOf(false)
    private var autoStartScanState by mutableStateOf(false)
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
            val loadedSettings by settingsRepository.flow.collectAsStateWithLifecycle(initialValue = null)
            val settings = loadedSettings ?: AppSettings()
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

            if (loadedSettings == null) {
                SafaiTheme(settings = settings) {
                    Box(modifier = Modifier.fillMaxSize())
                }
                return@setContent
            }

            val startDest = remember {
                if (!settings.onboardingDone) Route.Onboarding.path else Route.Home.path
            }

            LaunchedEffect(pendingRouteState, pendingShareUrisState, settings.onboardingDone) {
                if (!settings.onboardingDone) return@LaunchedEffect
                if (pendingShareUrisState.isNotEmpty()) {
                    navController.navigateSafely(Route.PrivateVault.path, popToHomeIfPresent = false)
                    pendingRouteState = null
                    return@LaunchedEffect
                }
                val route = pendingRouteState
                if (!route.isNullOrBlank()) {
                    when (route) {
                        "smart_clean" -> {
                            autoOpenSmartCleanState = true
                            navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true, restore = true)
                        }
                        "home", "scan" -> navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true, restore = true)
                        "clean" -> navController.navigateSafely(Route.Clean.path)
                        "tools" -> navController.navigateSafely(Route.Tools.path)
                        "duplicates" -> navController.navigateSafely(Route.Duplicates.path)
                        "junk" -> navController.navigateSafely(Route.Junk.path)
                        "storage" -> navController.navigateSafely(Route.Storage.path)
                        "recycle_bin" -> navController.navigateSafely(Route.RecycleBin.path)
                        "studio", "sound_studio", "ai_music_studio" -> navController.navigateSafely(Route.AiMusicStudio.path)
                        "social_cleaner" -> navController.navigateSafely(Route.SocialCleaner.path)
                        "compressor" -> navController.navigateSafely(Route.Compressor.path)
                        "photo_audit" -> navController.navigateSafely(Route.PhotoAudit.path)
                        "private_vault", "vault" -> navController.navigateSafely(Route.PrivateVault.path)
                        "apk_inspector" -> navController.navigateSafely(Route.ApkInspector.path)
                        "quick_folders" -> navController.navigateSafely(Route.QuickFolders.path)
                        "cleanup_history" -> navController.navigateSafely(Route.CleanupHistory.path)
                        "smart_rules" -> navController.navigateSafely(Route.SmartRules.path)
                        "settings" -> navController.navigateSafely(Route.Settings.path)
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
                        navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true, restore = true)
                    }
                } else null,
                LocalOpenSettings provides if (settings.onboardingDone) {
                    {
                        navController.navigateSafely(Route.Settings.path, popToHomeIfPresent = true, restore = true)
                    }
                } else null
            ) {
                SafaiTheme(settings = settings) {
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route

                    AdaptiveScaffold(
                        currentRoute = currentRoute,
                        onNavigateToDestination = { destRoute ->
                            navController.navigateSafely(destRoute, popToHomeIfPresent = true, restore = true)
                        },
                        snackbarHostState = snackbarHostState
                    ) { innerPadding ->
                        Column(modifier = Modifier.fillMaxSize()) {
                            crashRecoveryBanner?.let { err ->
                                ErrorBanner(
                                    error = err,
                                    onRetry = null,
                                    onDismiss = { crashRecoveryBanner = null },
                                    onOpenDiagnostics = {
                                        crashRecoveryBanner = null
                                        navController.navigateSafely(Route.Settings.path, popToHomeIfPresent = true)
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
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                autoOpenSmartClean = autoOpenSmartCleanState,
                                onConsumeAutoSmartClean = { autoOpenSmartCleanState = false },
                                autoStartScan = autoStartScanState,
                                onConsumeAutoStartScan = { autoStartScanState = false },
                                onTriggerAutoScan = { autoStartScanState = true },
                                onTriggerSmartClean = {
                                    autoOpenSmartCleanState = true
                                    navController.navigateSafely(Route.Home.path, popToHomeIfPresent = true, restore = true)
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
                                navController.navigateSafely(dest, popToHomeIfPresent = true)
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
                                navController.navigateSafely(Route.Settings.path, popToHomeIfPresent = true)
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
        val extractedUris: List<Uri> = runCatching {
            when (intent.action) {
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
        }.onFailure { err ->
            runCatching {
                (application as? SafaiApp)?.container?.diagnosticsLogger?.logWarning(
                    DiagnosticsSubsystem.INTENT,
                    "Ignored malformed incoming share intent",
                    err.localizedMessage
                )
            }
        }.getOrDefault(emptyList())
        if (extractedUris.isNotEmpty()) {
            pendingShareUrisState = extractedUris
        } else {
            extractRouteFromIntent(intent)?.let {
                pendingRouteState = it
            }
        }
    }
}
