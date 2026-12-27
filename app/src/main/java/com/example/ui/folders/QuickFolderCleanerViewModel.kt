package com.example.ui.folders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.cleaner.FolderZipArchiver
import com.example.data.cleaner.QuickFolderItem
import com.example.data.cleaner.QuickFolderScanner
import com.example.data.cleaner.QuickFolderSource
import com.example.data.cleaner.ZipArchivePreview
import com.example.data.cleaner.ZipArchiveResult
import com.example.data.db.DuplicateDao
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScannedFileDao
import com.example.data.privacy.SecureShredResult
import com.example.data.privacy.SecureShredder
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.data.settings.SettingsRepository
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.TrashOutcome
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import com.example.ui.duplicates.DuplicatesViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class QuickFolderSourceFilter(val label: String, val source: QuickFolderSource?) {
    ALL("All Folders", null),
    WHATSAPP("WhatsApp", QuickFolderSource.WHATSAPP),
    DOWNLOADS("Downloads", QuickFolderSource.DOWNLOADS),
    SCREENSHOTS("Screenshots", QuickFolderSource.SCREENSHOTS),
    GRANTED("Granted", QuickFolderSource.GRANTED)
}

enum class QuickFolderAgeFilter(val label: String, val minDays: Int) {
    ALL("Any Age", 0),
    OLDER_7D("> 7d", 7),
    OLDER_30D("> 30d", 30),
    OLDER_90D("> 90d", 90)
}

enum class QuickFolderSort {
    LARGEST,
    OLDEST,
    NEWEST,
    NAME
}

fun filterAndSortQuickFolderItems(
    all: List<QuickFolderItem>,
    sourceFilter: QuickFolderSourceFilter,
    ageFilter: QuickFolderAgeFilter,
    searchQuery: String = "",
    sort: QuickFolderSort = QuickFolderSort.LARGEST
): List<QuickFolderItem> {
    val q = searchQuery.trim().lowercase()
    val filtered = all.filter { item ->
        val srcMatch = sourceFilter.source == null || item.source == sourceFilter.source
        val ageMatch = item.ageDays >= ageFilter.minDays
        val queryMatch = q.isEmpty() ||
            item.file.name.lowercase().contains(q) ||
            item.file.path.lowercase().contains(q)
        srcMatch && ageMatch && queryMatch
    }
    return when (sort) {
        QuickFolderSort.LARGEST -> filtered.sortedByDescending { it.file.sizeBytes }
        QuickFolderSort.OLDEST -> filtered.sortedByDescending { it.ageDays }
        QuickFolderSort.NEWEST -> filtered.sortedByDescending { it.file.modifiedMs }
        QuickFolderSort.NAME -> filtered.sortedBy { it.file.name.lowercase() }
    }
}

data class QuickFolderTrashSummary(
    val trashedIds: List<Long>,
    val count: Int,
    val freedBytes: Long,
    val failedCount: Int
)

data class QuickFolderUiState(
    val isScanning: Boolean = false,
    val isCleaning: Boolean = false,
    val allItems: List<QuickFolderItem> = emptyList(),
    val visibleItems: List<QuickFolderItem> = emptyList(),
    val countsBySource: Map<QuickFolderSource, Int> = emptyMap(),
    val sourceFilter: QuickFolderSourceFilter = QuickFolderSourceFilter.ALL,
    val ageFilter: QuickFolderAgeFilter = QuickFolderAgeFilter.ALL,
    val searchQuery: String = "",
    val sort: QuickFolderSort = QuickFolderSort.LARGEST,
    val selectedPaths: Set<String> = emptySet(),
    val hasScanned: Boolean = false
)

