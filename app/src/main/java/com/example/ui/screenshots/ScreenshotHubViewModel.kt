package com.example.ui.screenshots

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.data.db.ScannedFileDao
import com.example.data.db.ScreenshotOcrDao
import com.example.data.quality.ScreenshotOcrIndexer
import com.example.data.repository.toMediaFile
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultRepository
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

data class ScreenshotHubUiState(
    val isLoading: Boolean = true,
    val allItems: List<ScreenshotHubItem> = emptyList(),
    val selectedBucket: ScreenshotBucket = ScreenshotBucket.ALL,
    val searchQuery: String = "",
    val selectedPaths: Set<String> = emptySet(),
    val isScanningOcr: Boolean = false,
    val ocrProgress: Pair<Int, Int> = 0 to 0,
    val isWorking: Boolean = false
) {
    val visibleItems: List<ScreenshotHubItem>
        get() = ScreenshotClassifier.filterItems(allItems, selectedBucket, searchQuery)

    val indexedCount: Int
        get() = allItems.count { it.isIndexed }

    val selectedBytes: Long
        get() = allItems.filter { it.file.path in selectedPaths }.sumOf { it.file.sizeBytes }

    val bucketCounts: Map<ScreenshotBucket, Int>
        get() = ScreenshotBucket.entries.associateWith { bucket ->
            if (bucket == ScreenshotBucket.ALL) allItems.size
            else allItems.count { it.bucket == bucket }
        }
}

class ScreenshotHubViewModel(
    private val scannedFileDao: ScannedFileDao,
    private val screenshotOcrDao: ScreenshotOcrDao,
    private val screenshotOcrIndexer: ScreenshotOcrIndexer,
    private val safeCleanupUseCase: SafeCleanupUseCase,
    private val trashUseCase: TrashUseCase,
    private val vaultRepository: VaultRepository,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScreenshotHubUiState())
    val uiState: StateFlow<ScreenshotHubUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val images = scannedFileDao.byCategory("IMAGE")
                val ocr = screenshotOcrDao.all()
                val items = ScreenshotClassifier.buildItems(images, ocr)
                val validPaths = items.map { it.file.path }.toSet()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        allItems = items,
                        selectedPaths = it.selectedPaths.intersect(validPaths)
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Screenshot hub load failed", e)
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun selectBucket(bucket: ScreenshotBucket) {
        _uiState.update { it.copy(selectedBucket = bucket) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleSelection(path: String) {
        _uiState.update { state ->
            val next = if (path in state.selectedPaths) state.selectedPaths - path else state.selectedPaths + path
            state.copy(selectedPaths = next)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun scanUnindexed(onDone: (Int) -> Unit) {
        if (_uiState.value.isScanningOcr) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningOcr = true, ocrProgress = 0 to 0) }
            try {
                val candidates = _uiState.value.allItems
                    .filter { !it.isIndexed }
                    .map { it.file.path to it.file.modifiedMs }
                val indexed = screenshotOcrIndexer.indexCandidates(
                    candidates = candidates,
                    maxPerBatch = 60,
                    onProgress = { p ->
                        _uiState.update { it.copy(ocrProgress = p.indexedNow to p.totalPending) }
                    }
                )
                refresh()
                onDone(indexed)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Screenshot OCR indexing failed", e)
                onDone(0)
            } finally {
                _uiState.update { it.copy(isScanningOcr = false) }
            }
        }
    }

    fun trashSelected(onDone: (Int, List<Long>) -> Unit) {
        val paths = _uiState.value.selectedPaths
        if (paths.isEmpty() || _uiState.value.isWorking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            try {
                val candidates = _uiState.value.allItems
                    .filter { it.file.path in paths }
                    .map { CleanupCandidate(file = it.file.toMediaFile()) }
                val summary = safeCleanupUseCase.execute(
                    action = CleanupAction.MOVE_TO_TRASH,
                    toolSource = "PHOTO_AUDIT",
                    summaryTitle = "Screenshot Hub Cleanup",
                    candidates = candidates
                )
                _uiState.update { it.copy(selectedPaths = emptySet()) }
                refresh()
                onDone(summary.succeededCount, summary.trashIds)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Screenshot trash failed", e)
                onDone(0, emptyList())
            } finally {
                _uiState.update { it.copy(isWorking = false) }
            }
        }
    }

    fun vaultSelected(onDone: (Int) -> Unit) {
        val paths = _uiState.value.selectedPaths.toList()
        if (paths.isEmpty() || _uiState.value.isWorking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true) }
            var moved = 0
            try {
                paths.forEach { path ->
                    val res = vaultRepository.importFromPath(path, deleteOriginal = true)
                    if (res is VaultImportResult.Success) moved++
                }
                _uiState.update { it.copy(selectedPaths = emptySet()) }
                refresh()
                onDone(moved)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Screenshot vault move failed", e)
                onDone(moved)
            } finally {
                _uiState.update { it.copy(isWorking = false) }
            }
        }
    }

    fun undoTrash(ids: List<Long>, onDone: () -> Unit) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            runCatching { trashUseCase.restore(ids) }
            refresh()
            onDone()
        }
    }
}
