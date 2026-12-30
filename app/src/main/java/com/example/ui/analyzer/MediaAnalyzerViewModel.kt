package com.example.ui.analyzer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.data.db.ScannedFileDao
import com.example.data.repository.toMediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MediaAnalyzerUiState(
    val isLoading: Boolean = true,
    val activeTab: Int = 0, // 0 = Heavy Videos, 1 = Voice Notes
    val heavyVideos: List<HeavyVideoItem> = emptyList(),
    val voiceNotes: List<VoiceNoteItem> = emptyList(),
    val voiceFilter: VoiceNoteFilter = VoiceNoteFilter.ALL,
    val selectedVideoPaths: Set<String> = emptySet(),
    val selectedVoicePaths: Set<String> = emptySet(),
    val isWorking: Boolean = false
) {
    val visibleVoiceNotes: List<VoiceNoteItem>
        get() = MediaAnalyzerEngine.filterVoiceNotes(voiceNotes, voiceFilter)

    val totalVideoSaveableBytes: Long
        get() = heavyVideos.sumOf { it.estimatedSavingsBytes }

    val totalVoiceBytes: Long
        get() = visibleVoiceNotes.sumOf { it.file.sizeBytes }
}

class MediaAnalyzerViewModel(
    private val scannedFileDao: ScannedFileDao,
    private val safeCleanupUseCase: SafeCleanupUseCase,
    private val trashUseCase: TrashUseCase,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MediaAnalyzerUiState())
    val uiState: StateFlow<MediaAnalyzerUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val videos = scannedFileDao.byCategory("VIDEO")
                val audios = scannedFileDao.byCategory("AUDIO")
                val heavy = MediaAnalyzerEngine.analyzeHeavyVideos(videos)
                val voices = MediaAnalyzerEngine.analyzeVoiceNotes(audios)
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        heavyVideos = heavy,
                        voiceNotes = voices,
                        selectedVideoPaths = state.selectedVideoPaths.intersect(heavy.map { it.file.path }.toSet()),
                        selectedVoicePaths = state.selectedVoicePaths.intersect(voices.map { it.file.path }.toSet())
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Media analyzer failed", e)
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun setTab(tab: Int) {
        _uiState.update { it.copy(activeTab = tab.coerceIn(0, 1)) }
    }

    fun setVoiceFilter(filter: VoiceNoteFilter) {
        _uiState.update { it.copy(voiceFilter = filter) }
    }

    fun toggleVideo(path: String) {
        _uiState.update { s ->
            val next = if (path in s.selectedVideoPaths) s.selectedVideoPaths - path else s.selectedVideoPaths + path
            s.copy(selectedVideoPaths = next)
        }
    }

    fun toggleVoice(path: String) {
        _uiState.update { s ->
            val next = if (path in s.selectedVoicePaths) s.selectedVoicePaths - path else s.selectedVoicePaths + path
            s.copy(selectedVoicePaths = next)
        }
    }

    fun trashSelectedVoiceNotes(onDone: (Int, List<Long>) -> Unit) {
        val paths = _uiState.value.selectedVoicePaths
        if (paths.isEmpty() || _uiState.value.isWorking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            try {
                val candidates = _uiState.value.voiceNotes
                    .filter { it.file.path in paths }
                    .map { CleanupCandidate(file = it.file.toMediaFile()) }
                val summary = safeCleanupUseCase.execute(
                    action = CleanupAction.MOVE_TO_TRASH,
                    toolSource = "QUICK_FOLDERS",
                    summaryTitle = "Voice Notes Cleanup",
                    candidates = candidates
                )
                _uiState.update { it.copy(selectedVoicePaths = emptySet()) }
                refresh()
                onDone(summary.succeededCount, summary.trashIds)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Voice notes trash failed", e)
                onDone(0, emptyList())
            } finally {
                _uiState.update { it.copy(isWorking = false) }
            }
        }
    }

    fun undoTrash(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            runCatching { trashUseCase.restore(ids) }
            refresh()
        }
    }
}
