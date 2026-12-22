package com.example.ui.compress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.compress.CompressibleItem
import com.example.data.compress.CompressionPreviewResult
import com.example.data.compress.MediaCompressor
import com.example.data.compress.VideoCompressionPreset
import com.example.data.privacy.ExifPrivacyStripper
import com.example.data.privacy.ExifStripSummary
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.data.settings.SettingsRepository
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.MediaCategory
import com.example.domain.usecase.SafeCleanupUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    val videoPreset: VideoCompressionPreset = VideoCompressionPreset.HEVC_720P,
    val isCompressing: Boolean = false,
    val progress: Pair<Int, Int> = 0 to 0,
    val currentItemProgress: Float = 0f,
    val currentFileName: String = "",
    val lastFreedBytes: Long = 0L,
    val showSuccessDialog: Boolean = false,
    val inspectingItem: CompressibleItem? = null,
    val previewResult: CompressionPreviewResult? = null,
    val isGeneratingPreview: Boolean = false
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
    private val settingsRepository: SettingsRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val exifPrivacyStripper: ExifPrivacyStripper? = null,
    private val recycleBinManager: RecycleBinManager? = null,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(CompressorUiState())
    val uiState = _uiState.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    private var activeCompressionJob: Job? = null
    private var activeCancelCallback: (() -> Unit)? = null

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
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        items = candidates,
                        selectedPaths = candidates.map { c -> c.file.path }.toSet(),
                        inspectingItem = state.inspectingItem?.takeIf { prev ->
                            candidates.any { it.file.path == prev.file.path }
                        }
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    _uiState.update { it.copy(isLoading = false) }
                    throw e
                }
                _uiState.update { it.copy(isLoading = false) }
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.COMPRESS, "Could not scan compressible media", e)
                    ?: UiError(DiagnosticsSubsystem.COMPRESS, "Load Error", e.localizedMessage ?: "Failed")
            }
        }
    }

    fun inspectItem(item: CompressibleItem) {
        if (item.category != MediaCategory.IMAGE) return
        val q = _uiState.value.quality
        _uiState.update { it.copy(inspectingItem = item, isGeneratingPreview = true) }
        generatePreviewFor(item, q)
    }

    fun clearPreview() {
        _uiState.update { it.copy(inspectingItem = null, previewResult = null, isGeneratingPreview = false) }
    }

    private fun generatePreviewFor(item: CompressibleItem, quality: Int) {
        viewModelScope.launch {
            val result = mediaCompressor.previewCompressedImage(item.file, quality = quality)
            _uiState.update { state ->
                if (state.inspectingItem?.file?.path == item.file.path) {
                    state.copy(previewResult = result, isGeneratingPreview = false)
                } else {
                    state
                }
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

    fun setSelected(path: String, selected: Boolean) {
        _uiState.update { state ->
            val newSet = state.selectedPaths.toMutableSet()
            if (selected) newSet.add(path) else newSet.remove(path)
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
        val currentInspect = _uiState.value.inspectingItem
        _uiState.update {
            it.copy(
                quality = q,
                isGeneratingPreview = currentInspect != null
            )
        }
        if (currentInspect != null) {
            generatePreviewFor(currentInspect, q)
        }
    }

    fun setVideoPreset(preset: VideoCompressionPreset) {
        _uiState.update { it.copy(videoPreset = preset) }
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

    fun cancelCompression() {
        activeCancelCallback?.invoke()
        activeCancelCallback = null
        activeCompressionJob?.cancel()
        activeCompressionJob = null
        _uiState.update {
            it.copy(
                isCompressing = false,
                currentItemProgress = 0f,
                currentFileName = ""
            )
        }
    }

    fun compressSelected(onFinished: (succeeded: Int, freedBytes: Long) -> Unit) {
        val selected = _uiState.value.items.filter { it.file.path in _uiState.value.selectedPaths }
        if (selected.isEmpty()) return

        activeCompressionJob?.cancel()
        activeCompressionJob = viewModelScope.launch {
            _errorState.value = null
            _uiState.update {
                it.copy(
                    isCompressing = true,
                    progress = 0 to selected.size,
                    currentItemProgress = 0f,
                    currentFileName = ""
                )
            }
            var totalFreed = 0L
            var successCount = 0
            var failedCount = 0
            val compressedNames = mutableListOf<String>()
            try {
                val imageQuality = _uiState.value.quality
                val videoPreset = _uiState.value.videoPreset

                selected.forEachIndexed { idx, item ->
                    _uiState.update {
                        it.copy(
                            progress = (idx + 1) to selected.size,
                            currentItemProgress = 0f,
                            currentFileName = item.file.name
                        )
                    }
                    when (item.category) {
                        MediaCategory.IMAGE -> {
                            val res = mediaCompressor.compressImageFile(
                                file = item.file,
                                quality = imageQuality,
                                backupToRecycleBin = true
                            )
                            if (res.success) {
                                totalFreed += res.freedBytes
                                successCount++
                                compressedNames.add(item.file.name)
                            } else {
                                failedCount++
                            }
                            _uiState.update { it.copy(currentItemProgress = 1f) }
                        }
                        MediaCategory.VIDEO -> {
                            val res = mediaCompressor.compressVideoFile(
                                file = item.file,
                                preset = videoPreset,
                                backupToRecycleBin = true,
                                onProgress = { pct ->
                                    _uiState.update { it.copy(currentItemProgress = pct) }
                                },
                                onRegisterCancel = { cb -> activeCancelCallback = cb }
                            )
                            activeCancelCallback = null
                            if (res.success) {
                                totalFreed += res.freedBytes
                                successCount++
                                compressedNames.add(item.file.name)
                            } else {
                                failedCount++
                            }
                        }
                        else -> Unit
                    }
                }

                if (failedCount > 0) {
                    diagnostics?.logWarning(
                        DiagnosticsSubsystem.COMPRESS,
                        "$failedCount file(s) skipped (already optimal or unsupported codec)",
                        "Compressed $successCount file(s)"
                    )
                }

                val safePipeline = safeCleanupUseCase
                if (safePipeline != null && (successCount > 0 || totalFreed > 0L)) {
                    safePipeline.recordCompressionSavings(
                        toolSource = "MEDIA_COMPRESSOR",
                        summaryTitle = "Media Compressor ($successCount file${if (successCount == 1) "" else "s"})",
                        itemCount = successCount,
                        savedBytes = totalFreed,
                        sampleNames = compressedNames.take(4)
                    )
                } else {
                    if (totalFreed > 0L) {
                        settingsRepository?.recordFreedTowardGoal(totalFreed)
                    }
                    statsRepository.refresh()
                }
                _uiState.update {
                    it.copy(
                        isCompressing = false,
                        currentItemProgress = 0f,
                        currentFileName = "",
                        lastFreedBytes = totalFreed,
                        showSuccessDialog = true,
                        inspectingItem = null,
                        previewResult = null
                    )
                }
                loadCandidates()
                onFinished(successCount, totalFreed)
            } catch (e: CancellationException) {
                activeCancelCallback = null
                val safePipeline = safeCleanupUseCase
                if (safePipeline != null && (successCount > 0 || totalFreed > 0L)) {
                    safePipeline.recordCompressionSavings(
                        toolSource = "MEDIA_COMPRESSOR",
                        summaryTitle = "Media Compressor ($successCount file${if (successCount == 1) "" else "s"})",
                        itemCount = successCount,
                        savedBytes = totalFreed,
                        sampleNames = compressedNames.take(4)
                    )
                } else if (totalFreed > 0L) {
                    settingsRepository?.recordFreedTowardGoal(totalFreed)
                    statsRepository.refresh()
                }
                _uiState.update { it.copy(isCompressing = false, currentItemProgress = 0f, currentFileName = "") }
                throw e
            } catch (e: Exception) {
                activeCancelCallback = null
                _uiState.update { it.copy(isCompressing = false, currentItemProgress = 0f, currentFileName = "") }
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.COMPRESS, "Compression failed", e)
                    ?: UiError(DiagnosticsSubsystem.COMPRESS, "Compression Error", e.localizedMessage ?: "Failed")
                onFinished(0, 0L)
            }
        }
    }

    fun stripExifForSelectedPhotos(onFinished: (ExifStripSummary) -> Unit) {
        val stripper = exifPrivacyStripper ?: return
        val imagePaths = _uiState.value.items
            .filter { it.category == MediaCategory.IMAGE && it.file.path in _uiState.value.selectedPaths }
            .map { it.file.path }
        if (imagePaths.isEmpty()) {
            onFinished(ExifStripSummary(0, 0, 0, emptyList(), emptyList()))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCompressing = true, progress = 0 to imagePaths.size) }
            try {
                val summary = stripper.stripBatch(imagePaths, keepBackupInRecycleBin = true)
                statsRepository.refresh()
                _uiState.update { it.copy(isCompressing = false) }
                onFinished(summary)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    _uiState.update { it.copy(isCompressing = false) }
                    throw e
                }
                _uiState.update { it.copy(isCompressing = false) }
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.COMPRESS, "EXIF strip failed", e)
                onFinished(ExifStripSummary(0, 0, imagePaths.size, emptyList(), listOf(e.localizedMessage ?: "Failed")))
            }
        }
    }
}
