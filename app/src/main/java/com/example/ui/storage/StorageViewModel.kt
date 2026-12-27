package com.example.ui.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.StringResolver
import com.example.core.UiError
import com.example.data.cleaner.FolderZipArchiver
import com.example.data.cleaner.ZipArchiveResult
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.FileRepository
import com.example.data.repository.HomeStats
import com.example.data.repository.StatsRepository
import com.example.data.storage.StorageAnalyzer
import com.example.data.storage.StorageIndex
import com.example.data.storage.StorageIndexHolder
import com.example.data.storage.StorageSort
import com.example.data.settings.FolderColorTag
import com.example.data.settings.PinnedFolder
import com.example.data.settings.SettingsRepository
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.CleanupItemStatus
import com.example.domain.usecase.ComputeStorageDiffUseCase
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.StorageGrowthDiff
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class StorageUiState(
    val isAnalyzing: Boolean = false,
    val currentAnalyzingDir: String = "",
    val analyzedFilesCount: Int = 0,
    val index: StorageIndex? = null,
    val currentPath: String = "",
    val pathStack: List<String> = emptyList(),
    val sort: StorageSort = StorageSort.SIZE,
    val selectedNodes: Set<String> = emptySet(),
    val isSelectionMode: Boolean = false
)

data class StorageTrashSummary(
    val movedCount: Int,
    val trashIds: List<Long>,
    val blockedProtectedCount: Int = 0,
    val skippedGroupGuardCount: Int = 0,
    val failedCount: Int = 0,
    val isDuplicateOperation: Boolean = false,
    val firstFailure: String? = null
)

