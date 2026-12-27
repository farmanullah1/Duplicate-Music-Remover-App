package com.example.ui.junk

import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScannedFileDao
import com.example.data.db.ScannedFileEntity
import com.example.data.junk.JunkScanner
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import com.example.core.ProtectedPathMatcher
import com.example.data.repository.CleanupHistoryRepository
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import kotlin.coroutines.coroutineContext

data class CleanResult(
    val freedBytes: Long,
    val details: List<Pair<String, Long>>,
    val filesCount: Int = 0,
    val totalFreedBytes: Long = 0L,
    val unlockedMilestone: SavingsMilestone? = null,
    val movedToTrashBytes: Long = 0L,
    val permanentlyDeletedBytes: Long = 0L
)

enum class JunkSelectionPreset {
    ULTRA_SAFE,
    STANDARD,
    ALL,
    NONE
}

val JUNK_RECYCLE_BIN_KINDS: Set<JunkKind> = setOf(
    JunkKind.APK_INSTALLER,
    JunkKind.MESSAGING_MEDIA,
    JunkKind.SCREENSHOTS,
    JunkKind.OLD_DOWNLOADS,
    JunkKind.ORPHANED_FOLDERS
)

val JUNK_ULTRA_SAFE_KINDS: Set<JunkKind> = setOf(
    JunkKind.TEMP_LOG,
    JunkKind.THUMBNAILS,
    JunkKind.EMPTY_FILE,
    JunkKind.EMPTY_FOLDER,
    JunkKind.APP_CACHE,
    JunkKind.INCOMPLETE_DOWNLOAD
)

data class JunkSelectionBreakdown(
    val recycleBinBytes: Long,
    val permanentBytes: Long,
    val recycleBinCount: Int,
    val permanentCount: Int
) {
    val totalBytes: Long get() = recycleBinBytes + permanentBytes
    val totalCount: Int get() = recycleBinCount + permanentCount
}

fun selectKindsForPreset(
    categories: List<JunkCategoryResult>,
    preset: JunkSelectionPreset
): Set<JunkKind> {
    val deletable = categories.filter { it.items.isEmpty() || it.items.any { item -> item.canDelete } }
    return when (preset) {
        JunkSelectionPreset.ULTRA_SAFE -> deletable.filter { it.kind in JUNK_ULTRA_SAFE_KINDS }.map { it.kind }.toSet()
        JunkSelectionPreset.STANDARD -> deletable.filter { it.preselected }.map { it.kind }.toSet()
        JunkSelectionPreset.ALL -> deletable.map { it.kind }.toSet()
        JunkSelectionPreset.NONE -> emptySet()
    }
}

fun computeJunkSelectionBreakdown(
    categories: List<JunkCategoryResult>,
    selectedKinds: Set<JunkKind>
): JunkSelectionBreakdown {
    var recycleBytes = 0L
    var permanentBytes = 0L
    var recycleCount = 0
    var permanentCount = 0
    for (cat in categories) {
        if (cat.kind !in selectedKinds) continue
        val deletable = cat.items.filter { it.canDelete }
        val bytes = deletable.sumOf { it.sizeBytes }
        if (cat.kind in JUNK_RECYCLE_BIN_KINDS) {
            recycleBytes += bytes
            recycleCount += deletable.size
        } else {
            permanentBytes += bytes
            permanentCount += deletable.size
        }
    }
    return JunkSelectionBreakdown(
        recycleBinBytes = recycleBytes,
        permanentBytes = permanentBytes,
        recycleBinCount = recycleCount,
        permanentCount = permanentCount
    )
}

