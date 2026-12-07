package com.example.ui.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.cleaner.FolderZipArchiver
import com.example.data.cleaner.ZipArchiveResult
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.FileRepository
import com.example.data.repository.HomeStats
import com.example.data.repository.StatsRepository
import com.example.data.storage.*
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.TrashOutcome
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.ComputeStorageDiffUseCase
import com.example.domain.usecase.StorageGrowthDiff
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class StorageUiState(
    val isAnalyzing: Boolean = false,
    val currentAnalyzingDir: String = "",
    val analyzedFilesCount: Int = 0,
    val index: StorageIndex? = null,
    val currentPath: String = "",
    val pathStack: List<String> = emptyList(),
    val sort: StorageSort = StorageSort.SIZE,
    val selectedNodes: Set<String> = emptySet(), // paths
    val isSelectionMode: Boolean = false
)

class StorageViewModel(
    private val storageAnalyzer: StorageAnalyzer,
    private val recycleBinManager: RecycleBinManager,
    private val statsRepository: StatsRepository? = null,
    private val fileRepository: FileRepository? = null,
    private val trashUseCase: TrashUseCase? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val computeStorageDiffUseCase: ComputeStorageDiffUseCase? = null,
    private val folderZipArchiver: FolderZipArchiver? = null
) : ViewModel() {

    val stats: StateFlow<HomeStats?> = statsRepository?.stats?.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    ) ?: MutableStateFlow(null)

    val scanHistory: StateFlow<List<ScanSessionEntity>> = statsRepository?.scanHistory()?.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    ) ?: MutableStateFlow(emptyList())

    private val _uiState = MutableStateFlow(
        StorageUiState(
            index = StorageIndexHolder.cachedIndex,
            currentPath = StorageIndexHolder.cachedIndex?.roots?.firstOrNull() ?: ""
        )
    )
    val uiState: StateFlow<StorageUiState> = _uiState.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    private val _storageDiff = MutableStateFlow<StorageGrowthDiff?>(null)
    val storageDiff: StateFlow<StorageGrowthDiff?> = _storageDiff.asStateFlow()

    init {
        refreshStorageDiff()
    }

    fun refreshStorageDiff() {
        viewModelScope.launch {
            _storageDiff.value = runCatching { computeStorageDiffUseCase?.computeLatest() }.getOrNull()
        }
    }

    fun clearError() {
        _errorState.value = null
    }

    fun analyze() {
        viewModelScope.launch {
            _errorState.value = null
            _uiState.value = _uiState.value.copy(
                isAnalyzing = true,
                currentAnalyzingDir = "Starting storage analysis...",
                analyzedFilesCount = 0
            )

            try {
                val index = storageAnalyzer.build { count, dir ->
                    _uiState.value = _uiState.value.copy(
                        analyzedFilesCount = count,
                        currentAnalyzingDir = dir
                    )
                }
                StorageIndexHolder.cachedIndex = index
                val startPath = index.roots.firstOrNull() ?: ""
                _uiState.value = _uiState.value.copy(
                    isAnalyzing = false,
                    index = index,
                    currentPath = startPath,
                    pathStack = if (startPath.isNotEmpty()) listOf(startPath) else emptyList()
                )
                refreshStorageDiff()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isAnalyzing = false)
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Storage analysis failed", e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Analysis Failed", e.localizedMessage ?: "Failed to inspect storage")
            }
        }
    }

    fun navigateTo(path: String) {
        val currentStack = _uiState.value.pathStack.toMutableList()
        currentStack.add(path)
        _uiState.value = _uiState.value.copy(
            currentPath = path,
            pathStack = currentStack
        )
    }

    fun navigateUp(): Boolean {
        val currentStack = _uiState.value.pathStack.toMutableList()
        if (currentStack.size > 1) {
            currentStack.removeAt(currentStack.size - 1)
            val parent = currentStack.last()
            _uiState.value = _uiState.value.copy(
                currentPath = parent,
                pathStack = currentStack
            )
            return true
        }
        return false
    }

    fun navigateToBreadcrumb(targetPath: String) {
        val currentStack = _uiState.value.pathStack
        val targetIdx = currentStack.indexOf(targetPath)
        if (targetIdx != -1) {
            val newStack = currentStack.take(targetIdx + 1)
            _uiState.value = _uiState.value.copy(
                currentPath = targetPath,
                pathStack = newStack
            )
        }
    }

    fun setSort(sort: StorageSort) {
        _uiState.value = _uiState.value.copy(sort = sort)
    }

    fun toggleNodeSelection(path: String) {
        val current = _uiState.value.selectedNodes.toMutableSet()
        if (path in current) current.remove(path) else current.add(path)
        _uiState.value = _uiState.value.copy(
            selectedNodes = current,
            isSelectionMode = current.isNotEmpty()
        )
    }

    fun setNodeSelected(path: String, selected: Boolean) {
        val current = _uiState.value.selectedNodes.toMutableSet()
        if (selected) current.add(path) else current.remove(path)
        _uiState.value = _uiState.value.copy(
            selectedNodes = current,
            isSelectionMode = current.isNotEmpty()
        )
    }

    fun selectAllInCurrentPath(paths: List<String>) {
        val current = _uiState.value.selectedNodes.toMutableSet()
        current.addAll(paths)
        _uiState.value = _uiState.value.copy(
            selectedNodes = current,
            isSelectionMode = current.isNotEmpty()
        )
    }

    fun clearSelection() {
        _uiState.value = _uiState.value.copy(
            selectedNodes = emptySet(),
            isSelectionMode = false
        )
    }

    fun renameNode(path: String, newName: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val ok = if (fileRepository != null) {
                fileRepository.renameFile(path, newName)
            } else {
                val f = File(path)
                val target = f.parentFile?.let { File(it, newName) }
                f.exists() && target != null && !target.exists() && f.renameTo(target)
            }
            if (ok) {
                analyze()
                onResult("Renamed to $newName")
            } else {
                val msg = "Unable to rename file to $newName"
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, msg, path)
                _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Rename Failed", msg, path, false)
                onResult(msg)
            }
        }
    }

    fun moveSelectedToTrash(onFinished: (Int) -> Unit) {
        viewModelScope.launch {
            try {
                val selected = _uiState.value.selectedNodes
                var moved = 0
                for (p in selected) {
                    val f = File(p)
                    if (f.isFile) {
                        val mediaFile = MediaFile(
                            path = f.absolutePath,
                            name = f.name,
                            sizeBytes = f.length(),
                            modifiedMs = f.lastModified(),
                            category = MediaCategory.OTHER,
                            mime = null,
                            extension = f.name.substringAfterLast('.', "")
                        )
                        if (recycleBinManager.moveToTrash(mediaFile) is TrashOutcome.Ok) {
                            moved++
                        }
                    } else if (f.isDirectory) {
                        var allChildrenMoved = true
                        f.walkBottomUp().forEach { child ->
                            if (child.isFile) {
                                val mediaFile = MediaFile(
                                    path = child.absolutePath,
                                    name = child.name,
                                    sizeBytes = child.length(),
                                    modifiedMs = child.lastModified(),
                                    category = MediaCategory.OTHER,
                                    mime = null,
                                    extension = child.name.substringAfterLast('.', "")
                                )
                                if (recycleBinManager.moveToTrash(mediaFile) is TrashOutcome.Ok) {
                                    moved++
                                } else {
                                    allChildrenMoved = false
                                }
                            }
                        }
                        if (allChildrenMoved) {
                            f.walkBottomUp().forEach { dir ->
                                if (dir.isDirectory && dir.listFiles()?.isEmpty() == true) {
                                    dir.delete()
                                }
                            }
                        }
                    }
                }
                clearSelection()
                analyze() // Refresh storage index
                onFinished(moved)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not move selected items", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Move Failed", t.localizedMessage ?: "Failed")
                clearSelection()
                onFinished(0)
            }
        }
    }

    fun moveSelectedToTrashWithIds(onFinished: (Int, List<Long>) -> Unit) {
        val selected = _uiState.value.selectedNodes.toList()
        clearSelection()
        moveNodesToTrashWithIds(selected, onFinished)
    }

    fun moveNodesToTrash(paths: List<String>, onFinished: (Int) -> Unit) {
        moveNodesToTrashWithIds(paths) { moved, _ -> onFinished(moved) }
    }

    fun moveNodesToTrashWithIds(paths: List<String>, onFinished: (Int, List<Long>) -> Unit) {
        viewModelScope.launch {
            try {
                var moved = 0
                val ids = mutableListOf<Long>()
                for (p in paths) {
                    val f = File(p)
                    if (f.isFile) {
                        val mediaFile = MediaFile(
                            path = f.absolutePath,
                            name = f.name,
                            sizeBytes = f.length(),
                            modifiedMs = f.lastModified(),
                            category = MediaCategory.OTHER,
                            mime = null,
                            extension = f.name.substringAfterLast('.', "")
                        )
                        val outcome = recycleBinManager.moveToTrash(mediaFile)
                        if (outcome is TrashOutcome.Ok) {
                            ids.add(outcome.entity.id)
                            moved++
                        }
                    } else if (f.isDirectory) {
                        var allChildrenMoved = true
                        f.walkBottomUp().forEach { child ->
                            if (child.isFile) {
                                val mediaFile = MediaFile(
                                    path = child.absolutePath,
                                    name = child.name,
                                    sizeBytes = child.length(),
                                    modifiedMs = child.lastModified(),
                                    category = MediaCategory.OTHER,
                                    mime = null,
                                    extension = child.name.substringAfterLast('.', "")
                                )
                                val outcome = recycleBinManager.moveToTrash(mediaFile)
                                if (outcome is TrashOutcome.Ok) {
                                    ids.add(outcome.entity.id)
                                    moved++
                                } else {
                                    allChildrenMoved = false
                                }
                            }
                        }
                        if (allChildrenMoved) {
                            f.walkBottomUp().forEach { dir ->
                                if (dir.isDirectory && dir.listFiles()?.isEmpty() == true) {
                                    dir.delete()
                                }
                            }
                        }
                    }
                }
                statsRepository?.refresh()
                analyze()
                onFinished(moved, ids)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not move items to Recycle Bin", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Move Failed", t.localizedMessage ?: "Failed")
                onFinished(0, emptyList())
            }
        }
    }

    fun undoTrash(ids: List<Long>, onFinished: (Int) -> Unit) {
        val tu = trashUseCase ?: return
        if (ids.isEmpty()) return
        viewModelScope.launch {
            runCatching { tu.restore(ids) }
                .onSuccess { res ->
                    statsRepository?.refresh()
                    analyze()
                    onFinished(res.restored)
                }
                .onFailure { t ->
                    _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Restore failed", t)
                    onFinished(0)
                }
        }
    }

    fun moveFilesToDirectory(
        paths: List<String>,
        targetDir: File,
        onFinished: (FileRepository.MoveResult) -> Unit
    ) {
        val repo = fileRepository ?: return
        viewModelScope.launch {
            try {
                val res = repo.moveFiles(paths, targetDir)
                clearSelection()
                statsRepository?.refresh()
                if (res.movedPairs.isNotEmpty()) {
                    analyze()
                }
                if (res.failed.isNotEmpty() && res.movedPairs.isEmpty()) {
                    _errorState.value = UiError(
                        DiagnosticsSubsystem.STORAGE,
                        "Move Failed",
                        res.failed.first(),
                        canRetry = false
                    )
                }
                onFinished(res)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Batch move failed", t)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Move Error", t.localizedMessage ?: "Failed")
                onFinished(FileRepository.MoveResult(emptyList(), listOf(t.localizedMessage ?: "Failed")))
            }
        }
    }

    fun undoMove(movedPairs: List<Pair<String, String>>, onFinished: (Int) -> Unit) {
        val repo = fileRepository ?: return
        if (movedPairs.isEmpty()) return
        viewModelScope.launch {
            val restored = repo.undoMove(movedPairs)
            statsRepository?.refresh()
            analyze()
            onFinished(restored)
        }
    }

    fun archiveNodeToZip(
        nodePath: String,
        outputDir: File,
        onFinished: (ZipArchiveResult) -> Unit
    ) {
        val archiver = folderZipArchiver ?: return
        viewModelScope.launch {
            try {
                val target = File(nodePath)
                val files = if (target.isDirectory) {
                    target.walkTopDown()
                        .filter { it.isFile }
                        .map { f ->
                            MediaFile(
                                path = f.absolutePath,
                                name = f.name,
                                sizeBytes = f.length(),
                                modifiedMs = f.lastModified(),
                                category = MediaCategory.OTHER,
                                mime = null,
                                extension = f.extension.lowercase()
                            )
                        }
                        .toList()
                } else if (target.isFile) {
                    listOf(
                        MediaFile(
                            path = target.absolutePath,
                            name = target.name,
                            sizeBytes = target.length(),
                            modifiedMs = target.lastModified(),
                            category = MediaCategory.OTHER,
                            mime = null,
                            extension = target.extension.lowercase()
                        )
                    )
                } else {
                    emptyList()
                }

                val baseName = target.name.substringBeforeLast('.').ifBlank { "Safai_Archive" }
                val res = archiver.archiveFiles(
                    files = files,
                    outputDir = outputDir,
                    archiveBaseName = baseName,
                    moveOriginalsToTrash = true
                )
                if (res.archivedCount > 0) {
                    statsRepository?.refresh()
                    analyze()
                } else {
                    res.error?.let { errMsg ->
                        _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Archive Failed", errMsg, canRetry = false)
                    }
                }
                onFinished(res)
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "ZIP Archive failed", t)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Archive Failed", t.localizedMessage ?: "Failed")
                onFinished(ZipArchiveResult(null, 0, 0L, 0L, 0L, emptyList(), listOf(t.localizedMessage ?: "Failed")))
            }
        }
    }
}