class StorageViewModel(
    private val storageAnalyzer: StorageAnalyzer,
    private val safeCleanupUseCase: SafeCleanupUseCase,
    @Suppress("unused") private val recycleBinManager: RecycleBinManager? = null,
    private val statsRepository: StatsRepository? = null,
    private val fileRepository: FileRepository? = null,
    private val trashUseCase: TrashUseCase? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val computeStorageDiffUseCase: ComputeStorageDiffUseCase? = null,
    private val folderZipArchiver: FolderZipArchiver? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val stringResolver: StringResolver? = null,
    private val settingsRepository: SettingsRepository? = null
) : ViewModel() {

    val pinnedFolders: StateFlow<List<PinnedFolder>> = (settingsRepository?.flow
        ?.let { flow -> kotlinx.coroutines.flow.flow { flow.collect { emit(it.pinnedFolders) } } }
        ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    private var analyzeJob: Job? = null

    init {
        refreshStorageDiff()
        settingsRepository?.let { repo ->
            viewModelScope.launch {
                val savedSort = runCatching {
                    StorageSort.valueOf(repo.flow.first().screenSortMemory.storageSort)
                }.getOrNull()
                if (savedSort != null) {
                    _uiState.update { it.copy(sort = savedSort) }
                }
            }
        }
    }

    private fun text(resId: Int, fallback: String, vararg args: Any): String =
        stringResolver?.get(resId, *args) ?: if (args.isEmpty()) fallback else fallback.format(*args)

    fun refreshStorageDiff() {
        viewModelScope.launch {
            _storageDiff.value = try {
                computeStorageDiffUseCase?.computeLatest()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, "Failed computing storage diff", e.localizedMessage)
                null
            }
        }
    }

    fun clearError() {
        _errorState.value = null
    }

    fun analyze() {
        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            _errorState.value = null
            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    currentAnalyzingDir = text(R.string.vm_storage_analysis_starting, "Starting storage analysis…"),
                    analyzedFilesCount = 0
                )
            }

            try {
                val index = storageAnalyzer.build { count, dir ->
                    _uiState.update {
                        it.copy(
                            analyzedFilesCount = count,
                            currentAnalyzingDir = dir
                        )
                    }
                }
                StorageIndexHolder.cachedIndex = index
                val startPath = index.roots.firstOrNull() ?: ""
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        index = index,
                        currentPath = startPath,
                        pathStack = if (startPath.isNotEmpty()) listOf(startPath) else emptyList()
                    )
                }
                refreshStorageDiff()
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isAnalyzing = false) }
                throw ce
            } catch (e: Exception) {
                _uiState.update { it.copy(isAnalyzing = false) }
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Storage analysis failed", e)
                    ?: UiError(
                        DiagnosticsSubsystem.STORAGE,
                        text(R.string.vm_storage_analysis_failed_title, "Analysis Failed"),
                        e.localizedMessage ?: text(R.string.vm_storage_analysis_failed_msg, "Failed to inspect storage")
                    )
            }
        }
    }

    fun navigateTo(path: String) {
        _uiState.update { state ->
            state.copy(
                currentPath = path,
                pathStack = state.pathStack + path
            )
        }
    }

    fun navigateUp(): Boolean {
        val currentStack = _uiState.value.pathStack
        if (currentStack.size > 1) {
            val newStack = currentStack.dropLast(1)
            _uiState.update {
                it.copy(
                    currentPath = newStack.last(),
                    pathStack = newStack
                )
            }
            return true
        }
        return false
    }

    fun navigateToBreadcrumb(targetPath: String) {
        val currentStack = _uiState.value.pathStack
        val targetIdx = currentStack.indexOf(targetPath)
        if (targetIdx != -1) {
            val newStack = currentStack.take(targetIdx + 1)
            _uiState.update {
                it.copy(
                    currentPath = targetPath,
                    pathStack = newStack
                )
            }
        }
    }

    fun setSort(sort: StorageSort) {
        _uiState.update { it.copy(sort = sort) }
        settingsRepository?.let { repo ->
            viewModelScope.launch {
                repo.updateScreenSortMemory { it.copy(storageSort = sort.name) }
            }
        }
    }

    fun togglePinnedFolder(path: String, label: String, colorHex: Long = FolderColorTag.TEAL.hex) {
        settingsRepository?.let { repo ->
            viewModelScope.launch {
                repo.togglePinnedFolder(path, label, colorHex)
            }
        }
    }

    fun updatePinnedFolderColor(path: String, colorHex: Long) {
        settingsRepository?.let { repo ->
            viewModelScope.launch {
                repo.updatePinnedFolderColor(path, colorHex)
            }
        }
    }

    fun toggleNodeSelection(path: String) {
        _uiState.update { state ->
            val updated = if (path in state.selectedNodes) state.selectedNodes - path else state.selectedNodes + path
            state.copy(selectedNodes = updated, isSelectionMode = updated.isNotEmpty())
        }
    }

    fun setNodeSelected(path: String, selected: Boolean) {
        _uiState.update { state ->
            val updated = if (selected) state.selectedNodes + path else state.selectedNodes - path
            state.copy(selectedNodes = updated, isSelectionMode = updated.isNotEmpty())
        }
    }

    fun selectAllInCurrentPath(paths: List<String>) {
        _uiState.update { state ->
            val updated = state.selectedNodes + paths
            state.copy(selectedNodes = updated, isSelectionMode = updated.isNotEmpty())
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedNodes = emptySet(), isSelectionMode = false) }
    }

    fun renameNode(path: String, newName: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val ok = try {
                if (fileRepository != null) {
                    fileRepository.renameFile(path, newName)
                } else {
                    withContext(ioDispatcher) {
                        if (!FileRepository.isValidSingleFileName(newName)) return@withContext false
                        val f = File(path)
                        val parent = f.parentFile ?: return@withContext false
                        val target = File(parent, newName)
                        f.exists() &&
                            target.canonicalFile.parentFile == parent.canonicalFile &&
                            !target.exists() &&
                            f.renameTo(target)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, "Rename failed for $path", e.localizedMessage)
                false
            }
            if (ok) {
                analyze()
                onResult(text(R.string.vm_storage_renamed_to, "Renamed to %1\$s", newName))
            } else {
                val msg = text(R.string.vm_storage_rename_failed_msg, "Unable to rename file to %1\$s", newName)
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, msg, path)
                _errorState.value = UiError(
                    DiagnosticsSubsystem.STORAGE,
                    text(R.string.vm_storage_rename_failed_title, "Rename Failed"),
                    msg,
                    path,
                    false
                )
                onResult(msg)
            }
        }
    }

    fun moveSelectedToTrash(onFinished: (Int) -> Unit) {
        moveSelectedToTrashDetailed { summary -> onFinished(summary.movedCount) }
    }

    fun moveSelectedToTrashWithIds(onFinished: (Int, List<Long>) -> Unit) {
        moveSelectedToTrashDetailed { summary -> onFinished(summary.movedCount, summary.trashIds) }
    }

    fun moveSelectedToTrashDetailed(
        operationKey: String? = null,
        onFinished: (StorageTrashSummary) -> Unit
    ) {
        val selected = _uiState.value.selectedNodes.toList()
        clearSelection()
        moveNodesToTrashDetailed(selected, operationKey = operationKey, onFinished = onFinished)
    }

    fun moveNodesToTrash(paths: List<String>, onFinished: (Int) -> Unit) {
        moveNodesToTrashDetailed(paths) { summary -> onFinished(summary.movedCount) }
    }

    fun moveNodesToTrashWithIds(paths: List<String>, onFinished: (Int, List<Long>) -> Unit) {
        moveNodesToTrashDetailed(paths) { summary -> onFinished(summary.movedCount, summary.trashIds) }
    }

    fun moveNodesToTrashDetailed(
        paths: List<String>,
        operationKey: String? = null,
        onFinished: (StorageTrashSummary) -> Unit
    ) {
        viewModelScope.launch {
            val normalizedPaths = paths.filter { it.isNotBlank() }.distinct().sorted()
            if (normalizedPaths.isEmpty()) {
                onFinished(StorageTrashSummary(movedCount = 0, trashIds = emptyList()))
                return@launch
            }
            try {
                val candidates = withContext(ioDispatcher) {
                    normalizedPaths.map { path ->
                        coroutineContext.ensureActive()
                        val isContent = path.startsWith("content://")
                        val f = File(path)
                        val isDir = !isContent && f.isDirectory
                        val name = if (isContent) path.substringAfterLast('/').ifBlank { "file" } else f.name.ifBlank { path }
                        CleanupCandidate(
                            file = MediaFile(
                                path = if (isContent) path else f.absolutePath,
                                name = name,
                                sizeBytes = if (!isContent && f.isFile) f.length() else 0L,
                                modifiedMs = if (!isContent && f.exists()) f.lastModified() else 0L,
                                category = MediaCategory.OTHER,
                                mime = null,
                                extension = name.substringAfterLast('.', "").lowercase(),
                                uri = if (isContent) path else null
                            ),
                            isDirectory = isDir
                        )
                    }
                }

                val opKey = operationKey?.takeIf { it.isNotBlank() }
                    ?: SafeCleanupUseCase.deterministicKey(
                        action = CleanupAction.MOVE_TO_TRASH,
                        toolSource = TOOL_SOURCE_STORAGE_EXPLORER,
                        paths = normalizedPaths,
                        nonce = (System.currentTimeMillis() / IDEMPOTENCY_BUCKET_MS).toString()
                    )

                val summaryTitle = if (candidates.size == 1) {
                    text(R.string.vm_storage_cleanup_single, "Storage Explorer · %1\$s", candidates.first().file.name)
                } else {
                    text(R.string.vm_storage_cleanup_batch, "Storage Explorer (%1\$d items)", candidates.size)
                }

                val summary = safeCleanupUseCase.execute(
                    action = CleanupAction.MOVE_TO_TRASH,
                    toolSource = TOOL_SOURCE_STORAGE_EXPLORER,
                    summaryTitle = summaryTitle,
                    candidates = candidates,
                    operationKey = opKey
                )

                val groupGuardCount = summary.outcomes.count { it.status == CleanupItemStatus.SKIPPED_GROUP_GUARD }
                val failedCount = summary.outcomes.count { it.status == CleanupItemStatus.FAILED }
                val result = StorageTrashSummary(
                    movedCount = summary.succeededCount,
                    trashIds = summary.trashIds,
                    blockedProtectedCount = summary.skippedProtectedCount,
                    skippedGroupGuardCount = groupGuardCount,
                    failedCount = failedCount,
                    isDuplicateOperation = summary.isDuplicateOperation,
                    firstFailure = summary.failedMessages.firstOrNull()
                )

                if (summary.succeededCount > 0) {
                    analyze()
                } else if (!summary.isDuplicateOperation && (summary.skippedProtectedCount > 0 || groupGuardCount > 0 || failedCount > 0)) {
                    val detailMsg = when {
                        summary.skippedProtectedCount > 0 ->
                            text(R.string.vm_storage_blocked_protected, "Blocked: %1\$d item(s) in protected folders.", summary.skippedProtectedCount)
                        groupGuardCount > 0 ->
                            text(R.string.vm_storage_blocked_group_guard, "Kept at least one copy in a duplicate group.")
                        else -> summary.failedMessages.firstOrNull()
                            ?: text(R.string.vm_storage_move_failed_msg, "Could not move selected items to Recycle Bin.")
                    }
                    _errorState.value = UiError(
                        subsystem = DiagnosticsSubsystem.TRASH,
                        title = text(R.string.vm_storage_move_blocked_title, "Nothing Moved"),
                        message = detailMsg,
                        canRetry = false
                    )
                }

                onFinished(result)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not move items to Recycle Bin", t)
                    ?: UiError(
                        DiagnosticsSubsystem.TRASH,
                        text(R.string.vm_storage_move_failed_title, "Move Failed"),
                        t.localizedMessage ?: text(R.string.vm_storage_move_failed_msg, "Could not move selected items to Recycle Bin.")
                    )
                onFinished(
                    StorageTrashSummary(
                        movedCount = 0,
                        trashIds = emptyList(),
                        failedCount = normalizedPaths.size,
                        firstFailure = t.localizedMessage
                    )
                )
            }
        }
    }

    fun undoTrash(ids: List<Long>, onFinished: (Int) -> Unit) {
        val tu = trashUseCase ?: return
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val res = tu.restore(ids)
                statsRepository?.refresh()
                analyze()
                onFinished(res.restored)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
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
                        text(R.string.vm_storage_move_failed_title, "Move Failed"),
                        res.failed.first(),
                        canRetry = false
                    )
                }
                onFinished(res)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed")
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Batch move failed", t)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, text(R.string.vm_storage_move_error_title, "Move Error"), msg)
                onFinished(FileRepository.MoveResult(emptyList(), listOf(msg)))
            }
        }
    }

    fun undoMove(movedPairs: List<Pair<String, String>>, onFinished: (Int) -> Unit) {
        val repo = fileRepository ?: return
        if (movedPairs.isEmpty()) return
        viewModelScope.launch {
            try {
                val restored = repo.undoMove(movedPairs)
                statsRepository?.refresh()
                analyze()
                onFinished(restored)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Undo move failed", t)
                onFinished(0)
            }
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
                val (files, baseName) = withContext(ioDispatcher) {
                    val target = File(nodePath)
                    val collected = if (target.isDirectory) {
                        target.walkTopDown()
                            .filter { it.isFile }
                            .map { f ->
                                coroutineContext.ensureActive()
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
                    collected to target.name.substringBeforeLast('.').ifBlank { "Safai_Archive" }
                }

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
                        _errorState.value = UiError(
                            DiagnosticsSubsystem.STORAGE,
                            text(R.string.vm_storage_archive_failed_title, "Archive Failed"),
                            errMsg,
                            canRetry = false
                        )
                    }
                }
                onFinished(res)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed")
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "ZIP Archive failed", t)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, text(R.string.vm_storage_archive_failed_title, "Archive Failed"), msg)
                onFinished(ZipArchiveResult(null, 0, 0L, 0L, 0L, emptyList(), listOf(msg)))
            }
        }
    }

    companion object {
        const val TOOL_SOURCE_STORAGE_EXPLORER = "STORAGE_EXPLORER"
        private const val IDEMPOTENCY_BUCKET_MS = 2_000L
    }
}