class QuickFolderCleanerViewModel(
    private val scanner: QuickFolderScanner,
    private val recycleBinManager: RecycleBinManager,
    private val trashUseCase: TrashUseCase,
    private val scannedFileDao: ScannedFileDao? = null,
    private val duplicateDao: DuplicateDao? = null,
    private val scanSessionDao: ScanSessionDao? = null,
    private val statsRepository: StatsRepository? = null,
    private val fileRepository: FileRepository? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val folderZipArchiver: FolderZipArchiver? = null,
    private val secureShredder: SecureShredder? = null,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickFolderUiState())
    val uiState: StateFlow<QuickFolderUiState> = _uiState.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    fun scan() {
        viewModelScope.launch {
            _errorState.value = null
            _uiState.update { it.copy(isScanning = true) }
            try {
                val protected = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
                val res = scanner.scan(protectedFolders = protected)
                val allowedItems = filterProtected(res.items, protected)
                val counts = allowedItems.groupingBy { it.source }.eachCount()
                val deletablePaths = allowedItems.filter { it.canDelete }.map { it.file.path }.toSet()
                _uiState.update { curr ->
                    val filtered = applyFilters(allowedItems, curr.sourceFilter, curr.ageFilter, curr.searchQuery, curr.sort)
                    curr.copy(
                        isScanning = false,
                        hasScanned = true,
                        allItems = allowedItems,
                        visibleItems = filtered,
                        countsBySource = counts,
                        selectedPaths = curr.selectedPaths.intersect(deletablePaths)
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Quick folder scan failed", e)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Folder Scan Error", e.localizedMessage ?: "Failed to scan folders")
                _uiState.update { it.copy(isScanning = false, hasScanned = true) }
            }
        }
    }

    fun setSourceFilter(filter: QuickFolderSourceFilter) {
        _uiState.update { curr ->
            curr.copy(
                sourceFilter = filter,
                visibleItems = applyFilters(curr.allItems, filter, curr.ageFilter, curr.searchQuery, curr.sort)
            )
        }
    }

    fun setAgeFilter(filter: QuickFolderAgeFilter) {
        _uiState.update { curr ->
            curr.copy(
                ageFilter = filter,
                visibleItems = applyFilters(curr.allItems, curr.sourceFilter, filter, curr.searchQuery, curr.sort)
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { curr ->
            curr.copy(
                searchQuery = query,
                visibleItems = applyFilters(curr.allItems, curr.sourceFilter, curr.ageFilter, query, curr.sort)
            )
        }
    }

    fun setSort(sort: QuickFolderSort) {
        _uiState.update { curr ->
            curr.copy(
                sort = sort,
                visibleItems = applyFilters(curr.allItems, curr.sourceFilter, curr.ageFilter, curr.searchQuery, sort)
            )
        }
    }

    fun resetFilters() {
        _uiState.update { curr ->
            curr.copy(
                sourceFilter = QuickFolderSourceFilter.ALL,
                ageFilter = QuickFolderAgeFilter.ALL,
                searchQuery = "",
                sort = QuickFolderSort.LARGEST,
                visibleItems = applyFilters(curr.allItems, QuickFolderSourceFilter.ALL, QuickFolderAgeFilter.ALL, "", QuickFolderSort.LARGEST)
            )
        }
    }

    fun toggleSelect(path: String) {
        _uiState.update { curr ->
            val item = curr.allItems.firstOrNull { it.file.path == path }
            if (item != null && !item.canDelete) return@update curr
            val next = curr.selectedPaths.toMutableSet()
            if (!next.add(path)) next.remove(path)
            curr.copy(selectedPaths = next)
        }
    }

    fun setSelected(path: String, selected: Boolean) {
        _uiState.update { curr ->
            if (selected) {
                val item = curr.allItems.firstOrNull { it.file.path == path }
                if (item != null && !item.canDelete) return@update curr
            }
            val next = if (selected) curr.selectedPaths + path else curr.selectedPaths - path
            curr.copy(selectedPaths = next)
        }
    }

    fun selectAllVisible() {
        _uiState.update { curr ->
            curr.copy(selectedPaths = curr.visibleItems.filter { it.canDelete }.map { it.file.path }.toSet())
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPaths = emptySet()) }
    }

    fun ignoreFolder(folderPath: String, onDone: () -> Unit = {}) {
        if (folderPath.isBlank()) return
        viewModelScope.launch {
            settingsRepository?.update { it.copy(protectedFolders = it.protectedFolders + folderPath) }
            val protectedNow = settingsRepository?.flow?.first()?.protectedFolders ?: setOf(folderPath)
            _uiState.update { curr ->
                val remaining = filterProtected(curr.allItems, protectedNow)
                val visible = applyFilters(remaining, curr.sourceFilter, curr.ageFilter, curr.searchQuery, curr.sort)
                curr.copy(
                    allItems = remaining,
                    visibleItems = visible,
                    countsBySource = remaining.groupingBy { it.source }.eachCount(),
                    selectedPaths = curr.selectedPaths.intersect(remaining.map { it.file.path }.toSet())
                )
            }
            onDone()
        }
    }

    fun undoIgnoreFolder(folderPath: String) {
        if (folderPath.isBlank()) return
        viewModelScope.launch {
            settingsRepository?.update { it.copy(protectedFolders = it.protectedFolders - folderPath) }
            scan()
        }
    }

    fun trashSelected(onDone: (QuickFolderTrashSummary) -> Unit) {
        val selected = _uiState.value.allItems.filter { it.canDelete && it.file.path in _uiState.value.selectedPaths }
        if (selected.isEmpty()) return
        trashItems(selected, onDone)
    }

    fun trashSingle(item: QuickFolderItem, onDone: (QuickFolderTrashSummary) -> Unit) {
        if (!item.canDelete) {
            onDone(QuickFolderTrashSummary(emptyList(), 0, 0L, 1))
            return
        }
        trashItems(listOf(item), onDone)
    }

    private fun trashItems(items: List<QuickFolderItem>, onDone: (QuickFolderTrashSummary) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCleaning = true) }
            val trashedIds = mutableListOf<Long>()
            var movedBytes = 0L
            var failedCount = 0

            try {
                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    val summary = safePipeline.execute(
                        action = CleanupAction.MOVE_TO_TRASH,
                        toolSource = "QUICK_FOLDERS",
                        summaryTitle = "Quick Folders (${items.size} file${if (items.size == 1) "" else "s"})",
                        candidates = items.map { CleanupCandidate(file = it.file) }
                    )
                    trashedIds.addAll(summary.trashIds)
                    movedBytes = summary.movedToTrashBytes
                    failedCount = summary.failedMessages.size + summary.skippedProtectedCount + summary.skippedStaleCount
                } else {
                    for (item in items) {
                        val outcome = recycleBinManager.moveToTrash(item.file)
                        when (outcome) {
                            is TrashOutcome.Ok -> {
                                trashedIds.add(outcome.entity.id)
                                movedBytes += item.file.sizeBytes
                                scannedFileDao?.delete(item.file.path)
                                duplicateDao?.removeMemberByPath(item.file.path)
                            }
                            is TrashOutcome.RequiresUserConsent -> {
                                recycleBinManager.discardStaged(outcome)
                                failedCount++
                                diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, "System delete confirmation required", item.file.path)
                            }
                            is TrashOutcome.Fail -> {
                                failedCount++
                                diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, outcome.reason, item.file.path)
                            }
                        }
                    }
                    if (movedBytes > 0L) {
                        val latest = scanSessionDao?.latestSnapshot()
                        if (latest != null) {
                            scanSessionDao?.update(latest.copy(movedToTrashBytes = latest.movedToTrashBytes + movedBytes))
                        }
                    }
                    statsRepository?.refresh()
                }
                val res = scanner.scan()
                val protected = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
                val allowedItems = filterProtected(res.items, protected)
                _uiState.update { curr ->
                    curr.copy(
                        isCleaning = false,
                        allItems = allowedItems,
                        visibleItems = applyFilters(allowedItems, curr.sourceFilter, curr.ageFilter, curr.searchQuery, curr.sort),
                        countsBySource = allowedItems.groupingBy { it.source }.eachCount(),
                        selectedPaths = emptySet()
                    )
                }
                if (failedCount > 0 && trashedIds.isEmpty()) {
                    _errorState.value = UiError(
                        DiagnosticsSubsystem.TRASH,
                        "Cleanup Blocked",
                        "$failedCount file(s) could not be moved to Recycle Bin.",
                        canRetry = true
                    )
                }
                onDone(QuickFolderTrashSummary(trashedIds, trashedIds.size, movedBytes, failedCount))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed cleaning folder items", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Clean Failed", e.localizedMessage ?: "Failed")
                _uiState.update { it.copy(isCleaning = false) }
                onDone(QuickFolderTrashSummary(trashedIds, trashedIds.size, movedBytes, items.size - trashedIds.size))
            }
        }
    }

    fun undoTrash(ids: List<Long>, onDone: (Int) -> Unit) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val restored = trashUseCase.restore(ids).restored
                statsRepository?.refresh()
                val res = scanner.scan()
                val protected = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
                val allowedItems = filterProtected(res.items, protected)
                _uiState.update { curr ->
                    curr.copy(
                        allItems = allowedItems,
                        visibleItems = applyFilters(allowedItems, curr.sourceFilter, curr.ageFilter, curr.searchQuery, curr.sort),
                        countsBySource = allowedItems.groupingBy { it.source }.eachCount()
                    )
                }
                onDone(restored)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Undo failed", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Restore Failed", e.localizedMessage ?: "Failed")
                onDone(0)
            }
        }
    }

    fun renameItem(item: QuickFolderItem, newName: String, onDone: (String) -> Unit) {
        val repo = fileRepository ?: return
        viewModelScope.launch {
            val ok = repo.renameFile(item.file.path, newName)
            if (ok) {
                scan()
                onDone("Renamed to $newName")
            } else {
                val msg = "Could not rename ${item.file.name}"
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, msg, item.file.path)
                _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Rename Failed", msg, item.file.path, false)
                onDone(msg)
            }
        }
    }

    fun estimateArchiveForSelected(): ZipArchivePreview? {
        val archiver = folderZipArchiver ?: return null
        val selected = _uiState.value.allItems.filter { it.file.path in _uiState.value.selectedPaths }
        if (selected.isEmpty()) return null
        return archiver.estimateSavings(selected.map { it.file })
    }

    fun archiveSelectedToZip(
        outputDir: File,
        onDone: (ZipArchiveResult) -> Unit
    ) {
        val archiver = folderZipArchiver ?: return
        val selected = _uiState.value.allItems.filter { it.file.path in _uiState.value.selectedPaths }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCleaning = true) }
            try {
                val baseName = when (_uiState.value.sourceFilter) {
                    QuickFolderSourceFilter.WHATSAPP -> "Safai_WhatsApp"
                    QuickFolderSourceFilter.DOWNLOADS -> "Safai_Downloads"
                    QuickFolderSourceFilter.SCREENSHOTS -> "Safai_Screenshots"
                    QuickFolderSourceFilter.GRANTED -> "Safai_GrantedFolders"
                    QuickFolderSourceFilter.ALL -> "Safai_QuickFolders"
                }
                val result = archiver.archiveFiles(
                    files = selected.map { it.file },
                    outputDir = outputDir,
                    archiveBaseName = baseName,
                    moveOriginalsToTrash = true
                )
                if (result.netSavedBytes > 0L) {
                    settingsRepository?.recordFreedTowardGoal(result.netSavedBytes)
                }
                statsRepository?.refresh()
                val res = scanner.scan()
                val protected = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
                val allowedItems = filterProtected(res.items, protected)
                _uiState.update { curr ->
                    curr.copy(
                        isCleaning = false,
                        allItems = allowedItems,
                        visibleItems = applyFilters(allowedItems, curr.sourceFilter, curr.ageFilter, curr.searchQuery, curr.sort),
                        countsBySource = allowedItems.groupingBy { it.source }.eachCount(),
                        selectedPaths = emptySet()
                    )
                }
                if (result.archivedCount == 0) {
                    result.error?.let { errMsg ->
                        _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Archive Failed", errMsg, canRetry = false)
                    }
                }
                onDone(result)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Archive failed"
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Quick folder ZIP failed", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Archive Failed", msg)
                _uiState.update { it.copy(isCleaning = false) }
                onDone(ZipArchiveResult(null, 0, 0L, 0L, 0L, emptyList(), listOf(msg)))
            }
        }
    }

    fun shredSingle(item: QuickFolderItem, onDone: (SecureShredResult) -> Unit) {
        val shredder = secureShredder ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isCleaning = true) }
            try {
                val result = shredder.shredFiles(listOf(item.file), passes = 2)
                if (result.shreddedBytes > 0L) {
                    settingsRepository?.recordFreedTowardGoal(result.shreddedBytes)
                }
                statsRepository?.refresh()
                val res = scanner.scan()
                val protected = settingsRepository?.flow?.first()?.protectedFolders.orEmpty()
                val allowedItems = filterProtected(res.items, protected)
                _uiState.update { curr ->
                    curr.copy(
                        isCleaning = false,
                        allItems = allowedItems,
                        visibleItems = applyFilters(allowedItems, curr.sourceFilter, curr.ageFilter, curr.searchQuery, curr.sort),
                        countsBySource = allowedItems.groupingBy { it.source }.eachCount(),
                        selectedPaths = curr.selectedPaths - item.file.path
                    )
                }
                if (result.shreddedCount == 0 && result.failures.isNotEmpty()) {
                    _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Secure Shred Failed", result.failures.first(), item.file.path, false)
                }
                onDone(result)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val msg = e.localizedMessage ?: "Secure shred failed"
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Secure shred failed", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Secure Shred Error", msg, item.file.path, false)
                _uiState.update { it.copy(isCleaning = false) }
                onDone(SecureShredResult(0, 0L, listOf(msg)))
            }
        }
    }

    private fun filterProtected(items: List<QuickFolderItem>, protectedFolders: Set<String>): List<QuickFolderItem> {
        if (protectedFolders.isEmpty()) return items
        return items.filterNot { DuplicatesViewModel.isPathProtected(it.file.path, protectedFolders) }
    }

    private fun applyFilters(
        all: List<QuickFolderItem>,
        sourceFilter: QuickFolderSourceFilter,
        ageFilter: QuickFolderAgeFilter,
        searchQuery: String,
        sort: QuickFolderSort
    ): List<QuickFolderItem> = filterAndSortQuickFolderItems(all, sourceFilter, ageFilter, searchQuery, sort)
}
