package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.util.AudioSynthesizer
import com.example.util.PromptSynthInterpreter
import com.example.util.SynthParameters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class SynthesizedTrack(
    val title: String,
    val artist: String,
    val genre: String,
    val description: String,
    val bpm: Int,
    val musicalKey: String,
    val wavFile: File,
    val uri: Uri,
    val durationSeconds: Int,
    val isSavedToDevice: Boolean = false
)

val SOUND_STUDIO_GENRES = listOf(
    "Lo-Fi Chill",
    "Cyberpunk Synthwave",
    "Acoustic Sunrise",
    "Deep Ambient",
    "8-Bit Chiptune",
    "Jazz Cafe"
)

val SOUND_STUDIO_PROMPT_SUGGESTIONS = listOf(
    "Calm rainy night lo-fi beat with mellow piano and vinyl crackle",
    "Energetic dark retro synthwave with pulsing bass and driving drums 128 bpm",
    "Peaceful bright acoustic sunrise guitar chords with warm ambient atmosphere",
    "Deep atmospheric cosmic meditation with lush synthesizer pads no drums",
    "Playful fast nostalgic 8-bit arcade chiptune melody with square waves",
    "Smooth late-night jazz cafe with walking bass and electric piano"
)

data class SoundStudioUiState(
    val promptText: String = SOUND_STUDIO_PROMPT_SUGGESTIONS[0],
    val selectedGenre: String = SOUND_STUDIO_GENRES[0],
    val bpm: Int = 100,
    val durationSeconds: Int = 20,
    val liveSynthParams: SynthParameters = PromptSynthInterpreter.interpret(
        prompt = SOUND_STUDIO_PROMPT_SUGGESTIONS[0],
        selectedGenre = SOUND_STUDIO_GENRES[0],
        userBpm = 100
    ),
    val isGenerating: Boolean = false,
    val generatedTrack: SynthesizedTrack? = null,
    val errorState: UiError? = null
)

class SoundStudioViewModel(
    context: Context,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    @SuppressLint("StaticFieldLeak")
    private val context: Context = context.applicationContext ?: context

    private val _uiState = MutableStateFlow(SoundStudioUiState())
    val uiState: StateFlow<SoundStudioUiState> = _uiState.asStateFlow()

    fun setPromptText(prompt: String) {
        _uiState.update { state ->
            state.copy(
                promptText = prompt,
                liveSynthParams = PromptSynthInterpreter.interpret(
                    prompt = prompt,
                    selectedGenre = state.selectedGenre,
                    userBpm = state.bpm
                )
            )
        }
    }

    fun applyPreset(prompt: String, genre: String) {
        _uiState.update { state ->
            state.copy(
                promptText = prompt,
                selectedGenre = genre,
                liveSynthParams = PromptSynthInterpreter.interpret(
                    prompt = prompt,
                    selectedGenre = genre,
                    userBpm = state.bpm
                )
            )
        }
    }

    fun selectGenre(genre: String) {
        _uiState.update { state ->
            state.copy(
                selectedGenre = genre,
                liveSynthParams = PromptSynthInterpreter.interpret(
                    prompt = state.promptText,
                    selectedGenre = genre,
                    userBpm = state.bpm
                )
            )
        }
    }

    fun setBpm(bpm: Int) {
        val clamped = bpm.coerceIn(60, 160)
        _uiState.update { state ->
            state.copy(
                bpm = clamped,
                liveSynthParams = PromptSynthInterpreter.interpret(
                    prompt = state.promptText,
                    selectedGenre = state.selectedGenre,
                    userBpm = clamped
                )
            )
        }
    }

    fun setDurationSeconds(seconds: Int) {
        _uiState.update { it.copy(durationSeconds = seconds.coerceIn(5, 60)) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorState = null) }
    }

    fun generateTrack(
        onTrackReady: (SynthesizedTrack) -> Unit,
        onShowSnackbar: (String) -> Unit
    ) {
        val current = _uiState.value
        if (current.isGenerating) return
        _uiState.update { it.copy(isGenerating = true, errorState = null) }

        viewModelScope.launch {
            try {
                val interpreted = PromptSynthInterpreter.interpret(
                    prompt = current.promptText,
                    selectedGenre = current.selectedGenre,
                    userBpm = current.bpm
                )
                val effectiveBpm = interpreted.explicitPromptBpm ?: current.bpm
                val adjectives = listOf("Midnight", "Cosmic", "Neon", "Velvet", "Golden", "Subtle", "Electric", "Atmospheric")
                val nouns = listOf("Echoes", "Pulse", "Drift", "Horizon", "Symphony", "Groove", "Waves", "Serenade")
                val trackTitle = "${adjectives.random()} ${nouns.random()}"

                val wavFile = AudioSynthesizer.generateMusicWav(
                    context = context,
                    fileName = "${trackTitle.lowercase().replace(" ", "_")}_${System.currentTimeMillis() % 10000}",
                    durationSeconds = current.durationSeconds,
                    bpm = effectiveBpm,
                    genre = current.selectedGenre,
                    musicalKey = interpreted.musicalKey,
                    synthParams = interpreted
                )

                val track = SynthesizedTrack(
                    title = trackTitle,
                    artist = "Safai Sound Studio",
                    genre = current.selectedGenre,
                    description = "${interpreted.chordMood} (${interpreted.waveform.label}, ${interpreted.scale.label}, Arp ${interpreted.arpeggioSubdivision}x, ${if (interpreted.hasDrums) "Drums On" else "Beatless"}) · $effectiveBpm BPM in ${interpreted.musicalKey}.",
                    bpm = effectiveBpm,
                    musicalKey = interpreted.musicalKey,
                    wavFile = wavFile,
                    uri = Uri.fromFile(wavFile),
                    durationSeconds = current.durationSeconds
                )

                _uiState.update { it.copy(generatedTrack = track, isGenerating = false) }
                onTrackReady(track)
                onShowSnackbar("Synthesized '$trackTitle' (${interpreted.waveform.label})")
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    _uiState.update { it.copy(isGenerating = false) }
                    throw e
                }
                val err = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Sound Studio synthesis failed", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Synthesis Failed", e.localizedMessage ?: "Failed to synthesize")
                _uiState.update { it.copy(isGenerating = false, errorState = err) }
                onShowSnackbar("Failed to synthesize: ${e.message}")
            }
        }
    }

    fun saveToDeviceLibrary(onShowSnackbar: (String) -> Unit) {
        val track = _uiState.value.generatedTrack ?: return
        viewModelScope.launch {
            try {
                val savedUri = AudioSynthesizer.exportToDeviceMusicFolder(
                    context = context,
                    wavFile = track.wavFile,
                    title = track.title,
                    artist = track.artist
                )
                if (savedUri != null) {
                    _uiState.update { it.copy(generatedTrack = track.copy(isSavedToDevice = true)) }
                    onShowSnackbar("Saved '${track.title}.wav' to Music/Safai Sound Studio!")
                } else {
                    onShowSnackbar("Could not export to Music folder")
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Sound Studio WAV export failed", e)
                onShowSnackbar("Error saving: ${e.message}")
            }
        }
    }
}
