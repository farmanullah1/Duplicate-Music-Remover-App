package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.SafaiApp
import com.example.di.viewModelFactory
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.CatAudio
import com.example.ui.theme.GlassSurfaceLevel
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalAccentPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.Spacing
import com.example.ui.theme.glassSpecularRim
import com.example.ui.theme.heroBrushFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiMusicStudioScreen(
    onNavigateBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SoundStudioViewModel = run {
        val ctx = LocalContext.current.applicationContext
        val diag = (ctx as? SafaiApp)?.container?.diagnosticsLogger
        viewModel(factory = viewModelFactory {
            SoundStudioViewModel(context = ctx, diagnostics = diag)
        })
    }
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? SafaiApp)?.container
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by (appContainer?.settingsRepository?.flow
        ?.collectAsStateWithLifecycle(initialValue = com.example.data.settings.AppSettings())
        ?: remember { mutableStateOf(com.example.data.settings.AppSettings()) })
    var showAiConsentDialog by remember { mutableStateOf(false) }
    var pendingSystemSoundType by remember { mutableStateOf<Int?>(null) }
    var showWriteSettingsDialog by remember { mutableStateOf(false) }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    val exoPlayer = remember {
        runCatching {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_OFF
            }
        }.getOrNull()
    }

    var isPlaying by remember { mutableStateOf(false) }
    var playbackPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(exoPlayer) {
        val player = exoPlayer
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && player != null) {
                    durationMs = player.duration.coerceAtLeast(0L)
                } else if (state == Player.STATE_ENDED) {
                    isPlaying = false
                    playbackPositionMs = 0L
                }
            }
        }
        player?.addListener(listener)
        onDispose {
            player?.removeListener(listener)
            runCatching { player?.release() }
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (isActive && isPlaying) {
            playbackPositionMs = player.currentPosition
            durationMs = player.duration.coerceAtLeast(0L)
            delay(150)
        }
    }

    BackHandler(onBack = onNavigateBack)

    SafaiScreenScaffold(
        title = stringResource(R.string.studio_screen_title),
        subtitle = stringResource(R.string.studio_screen_subtitle),
        onNavigateBack = onNavigateBack,
        error = uiState.errorState,
        onDismissError = { viewModel.clearError() },
        modifier = modifier
    ) { contentModifier ->
        val heroCard: @Composable () -> Unit = {
            val heroDensity = LocalDensity.current
            val studioArtReq = remember(context, heroDensity.density) {
                val px = with(heroDensity) { 56.dp.roundToPx().coerceAtLeast(84) }
                ImageRequest.Builder(context)
                    .data(R.drawable.img_sound_studio)
                    .size(px)
                    .crossfade(true)
                    .build()
            }
            val studioArtGlass = GlassTokens.resolveStyle(GlassSurfaceLevel.Recessed)
            SafaiCard(brush = heroBrushFor(LocalAccentPalette.current, LocalIsDarkTheme.current)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Surface(
                        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier.size(56.dp)
                    ) {
                        AsyncImage(
                            model = studioArtReq,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .glassSpecularRim(
                                    cornerRadius = GlassTokens.RecessedCornerRadius,
                                    topColor = studioArtGlass.specularTopColor,
                                    bottomColor = studioArtGlass.specularBottomColor,
                                    topSheenAlpha = 0.16f
                                )
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.studio_hero_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.studio_hero_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        val promptCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Text(
                    text = stringResource(R.string.studio_prompt_card_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(Spacing.xs))

                OutlinedTextField(
                    value = uiState.promptText,
                    onValueChange = { viewModel.setPromptText(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 84.dp)
                        .testTag("sound_studio_prompt_input"),
                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                    placeholder = { Text(stringResource(R.string.studio_prompt_hint)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )

                Spacer(Modifier.height(Spacing.sm))

                Text(
                    text = stringResource(R.string.studio_active_params_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Spacing.xxs))
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sound_studio_parsed_tags"),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    uiState.liveSynthParams.summaryTags().forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            color = CatAudio.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CatAudio.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    uiState.liveSynthParams.explicitPromptBpm?.takeIf { it != uiState.bpm }?.let { promptBpm ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                                .clickable { viewModel.setBpm(promptBpm) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.studio_use_bpm_chip, promptBpm),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.sm))

                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        if (settings.cloudAiEnabled) {
                            viewModel.suggestAiMood(appContainer?.geminiAdvisorService, onShowSnackbar)
                        } else {
                            showAiConsentDialog = true
                        }
                    },
                    enabled = !uiState.isSuggestingAiMood,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("sound_studio_ai_suggest_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = stringResource(
                            if (uiState.isSuggestingAiMood) R.string.studio_ai_suggest_running
                            else R.string.studio_ai_suggest_btn
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(Spacing.sm))

                Text(
                    text = stringResource(R.string.studio_quick_presets_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Spacing.xs))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    SOUND_STUDIO_PROMPT_SUGGESTIONS.forEachIndexed { index, prompt ->
                        val genre = SOUND_STUDIO_GENRES.getOrElse(index) { "Lo-Fi Chill" }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                                .clickable { viewModel.applyPreset(prompt, genre) },
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        val controlsCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Text(
                    text = stringResource(R.string.studio_controls_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(Spacing.sm))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    SOUND_STUDIO_GENRES.forEach { genre ->
                        val isSelected = uiState.selectedGenre == genre
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.selectGenre(genre) },
                            label = { Text(genre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(isSelected),
                            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.md))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = CatAudio, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.studio_tempo_label, uiState.bpm),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(
                            when {
                                uiState.bpm < 85 -> R.string.studio_tempo_slow
                                uiState.bpm < 115 -> R.string.studio_tempo_moderate
                                else -> R.string.studio_tempo_fast
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Slider(
                    value = uiState.bpm.toFloat(),
                    onValueChange = { viewModel.setBpm(it.toInt()) },
                    valueRange = 60f..160f,
                    steps = 20,
                    colors = SliderDefaults.colors(
                        thumbColor = CatAudio,
                        activeTrackColor = CatAudio
                    )
                )

                Spacer(Modifier.height(Spacing.xs))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = stringResource(R.string.studio_duration_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        listOf(15, 20, 30, 45).forEach { dur ->
                            val selected = uiState.durationSeconds == dur
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(GlassTokens.PillCornerRadius))
                                    .clickable { viewModel.setDurationSeconds(dur) },
                                shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                                color = if (selected) CatAudio.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, if (selected) CatAudio else MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.studio_duration_chip, dur),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) CatAudio else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.md))

                PrimaryButton(
                    text = stringResource(if (uiState.isGenerating) R.string.studio_synthesize_running else R.string.studio_synthesize_btn),
                    onClick = {
                        runCatching { exoPlayer?.stop() }
                        isPlaying = false
                        viewModel.generateTrack(
                            onTrackReady = { track ->
                                playbackPositionMs = 0L
                                durationMs = track.durationSeconds * 1000L
                                runCatching {
                                    exoPlayer?.setMediaItem(MediaItem.fromUri(track.uri))
                                    exoPlayer?.prepare()
                                    exoPlayer?.playWhenReady = true
                                }
                            },
                            onShowSnackbar = onShowSnackbar
                        )
                    },
                    enabled = !uiState.isGenerating,
                    icon = Icons.Rounded.AutoAwesome,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        val trackPreviewCard: @Composable (SynthesizedTrack) -> Unit = { track ->
            SoundTrackPreviewCard(
                track = track,
                trackTitleDraft = uiState.trackTitleDraft,
                exportTarget = uiState.exportTarget,
                isPlaying = isPlaying,
                playbackPositionMs = playbackPositionMs,
                durationMs = durationMs,
                onTrackTitleChange = viewModel::setTrackTitleDraft,
                onExportTargetChange = viewModel::setExportTarget,
                onSeekRatio = { frac ->
                    if (durationMs > 0L) {
                        val target = (frac.coerceIn(0f, 1f) * durationMs).toLong()
                        runCatching { exoPlayer?.seekTo(target) }
                        playbackPositionMs = target
                    }
                },
                onTogglePlayPause = {
                    val p = exoPlayer ?: return@SoundTrackPreviewCard
                    runCatching {
                        if (isPlaying) p.pause() else p.play()
                    }
                },
                onSaveToDevice = {
                    viewModel.saveToDeviceLibrary(onShowSnackbar)
                },
                onShareTrack = {
                    val shareResult = runCatching {
                        val shareUri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            track.wavFile
                        )
                        val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "audio/wav"
                            putExtra(android.content.Intent.EXTRA_STREAM, shareUri)
                            putExtra(android.content.Intent.EXTRA_TITLE, uiState.trackTitleDraft.ifBlank { track.title })
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = android.content.Intent.createChooser(
                            shareIntent,
                            context.getString(R.string.studio_share_chooser_title)
                        )
                        context.startActivity(chooser)
                    }
                    if (shareResult.isFailure) {
                        onShowSnackbar(context.getString(R.string.studio_share_failed))
                    }
                },
                onSetAsSystemSound = { ringtoneType ->
                    if (android.provider.Settings.System.canWrite(context)) {
                        viewModel.setAsSystemSound(ringtoneType, onShowSnackbar)
                    } else {
                        pendingSystemSoundType = ringtoneType
                        showWriteSettingsDialog = true
                    }
                }
            )
        }

        TwoPaneSplitLayout(
            modifier = contentModifier.padding(horizontal = Spacing.md),
            primaryWeight = 0.45f,
            secondaryWeight = 0.55f,
            primaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().imePadding().padding(end = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                ) {
                    item { heroCard() }
                    item { promptCard() }
                }
            },
            secondaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().imePadding(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                ) {
                    item { controlsCard() }
                    uiState.generatedTrack?.let { track -> item { trackPreviewCard(track) } }
                }
            },
            compactContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().imePadding(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                ) {
                    item { heroCard() }
                    item { promptCard() }
                    item { controlsCard() }
                    uiState.generatedTrack?.let { track -> item { trackPreviewCard(track) } }
                    item { Spacer(Modifier.height(Spacing.xxl)) }
                }
            }
        )
    }

    if (showAiConsentDialog) {
        com.example.ui.components.CloudAiConsentDialog(
            featureTitle = stringResource(R.string.studio_ai_suggest_btn),
            sharedDataSummary = "Your current text mood prompt is sent to Gemini only after you allow Cloud AI. No files or audio leave your device.",
            onAllowAndContinue = {
                showAiConsentDialog = false
                coroutineScope.launch {
                    appContainer?.settingsRepository?.update {
                        it.copy(
                            cloudAiEnabled = true,
                            cloudAiConsentGrantedAtMs = System.currentTimeMillis()
                        )
                    }
                    viewModel.suggestAiMood(appContainer?.geminiAdvisorService, onShowSnackbar)
                }
            },
            onDismiss = { showAiConsentDialog = false }
        )
    }

    if (showWriteSettingsDialog) {
        com.example.ui.components.GlassDialog(
            onDismissRequest = {
                showWriteSettingsDialog = false
                pendingSystemSoundType = null
            },
            title = stringResource(R.string.studio_ringtone_perm_title),
            text = {
                Text(
                    text = stringResource(R.string.studio_ringtone_perm_body),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        showWriteSettingsDialog = false
                        val intent = android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            android.net.Uri.parse("package:${context.packageName}")
                        )
                        runCatching { context.startActivity(intent) }
                            .onFailure { onShowSnackbar(context.getString(R.string.studio_ringtone_set_fail)) }
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.studio_ringtone_perm_open))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showWriteSettingsDialog = false
                        pendingSystemSoundType = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.home_cancel))
                }
            }
        )
    }
}
