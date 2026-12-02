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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.SafaiApp
import com.example.di.viewModelFactory
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.components.safaiFilterChipBorder
import com.example.ui.components.safaiFilterChipColors
import com.example.ui.theme.CatAudio
import com.example.ui.theme.LocalAccentPalette
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.Spacing
import com.example.ui.theme.heroBrushFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var playbackPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                } else if (state == Player.STATE_ENDED) {
                    isPlaying = false
                    playbackPositionMs = 0L
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isActive && isPlaying) {
            playbackPositionMs = exoPlayer.currentPosition
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(150)
        }
    }

    BackHandler(onBack = onNavigateBack)

    SafaiScreenScaffold(
        title = "Sound Studio",
        subtitle = "Ringtone & lossless WAV synthesizer",
        onNavigateBack = onNavigateBack,
        error = uiState.errorState,
        onDismissError = { viewModel.clearError() },
        modifier = modifier
    ) { contentModifier ->
        val heroCard: @Composable () -> Unit = {
            SafaiCard(brush = heroBrushFor(LocalAccentPalette.current, LocalIsDarkTheme.current)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(CatAudio.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = CatAudio,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ringtone & Sound Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "100% offline DSP synthesizer. Prompt words shape scale, waveform, arpeggio speed, drums, and stereo depth—then export lossless WAVs.",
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
                    text = "Sound Prompt & Live Engine Mapping",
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
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("Describe mood, waveform, dark/bright scale, no drums, 128 bpm...") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )

                Spacer(Modifier.height(Spacing.sm))

                Text(
                    text = "Active Synth Parameters",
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
                            shape = RoundedCornerShape(8.dp),
                            color = CatAudio.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CatAudio.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    uiState.liveSynthParams.explicitPromptBpm?.takeIf { it != uiState.bpm }?.let { promptBpm ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.setBpm(promptBpm) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Use $promptBpm BPM",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.sm))

                Text(
                    text = "Quick Sound Presets",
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
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.applyPreset(prompt, genre) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = genre,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        val controlsCard: @Composable () -> Unit = {
            SafaiCard(tonal = true) {
                Text(
                    text = "Style & Synthesizer Controls",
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
                            label = { Text(genre) },
                            colors = safaiFilterChipColors(),
                            border = safaiFilterChipBorder(isSelected),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.md))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = CatAudio, modifier = Modifier.size(18.dp))
                        Text(text = "Tempo: ${uiState.bpm} BPM", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = when {
                            uiState.bpm < 85 -> "Slow / Laid-back"
                            uiState.bpm < 115 -> "Moderate Groove"
                            else -> "High Energy"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Duration", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        listOf(15, 20, 30, 45).forEach { dur ->
                            val selected = uiState.durationSeconds == dur
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { viewModel.setDurationSeconds(dur) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) CatAudio.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, if (selected) CatAudio else MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = "${dur}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) CatAudio else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.md))

                PrimaryButton(
                    text = if (uiState.isGenerating) "Synthesizing Audio..." else "Synthesize Audio Loop",
                    onClick = {
                        exoPlayer.stop()
                        isPlaying = false
                        viewModel.generateTrack(
                            onTrackReady = { track ->
                                playbackPositionMs = 0L
                                durationMs = track.durationSeconds * 1000L
                                exoPlayer.setMediaItem(MediaItem.fromUri(track.uri))
                                exoPlayer.prepare()
                                exoPlayer.playWhenReady = true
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
                isPlaying = isPlaying,
                playbackPositionMs = playbackPositionMs,
                durationMs = durationMs,
                onSeekRatio = { frac ->
                    if (durationMs > 0L) {
                        val target = (frac.coerceIn(0f, 1f) * durationMs).toLong()
                        exoPlayer.seekTo(target)
                        playbackPositionMs = target
                    }
                },
                onTogglePlayPause = {
                    if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
                onSaveToDevice = {
                    viewModel.saveToDeviceLibrary(onShowSnackbar)
                }
            )
        }

        TwoPaneSplitLayout(
            modifier = contentModifier.padding(horizontal = Spacing.md),
            primaryWeight = 0.45f,
            secondaryWeight = 0.55f,
            primaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(end = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = 32.dp)
                ) {
                    item { heroCard() }
                    item { promptCard() }
                }
            },
            secondaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = 32.dp)
                ) {
                    item { controlsCard() }
                    uiState.generatedTrack?.let { track -> item { trackPreviewCard(track) } }
                }
            },
            compactContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = 32.dp)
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
}
