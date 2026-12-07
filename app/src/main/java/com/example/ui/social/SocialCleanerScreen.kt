package com.example.ui.social

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.core.Formatters
import com.example.core.HealthGuardLevel
import com.example.core.HealthGuardReport
import com.example.core.PermissionHealthGuard
import com.example.core.SafeFileActions
import com.example.core.StorageAccess
import com.example.data.social.SocialCategory
import com.example.data.social.SocialCategorySummary
import com.example.data.social.SocialMediaItem
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.EmptyState
import com.example.ui.components.GlassDialog
import com.example.ui.components.IconBadge
import com.example.ui.components.PreScanGuardDialog
import com.example.ui.components.QuickFilterOption
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.UnifiedFilterBar
import com.example.ui.theme.rememberSafaiHaptics
import com.example.ui.theme.CatApk
import com.example.ui.theme.CatAudio
import com.example.ui.theme.CatDocument
import com.example.ui.theme.CatImage
import com.example.ui.theme.CatVideo
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Success
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
                UnifiedFilterBar(
                    options = filterOptions,
                    selectedId = uiState.appFilter,
                    onSelect = { viewModel.setAppFilter(it) },
                    showReset = uiState.appFilter != SocialAppFilter.ALL,
                    onReset = { viewModel.resetFilters() },
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
                )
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
                        text = "Searching WhatsApp & Telegram folders…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (totalCount == 0 && !uiState.isScanning) {
            EmptyState(
                icon = Icons.Rounded.CheckCircle,
                illustrationRes = R.drawable.img_empty_clean,
                title = if (uiState.appFilter == SocialAppFilter.ALL) "No Social Junk Found" else "No ${uiState.appFilter.label} Junk Found",
                message = if (uiState.appFilter == SocialAppFilter.ALL) {
                    "Your WhatsApp and Telegram media, voice notes, and status caches are already tidy."
                } else {
                    "No junk files matched ${uiState.appFilter.label}. Reset filter or scan again."
                },
                actionLabel = if (uiState.appFilter != SocialAppFilter.ALL) "Reset Filter" else "Scan Again",
                onAction = {
                    if (uiState.appFilter != SocialAppFilter.ALL) viewModel.resetFilters()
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
            val summaryHeader: @Composable () -> Unit = {
                SafaiCard(tonal = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            IconBadge(
                                icon = Icons.AutoMirrored.Rounded.Chat,
                                tint = MaterialTheme.colorScheme.primary,
                                size = 48.dp
                            )
                            Column {
                                Text(
                                    text = Formatters.formatBytes(totalBytes),
                                    style = MonoMetricStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "$totalCount chat clutter items found",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (uiState.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    SafetyBadgeChip(
                        text = "Moves safely to 30-day Recycle Bin",
                        tint = Success
                    )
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
                        summaryHeader()
                        if (result != null) {
                            SafaiCard(tonal = false) {
                                Text(
                                    text = "Category Breakdown",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(Spacing.xs))
                                categories.forEach { (cat, _) ->
                                    val s = viewModel.filteredSummaryFor(cat)
                                    Row(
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
                        if (result != null) {
                            items(categories) { (cat, icon) ->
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
                },
                compactContent = {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                        contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                    ) {
                        item { summaryHeader() }

                        if (result != null) {
                            items(categories) { (cat, icon) ->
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

    // Confirmation dialog before purging category
    val cat = categoryToPurge
    if (cat != null) {
        val summary = viewModel.filteredSummaryFor(cat)
        val count = summary.itemCount
        val bytes = summary.totalBytes

        GlassDialog(
            onDismissRequest = { categoryToPurge = null },
            icon = Icons.Rounded.DeleteOutline,
            title = "Clean ${cat.title}?",
            text = {
                Text(
                    "This will move $count items (${Formatters.formatBytes(bytes)}) to the Recycle Bin. You can restore them anytime within 30 days."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetCat = cat
                        categoryToPurge = null
                        viewModel.cleanCategoryWithIds(targetCat) { freed, ids ->
                            val msg = "Cleaned ${Formatters.formatBytes(freed)} from ${targetCat.title}"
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
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Clean to Recycle Bin")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { categoryToPurge = null },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SocialCategoryCard(
    summary: SocialCategorySummary,
    icon: ImageVector,
    isExpanded: Boolean,
    playingAudioPath: String? = null,
    onTogglePlayAudio: (File) -> Unit = {},
    onToggleExpand: () -> Unit,
    onPurge: () -> Unit,
    onOpenFile: (File) -> Unit,
    onMoveToVault: (SocialMediaItem) -> Unit = {},
    onDeleteFile: (SocialMediaItem) -> Unit
) {
    val catColor = when (summary.category) {
        SocialCategory.VOICE_NOTES -> CatAudio
        SocialCategory.FORWARDED_MEMES -> CatDocument
        SocialCategory.SENT_DUPLICATES -> CatImage
        SocialCategory.STATUS_CACHE -> CatVideo
        SocialCategory.STICKERS_GIFS -> CatApk
    }

    SafaiCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = catColor.copy(alpha = 0.15f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, contentDescription = null, tint = catColor, modifier = Modifier.size(20.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = summary.category.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${summary.itemCount} files · ${Formatters.formatBytes(summary.totalBytes)}",
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (summary.itemCount > 0) {
                        OutlinedButton(
                            onClick = onPurge,
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Clean", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Danger, maxLines = 1)
                        }
                        Spacer(Modifier.width(4.dp))
                    }

                    IconButton(onClick = onToggleExpand, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    if (summary.items.isEmpty()) {
                        Text(
                            text = "No files in this category.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        summary.items.take(20).forEachIndexed { idx, item ->
                            val isPlaying = playingAudioPath == item.file.absolutePath
                            SocialFileItemRow(
                                item = item,
                                isAudioMemo = summary.category == SocialCategory.VOICE_NOTES,
                                isPlaying = isPlaying,
                                onTogglePlay = { onTogglePlayAudio(item.file) },
                                onOpen = { onOpenFile(item.file) },
                                onMoveToVault = { onMoveToVault(item) },
                                onDelete = { onDeleteFile(item) }
                            )
                            if (idx < summary.items.take(20).lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                        }
                        if (summary.items.size > 20) {
                            Text(
                                text = "+ ${summary.items.size - 20} more files",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialFileItemRow(
    item: SocialMediaItem,
    isAudioMemo: Boolean = false,
    isPlaying: Boolean = false,
    onTogglePlay: () -> Unit = {},
    onOpen: () -> Unit,
    onMoveToVault: () -> Unit = {},
    onDelete: () -> Unit
) {
    val dateStr = remember(item.modifiedMs) {
        SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(item.modifiedMs))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (isAudioMemo) onTogglePlay() else onOpen() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        if (isAudioMemo) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.file.name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val extra = item.clusterLabel?.let { " · $it" } ?: ""
            Text(
                text = "$dateStr · ${Formatters.formatBytes(item.sizeBytes)} · ${item.app.displayName}$extra",
                style = MonoMetricStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMoveToVault, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = "Move to Vault", modifier = Modifier.size(18.dp))
            }
            if (!isAudioMemo) {
                IconButton(onClick = onOpen, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open", modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}
