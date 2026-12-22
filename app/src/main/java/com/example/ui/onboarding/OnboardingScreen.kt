package com.example.ui.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.DiagnosticsSubsystem
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.core.UiError
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.ErrorBanner
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    onFinished: (Boolean) -> Unit,
    viewModel: OnboardingViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory { OnboardingViewModel(c.settingsRepository) })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var storageMode by remember { mutableStateOf(StorageAccess.mode(context)) }
    var safGrantCount by remember { mutableStateOf(StorageAccess.persistedSafGrants(context).size) }
    var intentError by remember { mutableStateOf<UiError?>(null) }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        storageMode = StorageAccess.mode(context)
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val saved = StorageAccess.persistTreeGrant(context, uri)
            safGrantCount = StorageAccess.persistedSafGrants(context).size
            if (!saved) {
                intentError = UiError(
                    subsystem = DiagnosticsSubsystem.PERMISSIONS,
                    title = context.getString(R.string.onboarding_saf_folder_failed),
                    message = context.getString(R.string.onboarding_saf_folder_failed_desc),
                    canRetry = false
                )
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                storageMode = StorageAccess.mode(context)
                safGrantCount = StorageAccess.persistedSafGrants(context).size
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    OnboardingPagerContent(
        storageMode = storageMode,
        safGrantCount = safGrantCount,
        cleanupReminder = settings.cleanupReminder,
        weeklyDigestEnabled = settings.weeklyDigestEnabled,
        intentError = intentError,
        onDismissError = { intentError = null },
        onGrantAllFiles = {
            val outcome = SafeFileActions.openSystemIntent(
                context = context,
                primaryIntent = StorageAccess.allFilesIntent(context),
                fallbackIntent = StorageAccess.appDetailsIntent(context),
                diagnostics = appContainer.diagnosticsLogger,
                errorMessage = "Could not open storage access settings"
            )
            if (!outcome.success && outcome.message != null) {
                intentError = UiError(
                    subsystem = DiagnosticsSubsystem.PERMISSIONS,
                    title = "Settings Unavailable",
                    message = outcome.message,
                    canRetry = false
                )
            }
        },
        onGrantMedia = {
            mediaPermissionLauncher.launch(StorageAccess.mediaPermissions())
        },
        onPickSafFolder = {
            safFolderLauncher.launch(null)
        },
        onToggleReminder = { viewModel.setCleanupReminder(it) },
        onToggleWeeklyDigest = { viewModel.setWeeklyDigestEnabled(it) },
        onFinish = { startScan ->
            viewModel.finishOnboarding(startScan)
            onFinished(startScan)
        }
    )
}

@Composable
fun OnboardingPagerContent(
    storageMode: StorageAccess.Mode,
    cleanupReminder: Boolean,
    weeklyDigestEnabled: Boolean,
    safGrantCount: Int = 0,
    intentError: UiError? = null,
    onDismissError: () -> Unit = {},
    onGrantAllFiles: () -> Unit = {},
    onGrantMedia: () -> Unit = {},
    onPickSafFolder: () -> Unit = {},
    onToggleReminder: (Boolean) -> Unit = {},
    onToggleWeeklyDigest: (Boolean) -> Unit = {},
    onFinish: (Boolean) -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 4 })
    val reduceMotion = LocalReduceMotion.current
    val goToPage: (Int) -> Unit = { target ->
        coroutineScope.launch {
            if (reduceMotion) pagerState.scrollToPage(target)
            else pagerState.animateScrollToPage(target)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.onboarding_step_of, pagerState.currentPage + 1),
                    style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (pagerState.currentPage < 3) {
                    TextButton(
                        onClick = { goToPage(3) },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_skip_btn")
                    ) {
                        Text(stringResource(R.string.action_skip))
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
            }

            AnimatedVisibility(visible = intentError != null) {
                intentError?.let { err ->
                    ErrorBanner(
                        error = err,
                        onRetry = null,
                        onDismiss = onDismissError,
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> OnboardingWelcomePage(
                        onNext = { goToPage(1) }
                    )
                    1 -> OnboardingInteractivePreviewPage(
                        onNext = { goToPage(2) }
                    )
                    2 -> OnboardingPermissionsPage(
                        storageMode = storageMode,
                        safGrantCount = safGrantCount,
                        onGrantAllFiles = onGrantAllFiles,
                        onGrantMedia = onGrantMedia,
                        onPickSafFolder = onPickSafFolder,
                        onNext = { goToPage(3) }
                    )
                    3 -> OnboardingReadyPage(
                        cleanupReminder = cleanupReminder,
                        weeklyDigestEnabled = weeklyDigestEnabled,
                        onToggleReminder = onToggleReminder,
                        onToggleWeeklyDigest = onToggleWeeklyDigest,
                        onFinish = onFinish
                    )
                }
            }

            // Pager Indicator dots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.xl),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { index ->
                    val isSelected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(if (isSelected) 10.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }
        }
    }
}
