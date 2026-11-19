package com.example.ui.compress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.compress.CompressibleItem
import com.example.data.compress.MediaCompressor
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.domain.model.MediaCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CompressorUiState(
    val isLoading: Boolean = false,
    val items: List<CompressibleItem> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val filterCategory: MediaCategory? = null,
    val quality: Int = 75,
    val isCompressing: Boolean = false,
    val progress: Pair<Int, Int> = 0 to 0,
    val lastFreedBytes: Long = 0L,
    val showSuccessDialog: Boolean = false
) {
    val filteredItems: List<CompressibleItem>
        get() = if (filterCategory != null) items.filter { it.category == filterCategory } else items

    val totalSelectedSavingsBytes: Long
        get() = items.filter { it.file.path in selectedPaths }.sumOf { it.estimatedSavingsBytes }

    val totalSelectedCount: Int
        get() = selectedPaths.size
}

class MediaCompressorViewModel(
    private val mediaCompressor: MediaCompressor,
    private val fileRepository: FileRepository,
    private val statsRepository: StatsRepository,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(CompressorUiState())
    val uiState = _uiState.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    init {
        loadCandidates()
    }

    fun loadCandidates() {
        viewModelScope.launch {
            _errorState.value = null
            _uiState.update { it.copy(isLoading = true) }
            try {
                val media = fileRepository.getAllCompressibleMedia()
                val candidates = mediaCompressor.findCompressibleFiles(media)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        items = candidates,
                        selectedPaths = candidates.map { c -> c.file.path }.toSet()
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false) }
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.COMPRESS, "Could not scan compressible media", e)
                    ?: UiError(DiagnosticsSubsystem.COMPRESS, "Load Error", e.localizedMessage ?: "Failed")
            }
        }
    }

    fun toggleSelection(path: String) {
        _uiState.update { state ->
            val newSet = state.selectedPaths.toMutableSet()
            if (path in newSet) newSet.remove(path) else newSet.add(path)
            state.copy(selectedPaths = newSet)
        }
    }

    fun selectAll() {
        _uiState.update { state ->
            state.copy(selectedPaths = state.filteredItems.map { it.file.path }.toSet())
        }
    }

    fun deselectAll() {
        _uiState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun setQuality(q: Int) {
        _uiState.update { it.copy(quality = q) }
    }

    fun setCategoryFilter(cat: MediaCategory?) {
        _uiState.update { it.copy(filterCategory = cat) }
    }

    fun resetFilters() {
        _uiState.update { it.copy(filterCategory = null) }
    }

    fun dismissSuccessDialog() {
        _uiState.update { it.copy(showSuccessDialog = false) }
    }

    fun compressSelected(onFinished: (succeeded: Int, freedBytes: Long) -> Unit) {
        val selected = _uiState.value.items.filter { it.file.path in _uiState.value.selectedPaths }
        if (selected.isEmpty()) return

        viewModelScope.launch {
            _errorState.value = null
            _uiState.update { it.copy(isCompressing = true, progress = 0 to selected.size) }
            try {
                var totalFreed = 0L
                var successCount = 0
                var failedCount = 0

                selected.forEachIndexed { idx, item ->
                    _uiState.update { it.copy(progress = (idx + 1) to selected.size) }
                    if (item.category == MediaCategory.IMAGE) {
                        val res = mediaCompressor.compressImageFile(
                            file = item.file,
                            quality = _uiState.value.quality,
                            backupToRecycleBin = true
                        )
                        if (res.success) {
                            totalFreed += res.freedBytes
                            successCount++
                        } else {
                            failedCount++
                        }
                    }
                }

                if (failedCount > 0) {
                    diagnostics?.logWarning(
                        DiagnosticsSubsystem.COMPRESS,
                        "$failedCount photo(s) could not be compressed smaller",
                        "Compressed $successCount photo(s)"
                    )
                }

                statsRepository.refresh()
                _uiState.update {
                    it.copy(
                        isCompressing = false,
                        lastFreedBytes = totalFreed,
                        showSuccessDialog = true
                    )
                }
                loadCandidates()
                onFinished(successCount, totalFreed)
            } catch (e: Exception) {
                _uiState.update { it.copy(isCompressing = false) }
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.COMPRESS, "Compression failed", e)
                    ?: UiError(DiagnosticsSubsystem.COMPRESS, "Compression Error", e.localizedMessage ?: "Failed")
                onFinished(0, 0L)
            }
        }
    }
}
