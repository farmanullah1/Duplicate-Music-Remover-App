package com.example.ui.social

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.social.SocialCategory
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.EmptyState
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics
import java.io.File

@Composable
fun SocialCleanerScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShowSnackbarWithAction: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowSnackbar(msg) },
    onOpenDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SocialCleanerViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            SocialCleanerViewModel(
                scanner = c.socialMediaScanner,
                recycleBinManager = c.recycleBinManager,
                statsRepository = c.statsRepository,
                trashUseCase = c.trashUseCase,
                diagnostics = c.diagnosticsLogger,
                safeCleanupUseCase = c.safeCleanupUseCase
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val haptics = rememberSafaiHaptics()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    var categoryToPurge by remember { mutableStateOf<SocialCategory?>(null) }
    var expandedCategory by remember { mutableStateOf<SocialCategory?>(null) }
    var guardReport by remember { mutableStateOf<HealthGuardReport?>(null) }
    var playingVoicePath by remember { mutableStateOf<String?>(null) }
    var isVoicePlaying by remember { mutableStateOf(false) }

    val voicePlayer = remember(context) {
        runCatching { ExoPlayer.Builder(context).build() }.getOrNull()
    }
    DisposableEffect(voicePlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isVoicePlaying = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isVoicePlaying = false
                    playingVoicePath = null
                }
            }
        }
        voicePlayer?.addListener(listener)
        onDispose {
            voicePlayer?.removeListener(listener)
            voicePlayer?.release()
        }
    }

    fun toggleVoicePlayback(file: File) {
        if (!file.exists() || !file.isFile) {
            onShowSnackbar("Voice note no longer exists on storage: ${file.name}")
            if (playingVoicePath == file.absolutePath) {
                playingVoicePath = null
                isVoicePlaying = false
            }
            return
        }
        val player = voicePlayer
        if (player == null) {
            val outcome = SafeFileActions.openFile(context, file, "audio/*", appContainer.diagnosticsLogger)
            if (!outcome.success && outcome.message != null) onShowSnackbar(outcome.message)
            return
        }
        runCatching {
            if (playingVoicePath == file.absolutePath) {
                if (player.isPlaying) {
                    player.pause()
                } else {
                    player.play()
                }
            } else {
                playingVoicePath = file.absolutePath
                player.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
                player.prepare()
                player.play()
            }
        }.onFailure { err ->
            playingVoicePath = null
            isVoicePlaying = false
            appContainer.diagnosticsLogger.logError(com.example.core.DiagnosticsSubsystem.INTENT, "Voice note playback failed", err)
            val outcome = SafeFileActions.openFile(context, file, "audio/*", appContainer.diagnosticsLogger)
            if (!outcome.success) {
                onShowSnackbar(outcome.message ?: "Unable to play ${file.name}")
            }
        }
    }

    fun requestScan() {
        val report = PermissionHealthGuard.inspect(context)
        if (report.level == HealthGuardLevel.READY) {
            viewModel.scan()
        } else {
            guardReport = report
        }
    }

    LaunchedEffect(Unit) {
        if (uiState.result == null && !uiState.isScanning) {
            requestScan()
        }
    }

    BackHandler {
        if (expandedCategory != null) {
            expandedCategory = null
        } else {
            onNavigateBack()
        }
    }

    SafaiScreenScaffold(
        title = "Social Media Cleaner",
        subtitle = uiState.result?.let { "${it.totalCount} items · ${Formatters.formatBytes(it.totalBytes)}" },
        onNavigateBack = onNavigateBack,
        actions = {
            IconButton(
                onClick = {
                    haptics.tap()
                    requestScan()
                },
                enabled = !uiState.isScanning,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("social_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Rescan")
            }
        },
        error = errorState,
        onRetryError = {
            viewModel.clearError()
            requestScan()
        },
        onDismissError = { viewModel.clearError() },
        onOpenDiagnostics = onOpenDiagnostics,
        topContent = {
            if (uiState.result != null) {
                val filterOptions = remember {
                    SocialAppFilter.entries.map { QuickFilterOption(it, it.label) }
                }
                val ageOptions = remember {
                    SocialAgeFilter.entries.map { QuickFilterOption(it, it.label) }
                }
                Column(modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
                    UnifiedFilterBar(
                        options = filterOptions,
                        selectedId = uiState.appFilter,
                        onSelect = { viewModel.setAppFilter(it) },
                        showReset = uiState.appFilter != SocialAppFilter.ALL || uiState.ageFilter != SocialAgeFilter.ALL,
                        onReset = { viewModel.resetFilters() }
                    )
                    Spacer(Modifier.size(4.dp))
                    UnifiedFilterBar(
                        options = ageOptions,
                        selectedId = uiState.ageFilter,
                        onSelect = { viewModel.setAgeFilter(it) },
                        showReset = false,
                        onReset = { viewModel.setAgeFilter(SocialAgeFilter.ALL) }
                    )
                }
            }
        },
        modifier = modifier
    ) { contentModifier ->
        val result = uiState.result
        val filteredSummaries = SocialCategory.entries.map { viewModel.filteredSummaryFor(it) }
        val totalBytes = filteredSummaries.sumOf { it.totalBytes }
        val totalCount = filteredSummaries.sumOf { it.itemCount }

        if (uiState.isScanning && result == null) {
            Box(
                modifier = contentModifier,
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = stringResource(R.string.w22_searching_whatsapp_telegram_3e73d),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (totalCount == 0 && !uiState.isScanning) {
            EmptyState(
                icon = Icons.Rounded.CheckCircle,
                illustrationRes = R.drawable.img_empty_junk,
                title = if (uiState.appFilter == SocialAppFilter.ALL) "No Social Junk Found" else "No ${uiState.appFilter.label} Junk Found",
                message = if (uiState.appFilter == SocialAppFilter.ALL) {
                    "Your WhatsApp and Telegram media, voice notes, and status caches are already tidy."
                } else {
                    "No junk files matched ${uiState.appFilter.label}. Reset filter or scan again."
                },
                actionLabel = if (uiState.appFilter != SocialAppFilter.ALL || uiState.ageFilter != SocialAgeFilter.ALL) "Reset Filter" else "Scan Again",
                onAction = {
                    if (uiState.appFilter != SocialAppFilter.ALL || uiState.ageFilter != SocialAgeFilter.ALL) viewModel.resetFilters()
                    else requestScan()
                },
                modifier = contentModifier
            )
        } else {
            val categories = remember {
                listOf(
                    SocialCategory.VOICE_NOTES to Icons.Rounded.Mic,
                    SocialCategory.FORWARDED_MEMES to Icons.Rounded.AutoAwesomeMotion,
                    SocialCategory.SENT_DUPLICATES to Icons.AutoMirrored.Rounded.Send,
                    SocialCategory.STATUS_CACHE to Icons.Rounded.Timer,
                    SocialCategory.STICKERS_GIFS to Icons.Rounded.SentimentSatisfied
                )
            }

            fun renderCategoryList(
                itemsScope: androidx.compose.foundation.lazy.LazyListScope
            ) {
                if (result != null) {
                    itemsScope.items(categories) { (cat, icon) ->
                        val summary = viewModel.filteredSummaryFor(cat)
                        val isExpanded = expandedCategory == cat

                        SocialCategoryCard(
                            summary = summary,
                            icon = icon,
                            isExpanded = isExpanded,
                            playingAudioPath = if (isVoicePlaying) playingVoicePath else null,
                            onTogglePlayAudio = { file -> toggleVoicePlayback(file) },
                            onToggleExpand = {
                                expandedCategory = if (isExpanded) null else cat
                            },
                            onPurge = { categoryToPurge = cat },
                            onOpenFile = { file ->
                                val outcome = SafeFileActions.openFile(
                                    context = context,
                                    file = file,
                                    mime = "*/*",
                                    diagnostics = appContainer.diagnosticsLogger
                                )
                                if (!outcome.success && outcome.message != null) {
                                    onShowSnackbar(outcome.message)
                                }
                            },
                            onMoveToVault = { item ->
                                if (playingVoicePath == item.file.absolutePath) {
                                    voicePlayer?.stop()
                                    playingVoicePath = null
                                }
                                viewModel.moveSingleToVault(item, appContainer.vaultRepository) { _, msg ->
                                    onShowSnackbar(msg)
                                }
                            },
                            onDeleteFile = { item ->
                                if (playingVoicePath == item.file.absolutePath) {
                                    voicePlayer?.stop()
                                    playingVoicePath = null
                                }
                                viewModel.cleanSingleFileWithIds(item) { ids ->
                                    val msg = "Moved ${item.file.name} to Recycle Bin"
                                    if (ids.isNotEmpty()) {
                                        onShowSnackbarWithAction(msg, "Undo") {
                                            viewModel.undoTrash(ids) { restored ->
                                                onShowSnackbar("Restored $restored file(s)")
                                            }
                                        }
                                    } else {
                                        onShowSnackbar(msg)
                                    }
                                }
                            }
                        )
                    }
                }
            }

            TwoPaneSplitLayout(
                modifier = contentModifier.padding(horizontal = Spacing.md),
                primaryWeight = 0.38f,
                secondaryWeight = 0.62f,
                primaryPane = {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = Spacing.sm, top = Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        SocialSummaryHeader(
                            totalBytes = totalBytes,
                            totalCount = totalCount,
                            isScanning = uiState.isScanning
                        )
                        if (result != null) {
                            SafaiCard(tonal = false) {
                                Text(
                                    text = stringResource(R.string.w22_category_breakdown_c8b88),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.size(Spacing.xs))
                                categories.forEach { (cat, _) ->
                                    val s = viewModel.filteredSummaryFor(cat)
                                    androidx.compose.foundation.layout.Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = cat.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${s.itemCount} · ${Formatters.formatBytes(s.totalBytes)}",
                                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                secondaryPane = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                        contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                    ) {
                        renderCategoryList(this)
                    }
                },
                compactContent = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                        contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                    ) {
                        item {
                            SocialSummaryHeader(
                                totalBytes = totalBytes,
                                totalCount = totalCount,
                                isScanning = uiState.isScanning
                            )
                        }
                        renderCategoryList(this)
                    }
                }
            )
        }
    }

    guardReport?.let { report ->
        PreScanGuardDialog(
            report = report,
            onGrantStorage = {
                guardReport = null
                val outcome = SafeFileActions.openSystemIntent(
                    context = context,
                    primaryIntent = StorageAccess.allFilesIntent(context),
                    fallbackIntent = StorageAccess.appDetailsIntent(context),
                    diagnostics = appContainer.diagnosticsLogger
                )
                if (!outcome.success && outcome.message != null) {
                    onShowSnackbar(outcome.message)
                }
            },
            onContinueAnyway = {
                guardReport = null
                viewModel.scan()
            },
            onDismiss = { guardReport = null }
        )
    }

    val cat = categoryToPurge
    if (cat != null) {
        val summary = viewModel.filteredSummaryFor(cat)
        SocialPurgeConfirmDialog(
            category = cat,
            count = summary.itemCount,
            bytes = summary.totalBytes,
            onConfirm = {
                categoryToPurge = null
                viewModel.cleanCategoryWithIds(cat) { freed, ids ->
                    val msg = "Cleaned ${Formatters.formatBytes(freed)} from ${cat.title}"
                    if (ids.isNotEmpty()) {
                        onShowSnackbarWithAction(msg, "Undo") {
                            viewModel.undoTrash(ids) { restored ->
                                onShowSnackbar("Restored $restored file(s)")
                            }
                        }
                    } else {
                        onShowSnackbar(msg)
                    }
                }
            },
            onDismiss = { categoryToPurge = null }
        )
    }
}