class JunkViewModel(
    private val junkScanner: JunkScanner,
    private val fileOps: FileOps,
    private val trashUseCase: TrashUseCase,
    private val recycleBinManager: RecycleBinManager,
    private val scanSessionDao: ScanSessionDao,
    private val settingsRepository: SettingsRepository,
    private val statsRepository: StatsRepository? = null,
    private val fileRepository: FileRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val scannedFileDao: ScannedFileDao? = null,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null,
    private val cleanupHistoryRepository: CleanupHistoryRepository? = null
) : ViewModel() {

    val settings = settingsRepository.flow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettings()
    )

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _currentScanningDir = MutableStateFlow("")
    val currentScanningDir: StateFlow<String> = _currentScanningDir.asStateFlow()

    private val _junkCategories = MutableStateFlow<List<JunkCategoryResult>>(emptyList())
    val junkCategories: StateFlow<List<JunkCategoryResult>> = _junkCategories.asStateFlow()

    private val _selectedKinds = MutableStateFlow<Set<JunkKind>>(emptySet())
    val selectedKinds: StateFlow<Set<JunkKind>> = _selectedKinds.asStateFlow()

    private val _largeFiles = MutableStateFlow<List<JunkItem>>(emptyList())
    val largeFiles: StateFlow<List<JunkItem>> = _largeFiles.asStateFlow()

    private val _selectedLargeFiles = MutableStateFlow<Set<String>>(emptySet())
    val selectedLargeFiles: StateFlow<Set<String>> = _selectedLargeFiles.asStateFlow()

    private val _cleanResult = MutableStateFlow<CleanResult?>(null)
    val cleanResult: StateFlow<CleanResult?> = _cleanResult.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    private val _largeThresholdMb = MutableStateFlow(100)

    @OptIn(ExperimentalCoroutinesApi::class)
    val pagedLargeFiles: Flow<PagingData<ScannedFileEntity>> = _largeThresholdMb
        .flatMapLatest { mb ->
            val dao = scannedFileDao
            if (dao == null) {
                flowOf(PagingData.empty())
            } else {
                Pager(
                    PagingConfig(pageSize = 60, prefetchDistance = 20, enablePlaceholders = false)
                ) {
                    dao.pagedLargeFiles(mb.toLong() * 1024L * 1024L)
                }.flow
            }
        }
        .cachedIn(viewModelScope)

    fun clearError() {
        _errorState.value = null
    }

    fun scanJunk() {
        viewModelScope.launch {
            _errorState.value = null
            _isScanning.value = true
            try {
                val currentSettings = settingsRepository.flow.first()
                val results = junkScanner.scan(currentSettings) { dir ->
                    _currentScanningDir.value = dir
                }
                _junkCategories.value = results
                _selectedKinds.value = results
                    .filter { it.preselected && (it.items.isEmpty() || it.items.any { item -> item.canDelete }) }
                    .map { it.kind }
                    .toSet()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Junk scan failed", t)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Junk Scan Error", t.localizedMessage ?: "Scan failed")
            } finally {
                _isScanning.value = false
                _currentScanningDir.value = ""
            }
        }
    }

    fun loadLargeFiles(minSizeMb: Int) {
        _largeThresholdMb.value = minSizeMb
        viewModelScope.launch {
            try {
                val list = junkScanner.findLargeFiles(minSizeMb)
                _largeFiles.value = list
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.SCAN, "Could not load large files", t)
                    ?: UiError(DiagnosticsSubsystem.SCAN, "Large Files Error", t.localizedMessage ?: "Failed to load")
            }
        }
    }

    fun toggleCategory(kind: JunkKind) {
        val category = _junkCategories.value.firstOrNull { it.kind == kind }
        if (category != null && category.items.isNotEmpty() && category.items.none { it.canDelete }) {
            return
        }
        val current = _selectedKinds.value.toMutableSet()
        if (kind in current) current.remove(kind) else current.add(kind)
        _selectedKinds.value = current
    }

    fun clearSelectedKinds() {
        _selectedKinds.value = emptySet()
    }

    fun applySelectionPreset(preset: JunkSelectionPreset) {
        _selectedKinds.value = selectKindsForPreset(_junkCategories.value, preset)
    }

    fun toggleLargeFileSelection(path: String) {
        val current = _selectedLargeFiles.value.toMutableSet()
        if (path in current) current.remove(path) else current.add(path)
        _selectedLargeFiles.value = current
    }

    fun setLargeFileSelected(path: String, selected: Boolean) {
        val current = _selectedLargeFiles.value.toMutableSet()
        if (selected) current.add(path) else current.remove(path)
        _selectedLargeFiles.value = current
    }

    fun selectAllLargeFiles(paths: Collection<String>) {
        val current = _selectedLargeFiles.value.toMutableSet()
        current.addAll(paths)
        _selectedLargeFiles.value = current
    }

    fun setLargeFilesSelected(paths: Collection<String>, selected: Boolean) {
        val current = _selectedLargeFiles.value.toMutableSet()
        if (selected) current.addAll(paths) else current.removeAll(paths.toSet())
        _selectedLargeFiles.value = current
    }

    fun clearSelectedLargeFiles() {
        _selectedLargeFiles.value = emptySet()
    }

    fun ignoreFolder(folderPath: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(protectedFolders = it.protectedFolders + folderPath) }
            _largeFiles.value = _largeFiles.value.filterNot { it.path.startsWith("$folderPath/") || it.path == folderPath }
            _selectedLargeFiles.value = _selectedLargeFiles.value.filterNot { it.startsWith("$folderPath/") }.toSet()
            onDone()
        }
    }

    fun undoIgnoreFolder(folderPath: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(protectedFolders = it.protectedFolders - folderPath) }
            loadLargeFiles(_largeThresholdMb.value)
        }
    }

    private val recycleBinKinds = JUNK_RECYCLE_BIN_KINDS

    private fun junkKindToMediaCategory(kind: JunkKind): MediaCategory = when (kind) {
        JunkKind.APK_INSTALLER -> MediaCategory.APK
        JunkKind.SCREENSHOTS -> MediaCategory.IMAGE
        JunkKind.OLD_DOWNLOADS -> MediaCategory.DOCUMENT
        JunkKind.TEMP_LOG -> MediaCategory.DOCUMENT
        JunkKind.THUMBNAILS -> MediaCategory.IMAGE
        JunkKind.MESSAGING_MEDIA, JunkKind.ORPHANED_FOLDERS -> MediaCategory.OTHER
        else -> MediaCategory.OTHER
    }

    private fun buildCandidatesForCategory(cat: JunkCategoryResult): List<CleanupCandidate> {
        val mediaCat = junkKindToMediaCategory(cat.kind)
        return cat.items
            .filter { it.canDelete }
            .map { item ->
                val f = File(item.path)
                CleanupCandidate(
                    file = MediaFile(
                        path = item.path,
                        name = f.name.ifBlank { cat.kind.name },
                        sizeBytes = item.sizeBytes,
                        modifiedMs = item.modifiedMs,
                        category = mediaCat,
                        mime = null,
                        extension = item.path.substringAfterLast('.', "").lowercase(),
                        uri = item.uri
                    ),
                    isDirectory = item.isDir,
                    skipModifiedCheck = true
                )
            }
    }

    fun cleanSelectedJunk(onFinished: (CleanResult) -> Unit) {
        viewModelScope.launch {
            try {
                val categories = _junkCategories.value
                val selected = _selectedKinds.value

                val details = mutableListOf<Pair<String, Long>>()
                var movedToTrashBytes = 0L
                var permanentlyDeletedBytes = 0L
                var cleanedCount = 0

                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    val selectedCats = categories.filter { it.kind in selected }
                    val trashCats = selectedCats.filter { it.kind in recycleBinKinds }
                    val permCats = selectedCats.filter { it.kind !in recycleBinKinds }

                    if (trashCats.isNotEmpty()) {
                        val candidates = trashCats.flatMap { buildCandidatesForCategory(it) }
                        val res = safePipeline.execute(
                            action = CleanupAction.MOVE_TO_TRASH,
                            toolSource = "JUNK_CLEANER",
                            summaryTitle = "Junk Cleaner · Staged (${trashCats.size} categor${if (trashCats.size == 1) "y" else "ies"})",
                            candidates = candidates
                        )
                        movedToTrashBytes += res.movedToTrashBytes
                        cleanedCount += res.succeededCount
                        val outcomeByPath = res.outcomes.associateBy { it.path }
                        trashCats.forEach { cat ->
                            val catMoved = cat.items.sumOf { outcomeByPath[it.path]?.bytes ?: 0L }
                            details.add(cat.kind.name to catMoved)
                        }
                    }

                    if (permCats.isNotEmpty()) {
                        val candidates = permCats.flatMap { buildCandidatesForCategory(it) }
                        val res = safePipeline.execute(
                            action = CleanupAction.DELETE_PERMANENT,
                            toolSource = "JUNK_CLEANER",
                            summaryTitle = "Junk Cleaner · Ephemeral (${permCats.size} categor${if (permCats.size == 1) "y" else "ies"})",
                            candidates = candidates
                        )
                        permanentlyDeletedBytes += res.permanentlyDeletedBytes
                        cleanedCount += res.succeededCount
                        val outcomeByPath = res.outcomes.associateBy { it.path }
                        permCats.forEach { cat ->
                            val catDeleted = cat.items.sumOf { outcomeByPath[it.path]?.bytes ?: 0L }
                            details.add(cat.kind.name to catDeleted)
                        }
                    }

                    statsRepository?.refresh()
                    val session = scanSessionDao.latestSnapshot()
                    val lifetimeFreed = statsRepository?.snapshot()?.totalFreedBytes
                        ?: (session?.freedBytes ?: permanentlyDeletedBytes)
                    val curSettings = settingsRepository.flow.first()
                    val newly = SavingsMilestones.newlyUnlocked(lifetimeFreed, curSettings.unlockedMilestones)
                    if (newly.isNotEmpty()) {
                        settingsRepository.update {
                            it.copy(unlockedMilestones = it.unlockedMilestones + newly.map { m -> m.id })
                        }
                    }

                    val combinedCleaned = movedToTrashBytes + permanentlyDeletedBytes
                    val result = CleanResult(
                        freedBytes = combinedCleaned,
                        details = details,
                        filesCount = cleanedCount,
                        totalFreedBytes = lifetimeFreed,
                        unlockedMilestone = newly.lastOrNull(),
                        movedToTrashBytes = movedToTrashBytes,
                        permanentlyDeletedBytes = permanentlyDeletedBytes
                    )
                    _cleanResult.value = result
                    scanJunk()
                    onFinished(result)
                    return@launch
                }

                // Legacy fallback when safeCleanupUseCase is omitted (e.g. unit tests)
                val statBefore = com.example.core.StorageVolumeStats.availableBytes(defaultFreeBytes = 0L)
                val curSettings = settingsRepository.flow.first()
                val protectedFolders = curSettings.protectedFolders

                for (cat in categories) {
                    if (cat.kind in selected) {
                        var catBytes = 0L
                        val allowedItems = cat.items.filter {
                            it.canDelete && !ProtectedPathMatcher.isProtected(it.path, protectedFolders)
                        }
                        if (cat.kind in recycleBinKinds) {
                            val mediaFiles = allowedItems.flatMap { item ->
                                val f = File(item.path)
                                val catType = junkKindToMediaCategory(cat.kind)
                                if (item.isDir && f.isDirectory) {
                                    f.walkTopDown()
                                        .filter { it.isFile && !ProtectedPathMatcher.isProtected(it.absolutePath, protectedFolders) }
                                        .map { child ->
                                            MediaFile(
                                                path = child.absolutePath,
                                                name = child.name,
                                                sizeBytes = child.length(),
                                                modifiedMs = child.lastModified(),
                                                category = catType,
                                                mime = null,
                                                extension = child.extension
                                            )
                                        }
                                        .toList()
                                } else {
                                    listOf(
                                        MediaFile(
                                            path = item.path,
                                            name = f.name,
                                            sizeBytes = item.sizeBytes,
                                            modifiedMs = item.modifiedMs,
                                            category = catType,
                                            mime = null,
                                            extension = item.path.substringAfterLast('.', ""),
                                            uri = item.uri
                                        )
                                    )
                                }
                            }
                            val res = trashUseCase.trashFromGroups(mapOf(0L to mediaFiles))
                            if (cat.kind == JunkKind.ORPHANED_FOLDERS) {
                                allowedItems.forEach { dirItem ->
                                    val d = File(dirItem.path)
                                    if (d.exists() && d.isDirectory && d.walkTopDown().none { it.isFile }) {
                                        runCatching { ProtectedPathMatcher.deleteTreeRespectingProtected(d, protectedFolders) }
                                    }
                                }
                            }
                            cleanedCount += res.succeeded.size
                            catBytes = res.bytes
                            movedToTrashBytes += catBytes
                        } else {
                            for (item in allowedItems) {
                                coroutineContext.ensureActive()
                                try {
                                    val f = File(item.path)
                                    if (f.exists()) {
                                        if (item.isDir && f.isDirectory) {
                                            val delRes = ProtectedPathMatcher.deleteTreeRespectingProtected(f, protectedFolders)
                                            if (delRes.fullyDeleted || delRes.deletedBytes > 0L) {
                                                catBytes += delRes.deletedBytes
                                                permanentlyDeletedBytes += delRes.deletedBytes
                                                cleanedCount++
                                            }
                                        } else {
                                            val s = item.sizeBytes
                                            if (f.delete()) {
                                                catBytes += s
                                                permanentlyDeletedBytes += s
                                                cleanedCount++
                                            }
                                        }
                                    }
                                } catch (e: Exception) {
                                    if (e is CancellationException) throw e
                                    diagnostics?.logWarning(
                                        DiagnosticsSubsystem.TRASH,
                                        "Skipped locked junk item: ${File(item.path).name}",
                                        e.localizedMessage
                                    )
                                }
                            }
                        }
                        details.add(cat.kind.name to catBytes)
                    }
                }

                val statAfter = com.example.core.StorageVolumeStats.availableBytes(defaultFreeBytes = 0L)
                val measuredPermFreed = if (permanentlyDeletedBytes > 0L) {
                    (statAfter - statBefore).coerceAtLeast(permanentlyDeletedBytes)
                } else {
                    0L
                }

                val session = scanSessionDao.latestSnapshot()
                if (session != null && (measuredPermFreed > 0L || movedToTrashBytes > 0L)) {
                    scanSessionDao.update(
                        session.copy(
                            freedBytes = session.freedBytes + measuredPermFreed,
                            movedToTrashBytes = session.movedToTrashBytes + movedToTrashBytes
                        )
                    )
                }
                if (measuredPermFreed > 0L) {
                    settingsRepository.recordFreedTowardGoal(measuredPermFreed)
                }
                statsRepository?.refresh()
                val lifetimeFreed = statsRepository?.snapshot()?.totalFreedBytes ?: (session?.freedBytes ?: measuredPermFreed)
                val newly = SavingsMilestones.newlyUnlocked(lifetimeFreed, curSettings.unlockedMilestones)
                if (newly.isNotEmpty()) {
                    settingsRepository.update {
                        it.copy(unlockedMilestones = it.unlockedMilestones + newly.map { m -> m.id })
                    }
                }

                val result = CleanResult(
                    freedBytes = measuredPermFreed + movedToTrashBytes,
                    details = details,
                    filesCount = cleanedCount,
                    totalFreedBytes = lifetimeFreed,
                    unlockedMilestone = newly.lastOrNull(),
                    movedToTrashBytes = movedToTrashBytes,
                    permanentlyDeletedBytes = measuredPermFreed
                )
                _cleanResult.value = result
                scanJunk()
                onFinished(result)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Junk cleanup failed", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Cleanup Error", t.localizedMessage ?: "Failed")
                onFinished(CleanResult(0L, emptyList()))
            }
        }
    }

    fun cleanSingleCategory(kind: JunkKind, onFinished: (Long) -> Unit) {
        viewModelScope.launch {
            try {
                val cat = _junkCategories.value.firstOrNull { it.kind == kind } ?: run {
                    onFinished(0L)
                    return@launch
                }
                val action = if (kind in recycleBinKinds) {
                    CleanupAction.MOVE_TO_TRASH
                } else {
                    CleanupAction.DELETE_PERMANENT
                }
                val processedBytes: Long
                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    val candidates = buildCandidatesForCategory(cat)
                    val summary = safePipeline.execute(
                        action = action,
                        toolSource = "JUNK_CLEANER",
                        summaryTitle = "Junk · ${kind.name.replace('_', ' ')}",
                        candidates = candidates
                    )
                    processedBytes = summary.totalProcessedBytes
                } else {
                    val protectedFolders = settingsRepository.flow.first().protectedFolders
                    val allowedItems = cat.items.filter {
                        it.canDelete && !ProtectedPathMatcher.isProtected(it.path, protectedFolders)
                    }
                    if (kind in recycleBinKinds) {
                        val mediaFiles = allowedItems.flatMap { item ->
                            val f = File(item.path)
                            val catType = junkKindToMediaCategory(kind)
                            if (item.isDir && f.isDirectory) {
                                f.walkTopDown()
                                    .filter { it.isFile && !ProtectedPathMatcher.isProtected(it.absolutePath, protectedFolders) }
                                    .map { child ->
                                    MediaFile(
                                        path = child.absolutePath,
                                        name = child.name,
                                        sizeBytes = child.length(),
                                        modifiedMs = child.lastModified(),
                                        category = catType,
                                        mime = null,
                                        extension = child.extension
                                    )
                                }.toList()
                            } else {
                                listOf(
                                    MediaFile(
                                        path = item.path,
                                        name = f.name,
                                        sizeBytes = item.sizeBytes,
                                        modifiedMs = item.modifiedMs,
                                        category = catType,
                                        mime = null,
                                        extension = item.path.substringAfterLast('.', ""),
                                        uri = item.uri
                                    )
                                )
                            }
                        }
                        processedBytes = trashUseCase.trashFromGroups(mapOf(0L to mediaFiles)).bytes
                    } else {
                        var deletedBytes = 0L
                        for (item in allowedItems) {
                            coroutineContext.ensureActive()
                            try {
                                val f = File(item.path)
                                if (f.exists()) {
                                    if (item.isDir && f.isDirectory) {
                                        val delRes = ProtectedPathMatcher.deleteTreeRespectingProtected(f, protectedFolders)
                                        deletedBytes += delRes.deletedBytes
                                    } else {
                                        val s = item.sizeBytes
                                        if (f.delete()) deletedBytes += s
                                    }
                                }
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                diagnostics?.logWarning(
                                    DiagnosticsSubsystem.TRASH,
                                    "Skipped locked item: ${File(item.path).name}",
                                    e.localizedMessage
                                )
                            }
                        }
                        if (deletedBytes > 0L) {
                            val session = scanSessionDao.latestSnapshot()
                            if (session != null) {
                                scanSessionDao.update(session.copy(freedBytes = session.freedBytes + deletedBytes))
                            }
                            settingsRepository.recordFreedTowardGoal(deletedBytes)
                        }
                        processedBytes = deletedBytes
                    }
                }
                _junkCategories.value = _junkCategories.value.filter { it.kind != kind }
                val currentSel = _selectedKinds.value.toMutableSet()
                currentSel.remove(kind)
                _selectedKinds.value = currentSel
                statsRepository?.refresh()
                onFinished(processedBytes)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed cleaning ${kind.name}", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Category Clean Error", t.localizedMessage ?: "Failed")
                onFinished(0L)
            }
        }
    }

    fun dismissCleanResult() {
        _cleanResult.value = null
    }

    fun renameLargeFile(path: String, newName: String, thresholdMb: Int, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val ok = if (fileRepository != null) {
                fileRepository.renameFile(path, newName)
            } else if (!FileRepository.isValidSingleFileName(newName)) {
                false
            } else {
                val f = File(path)
                val parent = f.parentFile
                val target = parent?.let { File(it, newName) }
                val sameParent = parent != null && target != null && runCatching {
                    target.canonicalFile.parentFile == parent.canonicalFile
                }.getOrDefault(false)
                f.exists() && target != null && sameParent && !target.exists() && f.renameTo(target)
            }
            if (ok) {
                loadLargeFiles(thresholdMb)
                onResult("Renamed to $newName")
            } else {
                val msg = "Could not rename file to $newName"
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, msg, path)
                _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Rename Failed", msg, path, false)
                onResult(msg)
            }
        }
    }

    fun trashLargeFiles(paths: Set<String>, onFinished: () -> Unit) {
        trashLargeFilesWithIds(paths) { _, _ -> onFinished() }
    }

    fun trashLargeFilesWithIds(paths: Set<String>, onFinished: (Int, List<Long>) -> Unit) {
        viewModelScope.launch {
            try {
                val knownByPath = _largeFiles.value.associateBy { it.path }
                val mediaFiles = paths.mapNotNull { path ->
                    val known = knownByPath[path]
                    val f = File(path)
                    if (!f.exists() && known == null) return@mapNotNull null
                    MediaFile(
                        path = path,
                        name = f.name,
                        sizeBytes = known?.sizeBytes ?: f.length(),
                        modifiedMs = known?.modifiedMs ?: f.lastModified(),
                        category = MediaCategory.OTHER,
                        mime = null,
                        extension = path.substringAfterLast('.', "")
                    )
                }
                val safePipeline = safeCleanupUseCase
                if (safePipeline != null) {
                    val summary = safePipeline.execute(
                        action = CleanupAction.MOVE_TO_TRASH,
                        toolSource = "LARGE_FILES",
                        summaryTitle = "Large Files (${mediaFiles.size} file${if (mediaFiles.size == 1) "" else "s"})",
                        candidates = mediaFiles.map { CleanupCandidate(file = it) }
                    )
                    if (summary.failedMessages.isNotEmpty()) {
                        diagnostics?.logWarning(
                            DiagnosticsSubsystem.TRASH,
                            "Some large files could not be moved",
                            summary.failedMessages.first()
                        )
                    }
                    _selectedLargeFiles.value = emptySet()
                    statsRepository?.refresh()
                    loadLargeFiles(settings.value.largeFileThresholdMb)
                    onFinished(summary.succeededCount, summary.trashIds)
                    return@launch
                }

                val res = trashUseCase.trashFromGroups(mapOf(0L to mediaFiles))
                if (res.failed.isNotEmpty()) {
                    diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, "Some large files could not be moved", res.failed.first())
                }
                _selectedLargeFiles.value = emptySet()
                statsRepository?.refresh()
                loadLargeFiles(settings.value.largeFileThresholdMb)
                onFinished(res.succeeded.size, res.succeeded.map { it.id })
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not move large files", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Move Failed", t.localizedMessage ?: "Failed")
                onFinished(0, emptyList())
            }
        }
    }

    fun undoTrash(ids: List<Long>, onFinished: (Int) -> Unit) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val restored = trashUseCase.restore(ids).restored
                statsRepository?.refresh()
                loadLargeFiles(settings.value.largeFileThresholdMb)
                onFinished(restored)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Could not restore files", t)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Restore Failed", t.localizedMessage ?: "Failed")
                onFinished(0)
            }
        }
    }
}
