package com.example.ui.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.core.UiError
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.*
import com.example.ui.theme.*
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
    var intentError by remember { mutableStateOf<UiError?>(null) }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        storageMode = StorageAccess.mode(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                storageMode = StorageAccess.mode(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    OnboardingPagerContent(
        storageMode = storageMode,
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
    intentError: UiError? = null,
    onDismissError: () -> Unit = {},
    onGrantAllFiles: () -> Unit = {},
    onGrantMedia: () -> Unit = {},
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
                    text = "Step ${pagerState.currentPage + 1} of 4",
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
                        Text("Skip")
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
                        onGrantAllFiles = onGrantAllFiles,
                        onGrantMedia = onGrantMedia,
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

@Composable
private fun OnboardingWelcomePage(onNext: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ProgressRing(
                    progress = 0.78f,
                    segments = listOf(
                        0.34f to MaterialTheme.colorScheme.primary,
                        0.26f to CatImage,
                        0.18f to Gold400
                    ),
                    modifier = Modifier.size(112.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Safai storage organizer",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = stringResource(R.string.onboarding_welcome_title),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.onboarding_welcome_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                BenefitRow(
                    icon = Icons.Rounded.ContentCopy,
                    title = "Smart Duplicate Removal",
                    desc = "Find identical music, photos, videos, and documents offline with zero accidental data loss."
                )
                BenefitRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Safe Recycle Bin",
                    desc = "30-day protection window. Restore files anytime if you change your mind."
                )
                BenefitRow(
                    icon = Icons.Rounded.Lock,
                    title = "Private Biometric Vault",
                    desc = "Keep sensitive media encrypted locally with biometric or disguised keypad unlock."
                )
            }
        }

        Spacer(Modifier.height(Spacing.md))

        PrimaryButton(
            text = stringResource(R.string.onboarding_get_started),
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_next_btn")
        )
    }
}

private data class DemoClutterCategory(
    val id: String,
    val title: String,
    val detail: String,
    val bytes: Long
)

@Composable
private fun OnboardingInteractivePreviewPage(onNext: () -> Unit) {
    val demoCategories = remember {
        listOf(
            DemoClutterCategory("caches", "Temp & Orphaned Caches", "Leftover thumbnails & stale logs", 420_000_000L),
            DemoClutterCategory("apks", "Superseded Installers", "Old APK builds & downloads", 680_000_000L),
            DemoClutterCategory("bursts", "Blurry Burst & Receipts", "Auto-detected clutter & near-dupes", 540_000_000L)
        )
    }
    var selectedIds by remember { mutableStateOf(setOf("caches", "apks", "bursts")) }
    val estimatedBytes = demoCategories.filter { it.id in selectedIds }.sumOf { it.bytes }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = "Try Smart Clean Preview",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Toggle clutter categories below to preview how Safai safely stages waste into your Recycle Bin before deletion.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SafaiCard(
                tonal = true,
                modifier = Modifier.testTag("onboarding_demo_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sample Preview Estimate",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    SafetyBadgeChip(
                        text = "Illustrative demo",
                        icon = Icons.Rounded.AutoAwesome,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                AnimatedCounterText(
                    value = estimatedBytes,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("onboarding_demo_total")
                )
                Spacer(Modifier.height(Spacing.xs))
                GlassProgressIndicator(
                    progress = (estimatedBytes.toFloat() / 1_640_000_000f).coerceIn(0f, 1f),
                    height = 8.dp
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                demoCategories.forEachIndexed { index, cat ->
                    val checked = cat.id in selectedIds
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.CardCornerRadius),
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(GlassTokens.CardCornerRadius))
                            .clickable {
                                selectedIds = if (checked) selectedIds - cat.id else selectedIds + cat.id
                            }
                            .testTag("onboarding_demo_toggle_$index")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedIds = if (isChecked) selectedIds + cat.id else selectedIds - cat.id
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cat.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = cat.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = Formatters.formatBytes(cat.bytes),
                                style = MonoMetricStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        PrimaryButton(
            text = "Continue",
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_preview_continue_btn")
        )
    }
}

@Composable
private fun BenefitRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, tint = MaterialTheme.colorScheme.primary, size = 44.dp)
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OnboardingPermissionsPage(
    storageMode: StorageAccess.Mode,
    onGrantAllFiles: () -> Unit,
    onGrantMedia: () -> Unit,
    onNext: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Storage Access",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = "Safai runs locally on your device. Select how much access to grant so Safai can audit duplicates and junk.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.lg))

            // Card A: Full access
            SafaiCard(
                tonal = storageMode == StorageAccess.Mode.FULL,
                onClick = onGrantAllFiles
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Full access (Recommended)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (storageMode == StorageAccess.Mode.FULL) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = Success)
                            }
                        }
                        Text(
                            text = "Scan photos, videos, music, documents, archives, APKs, and temporary junk files.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))

            // Card B: Media only
            SafaiCard(
                tonal = storageMode == StorageAccess.Mode.MEDIA_ONLY,
                onClick = onGrantMedia
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Media only",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (storageMode == StorageAccess.Mode.MEDIA_ONLY) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = Success)
                            }
                        }
                        Text(
                            text = "Access photos, videos, and music only. Documents and junk cleaner will be disabled.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        Column(modifier = Modifier.fillMaxWidth()) {
            PrimaryButton(
                text = "Continue",
                onClick = onNext,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_perms_continue_btn")
            )
            TextButton(
                onClick = onNext,
                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 48.dp)
            ) {
                Text("Skip for now", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun OnboardingReadyPage(
    cleanupReminder: Boolean,
    weeklyDigestEnabled: Boolean,
    onToggleReminder: (Boolean) -> Unit,
    onToggleWeeklyDigest: (Boolean) -> Unit,
    onFinish: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(Spacing.sm))
            IconBadge(
                icon = Icons.Rounded.Verified,
                tint = Success,
                size = 64.dp
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = "You're all set!",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = "Safai is ready to keep your phone tidy, track your weekly savings streak, and alert you when waste builds up.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(Spacing.lg))

            SafaiCard(tonal = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Weekly Cleanup Digest",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Get a weekly summary of reclaimable clutter and keep your cleanup streak active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = weeklyDigestEnabled,
                        onCheckedChange = onToggleWeeklyDigest,
                        modifier = Modifier.testTag("onboarding_digest_switch")
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.sm))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Monthly cleanup reminder",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Receive a gentle nudge once a month to clear accumulated duplicates and junk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = cleanupReminder,
                        onCheckedChange = onToggleReminder,
                        modifier = Modifier.testTag("onboarding_reminder_switch")
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            PrimaryButton(
                text = "Scan Now",
                onClick = { onFinish(true) },
                icon = Icons.Rounded.Radar,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_finish_scan_btn")
            )
            GlassButton(
                text = "Go to Home",
                onClick = { onFinish(false) },
                tone = GlassButtonTone.Tonal,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_finish_home_btn")
            )
        }
    }
}
