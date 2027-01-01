package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.GlassDialog
import com.example.ui.components.LocalOpenGlobalSearch
import com.example.ui.components.LocalOpenQuickActions
import com.example.ui.components.LocalOpenSettings
import com.example.ui.components.QuickActionsModalSheet
import com.example.ui.nav.*
import com.example.ui.theme.SafaiTheme
import com.example.ui.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.example.core.AppLocaleHelper.wrapContext(newBase))
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val LEGACY_EXTRA_ROUTE = "launch_route"
        private const val STATE_PENDING_ROUTE = "state_pending_route"
        private const val STATE_PENDING_SHARE_URIS = "state_pending_share_uris"
        private const val STATE_AUTO_SMART_CLEAN = "state_auto_smart_clean"
        private const val STATE_AUTO_START_SCAN = "state_auto_start_scan"
        private const val STATE_AUTO_FOCUS_SEARCH = "state_auto_focus_search"

        fun extractRouteFromIntent(intent: Intent?): String? {
            if (intent == null) return null
            return runCatching {
                intent.getStringExtra(EXTRA_ROUTE)?.takeIf { it.isNotBlank() }
                    ?: intent.getStringExtra(LEGACY_EXTRA_ROUTE)?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }

        internal fun extractSharedContentUris(intent: Intent?): Pair<List<Uri>, Int> {
            if (intent == null) return emptyList<Uri>() to 0
            val rawUris = when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                )
                Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )?.filterNotNull().orEmpty()
                else -> emptyList()
            }
            val accepted = rawUris.filter { it.scheme.equals("content", ignoreCase = true) }
            return accepted to (rawUris.size - accepted.size)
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

        if (savedInstanceState != null) {
            pendingRouteState = savedInstanceState.getString(STATE_PENDING_ROUTE)
            pendingShareUrisState = savedInstanceState.getStringArrayList(STATE_PENDING_SHARE_URIS)
                ?.mapNotNull { raw -> runCatching { Uri.parse(raw) }.getOrNull() }
                ?.filter { it.scheme.equals("content", ignoreCase = true) }
                .orEmpty()
            autoOpenSmartCleanState = savedInstanceState.getBoolean(STATE_AUTO_SMART_CLEAN, false)
            autoStartScanState = savedInstanceState.getBoolean(STATE_AUTO_START_SCAN, false)
            autoFocusSearchState = savedInstanceState.getBoolean(STATE_AUTO_FOCUS_SEARCH, false)
        } else {
            consumeIncomingIntent(intent)
        }

        setContent {
            val loadedSettings by settingsRepository.flow.collectAsStateWithLifecycle(initialValue = null)
            val settings = loadedSettings ?: AppSettings()
            val windowSizeClass = calculateWindowSizeClass(this)
            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }
            val coroutineScope = rememberCoroutineScope()

            val scopedDeleteCoordinator = container.scopedDeleteCoordinator
            val pendingScopedDelete by scopedDeleteCoordinator.pendingRequest.collectAsStateWithLifecycle()
            var activeScopedDeleteId by rememberSaveable { mutableLongStateOf(-1L) }
            val scopedDeleteLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                val reqId = activeScopedDeleteId
                if (reqId > 0L) {
                    activeScopedDeleteId = -1L
                    scopedDeleteCoordinator.complete(reqId, result.resultCode == RESULT_OK)
                }
            }
            DisposableEffect(scopedDeleteCoordinator) {
                scopedDeleteCoordinator.setHostAttached(true)
                onDispose {
                    scopedDeleteCoordinator.setHostAttached(false)
                }
            }
            LaunchedEffect(pendingScopedDelete?.id) {
                val request = pendingScopedDelete ?: return@LaunchedEffect
                if (activeScopedDeleteId == request.id) return@LaunchedEffect
                activeScopedDeleteId = request.id
                try {
                    scopedDeleteLauncher.launch(
                        IntentSenderRequest.Builder(request.intentSender).build()
                    )
                } catch (e: Exception) {
                    activeScopedDeleteId = -1L
                    scopedDeleteCoordinator.complete(request.id, false)
                    if (e is CancellationException) throw e
                    container.diagnosticsLogger.logWarning(
                        DiagnosticsSubsystem.TRASH,
                        "Failed to launch system delete confirmation",
                        e.localizedMessage
                    )
                }
            }

            var showQuickActionsSheet by rememberSaveable { mutableStateOf(false) }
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
                when {
                    !settings.onboardingDone -> Route.Onboarding.path
                    !pendingRouteState.isNullOrBlank() || pendingShareUrisState.isNotEmpty() -> Route.Home.path
                    else -> when (settings.startTabRoute) {
                        "clean", "clean_hub" -> Route.Clean.path
                        "storage" -> Route.Storage.path
                        "tools" -> Route.Tools.path
                        "vault" -> Route.PrivateVault.path
                        "duplicates" -> Route.Duplicates.path
                        "screenshots" -> Route.ScreenshotHub.path
                        "history" -> Route.CleanupHistory.path
                        "analyzer" -> Route.MediaAnalyzer.path
                        else -> Route.Home.path
                    }
                }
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
                    var showExitConfirmDialog by remember { mutableStateOf(false) }

                    BackHandler(
                        enabled = settings.onboardingDone &&
                            settings.confirmExitOnBack &&
                            currentRoute == startDest &&
                            !showQuickActionsSheet
                    ) {
                        showExitConfirmDialog = true
                    }

                    if (showExitConfirmDialog) {
                        GlassDialog(
                            onDismissRequest = { showExitConfirmDialog = false },
                            title = stringResource(R.string.hc_exit_confirm_title),
                            text = { Text(stringResource(R.string.hc_exit_confirm_body)) },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        showExitConfirmDialog = false
                                        this@MainActivity.finish()
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.hc_exit_confirm_btn))
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = { showExitConfirmDialog = false },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            }
                        )
                    }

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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PENDING_ROUTE, pendingRouteState)
        outState.putStringArrayList(
            STATE_PENDING_SHARE_URIS,
            ArrayList(pendingShareUrisState.map { it.toString() })
        )
        outState.putBoolean(STATE_AUTO_SMART_CLEAN, autoOpenSmartCleanState)
        outState.putBoolean(STATE_AUTO_START_SCAN, autoStartScanState)
        outState.putBoolean(STATE_AUTO_FOCUS_SEARCH, autoFocusSearchState)
    }

    override fun onDestroy() {
        if (isFinishing) {
            runCatching { (application as? SafaiApp)?.container?.scopedDeleteCoordinator?.cancelPending() }
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIncomingIntent(intent)
    }

    private fun consumeIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val (extractedUris, ignoredCount) = runCatching {
            extractSharedContentUris(intent)
        }.onFailure { err ->
            runCatching {
                (application as? SafaiApp)?.container?.diagnosticsLogger?.logWarning(
                    DiagnosticsSubsystem.INTENT,
                    "Ignored malformed incoming share intent",
                    err.localizedMessage
                )
            }
        }.getOrDefault(emptyList<Uri>() to 0)
        if (ignoredCount > 0) {
            runCatching {
                (application as? SafaiApp)?.container?.diagnosticsLogger?.logWarning(
                    DiagnosticsSubsystem.INTENT,
                    "Ignored $ignoredCount shared URI(s) with unsupported scheme",
                    intent.action
                )
            }
        }
        if (extractedUris.isNotEmpty()) {
            pendingShareUrisState = extractedUris
        } else if (ignoredCount == 0) {
            extractRouteFromIntent(intent)?.let {
                pendingRouteState = it
            }
        }
    }
}
