package com.example.ui.duplicates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.NaturalFileQueryParser
import com.example.core.ProtectedPathMatcher
import com.example.core.UiError
import com.example.data.repository.FileRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.DuplicateRulePreset
import com.example.data.settings.SettingsRepository
import com.example.domain.model.DuplicateGroupUi
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.BatchResult
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

import com.example.data.quality.PhotoQualityAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class DupSort { MOST_SPACE, MOST_FILES, NAME }
enum class KeepStrategy { NEWEST, OLDEST, LARGEST, PRIORITY_FOLDER, SHARPEST }

enum class DupSourceFilter(val testKey: String) {
    ALL("all"),
    WHATSAPP("whatsapp"),
    TELEGRAM("telegram"),
    DOWNLOADS("downloads"),
    CAMERA("camera");

    fun matchesPath(path: String): Boolean {
        val norm = path.replace('\\', '/').lowercase()
        return when (this) {
            ALL -> true
            WHATSAPP -> "whatsapp" in norm
            TELEGRAM -> "telegram" in norm
            DOWNLOADS -> "/download/" in norm || "/downloads/" in norm || norm.endsWith("/download")
            CAMERA -> "/dcim/camera/" in norm || "/dcim/" in norm || "/camera/" in norm
        }
    }
}

enum class DupMinSizeFilter(val minBytes: Long, val testKey: String) {
    ALL(0L, "all"),
    OVER_1_MB(1L * 1024L * 1024L, "1mb"),
    OVER_10_MB(10L * 1024L * 1024L, "10mb"),
    OVER_100_MB(100L * 1024L * 1024L, "100mb")
}

data class DuplicatesUiState(
    val allGroups: List<DuplicateGroupUi> = emptyList(),
    val filteredGroups: List<DuplicateGroupUi> = emptyList(),
    val allAudioFiles: List<MediaFile> = emptyList(),
    val selectedCategory: MediaCategory? = null,
    val selectedMatchType: MatchType? = null,
    val selectedFormatFilter: String? = null,
    val selectedSourceFilter: DupSourceFilter = DupSourceFilter.ALL,
    val selectedMinSizeFilter: DupMinSizeFilter = DupMinSizeFilter.ALL,
    val searchQuery: String = "",
    val sort: DupSort = DupSort.MOST_SPACE,
    val confidenceFilter: Set<String> = setOf("Certain", "Likely", "Review"),
    val fileKeepOverrides: Map<String, Boolean> = emptyMap(), // path -> keep
    val activeRulePreset: DuplicateRulePreset = DuplicateRulePreset.BALANCED,
    val protectedFolders: Set<String> = emptySet(),
    val totalReclaimable: Long = 0L,
    val totalSelectedBytes: Long = 0L,
    val totalSelectedCount: Int = 0,
    val reviewSheetOpen: Boolean = false,
    val aiAnalyzingGroupId: Long? = null,
    val aiGroupRationale: Map<Long, String> = emptyMap()
)

data class RulePresetPreview(
    val preset: DuplicateRulePreset,
    val totalGroupsCount: Int,
    val changedGroupsCount: Int,
    val removeFilesCount: Int,
    val reclaimBytes: Long,
    val protectedKeptCount: Int
)

class DuplicatesViewModel(
    private val fileRepository: FileRepository,
    private val trashUseCase: TrashUseCase,
    private val settingsRepository: SettingsRepository? = null,
    private val diagnostics: DiagnosticsLogger? = null,
    private val safeCleanupUseCase: SafeCleanupUseCase? = null
) : ViewModel() {

    private val _selectedCategory = MutableStateFlow<MediaCategory?>(null)
    private val _selectedMatchType = MutableStateFlow<MatchType?>(null)
    private val _selectedFormatFilter = MutableStateFlow<String?>(null)
    private val _selectedSourceFilter = MutableStateFlow(DupSourceFilter.ALL)
    private val _selectedMinSizeFilter = MutableStateFlow(DupMinSizeFilter.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _sort = MutableStateFlow(DupSort.MOST_SPACE)
    private val _confidenceFilter = MutableStateFlow(setOf("Certain", "Likely", "Review"))
    private val _fileKeepOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _reviewSheetOpen = MutableStateFlow(false)
    private val _aiState = MutableStateFlow<Pair<Long?, Map<Long, String>>>(null to emptyMap())
    private val _pendingPresetPreview = MutableStateFlow<RulePresetPreview?>(null)
    val pendingPresetPreview: StateFlow<RulePresetPreview?> = _pendingPresetPreview.asStateFlow()
    private val _selectionUndoStack = MutableStateFlow<List<Map<String, Boolean>>>(emptyList())
    val canUndoSelection: StateFlow<Boolean> = _selectionUndoStack
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    private val _lastCleanedTrashIds = MutableStateFlow<List<Long>>(emptyList())
    val lastCleanedTrashIds: StateFlow<List<Long>> = _lastCleanedTrashIds.asStateFlow()
    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    init {
        settingsRepository?.let { repo ->
            viewModelScope.launch {
                val savedSort = runCatching {
                    DupSort.valueOf(repo.flow.first().screenSortMemory.duplicatesSort)
                }.getOrNull()
                if (savedSort != null) {
                    _sort.value = savedSort
                }
            }
        }
    }

    private fun commitOverridesWithUndo(nextOverrides: Map<String, Boolean>) {
        val previous = _fileKeepOverrides.value
        if (previous != nextOverrides) {
            _selectionUndoStack.value = (_selectionUndoStack.value + previous).takeLast(15)
            _fileKeepOverrides.value = nextOverrides
        }
    }

    fun undoLastSelection(): Boolean {
        val stack = _selectionUndoStack.value
        val previous = stack.lastOrNull() ?: return false
        _selectionUndoStack.value = stack.dropLast(1)
        _fileKeepOverrides.value = previous
        return true
    }

    fun clearLastCleanedTrashIds() {
        _lastCleanedTrashIds.value = emptyList()
    }

    fun clearError() {
        _errorState.value = null
    }

    fun resetFilters() {
        _selectedCategory.value = null
        _selectedMatchType.value = null
        _selectedFormatFilter.value = null
        _selectedSourceFilter.value = DupSourceFilter.ALL
        _selectedMinSizeFilter.value = DupMinSizeFilter.ALL
        _searchQuery.value = ""
        _confidenceFilter.value = setOf("Certain", "Likely", "Review")
    }

    private val settingsFlow: Flow<AppSettings> = settingsRepository?.flow ?: flowOf(AppSettings())

    val uiState: StateFlow<DuplicatesUiState> = combine(
        fileRepository.groupsUi(),
        _selectedCategory,
        _selectedFormatFilter,
        _searchQuery,
        _sort,
        _confidenceFilter,
        _fileKeepOverrides,
        _reviewSheetOpen,
        settingsFlow,
        _aiState,
        _selectedMatchType,
        combine(_selectedSourceFilter, _selectedMinSizeFilter) { src, minSize -> src to minSize }
    ) { args: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        val groups = args[0] as List<DuplicateGroupUi>
        val category = args[1] as MediaCategory?
        val formatFilter = args[2] as String?
        val query = args[3] as String
        val sort = args[4] as DupSort
        @Suppress("UNCHECKED_CAST")
        val confidence = args[5] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val overrides = args[6] as Map<String, Boolean>
        val sheetOpen = args[7] as Boolean
        val settings = args[8] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val aiState = args[9] as Pair<Long?, Map<Long, String>>
        val matchType = args[10] as MatchType?
        @Suppress("UNCHECKED_CAST")
        val quickFilters = args[11] as Pair<DupSourceFilter, DupMinSizeFilter>
        val sourceFilter = quickFilters.first
        val minSizeFilter = quickFilters.second

        val allAudio = groups.flatMap { g -> g.files.map { it.file } }
            .filter { it.category == MediaCategory.AUDIO }
            .distinctBy { it.path }

        val parsedQuery = NaturalFileQueryParser.parse(query)
        val filtered = groups.filter { group ->
            val matchCat = category == null || group.category == category
            val matchFormat = formatFilter.isNullOrBlank() || group.files.any {
                it.file.extension.equals(formatFilter, ignoreCase = true)
            }
            val matchSource = sourceFilter == DupSourceFilter.ALL || group.files.any {
                sourceFilter.matchesPath(it.file.path)
            }
            val matchMinSize = minSizeFilter == DupMinSizeFilter.ALL || group.files.any {
                it.file.sizeBytes >= minSizeFilter.minBytes
            }
            val matchQuery = parsedQuery.isEmpty || group.files.any { m ->
                parsedQuery.matches(
                    name = m.file.name,
                    path = m.file.path,
                    sizeBytes = m.file.sizeBytes,
                    modifiedMs = m.file.modifiedMs,
                    categoryHint = m.file.category
                ) || (query.isNotBlank() && !parsedQuery.hasStructuredFilters && (
                    m.file.artist?.contains(query, ignoreCase = true) == true ||
                    m.file.title?.contains(query, ignoreCase = true) == true
                ))
            }
            val confLabel = when {
                group.score >= 0.95f -> "Certain"
                group.score >= 0.70f -> "Likely"
                else -> "Review"
            }
            val matchConf = confLabel in confidence
            val matchTypeOk = matchType == null || group.matchType == matchType
            matchCat && matchFormat && matchSource && matchMinSize && matchQuery && matchConf && matchTypeOk
        }.let { list ->
            when (sort) {
                DupSort.MOST_SPACE -> list.sortedWith(compareByDescending<DuplicateGroupUi> { it.reclaimableBytes }.thenBy { it.id })
                DupSort.MOST_FILES -> list.sortedWith(compareByDescending<DuplicateGroupUi> { it.files.size }.thenBy { it.id })
                DupSort.NAME -> list.sortedWith(compareBy<DuplicateGroupUi> { it.files.firstOrNull()?.file?.name?.lowercase() ?: "" }.thenBy { it.id })
            }
        }

        // Compute selected files (REMOVE files) — never count protected-folder files unless explicitly kept false
        var selectedCount = 0
        var selectedBytes = 0L
        for (g in groups) {
            for (m in g.files) {
                val isProtected = isPathProtected(m.file.path, settings.protectedFolders)
                val isKeep = overrides[m.file.path] ?: if (isProtected) true else m.recommendedKeep
                if (!isKeep) {
                    selectedCount++
                    selectedBytes += m.file.sizeBytes
                }
            }
        }

        DuplicatesUiState(
            allGroups = groups,
            filteredGroups = filtered,
            allAudioFiles = allAudio,
            selectedCategory = category,
            selectedMatchType = matchType,
            selectedFormatFilter = formatFilter,
            selectedSourceFilter = sourceFilter,
            selectedMinSizeFilter = minSizeFilter,
            searchQuery = query,
            sort = sort,
            confidenceFilter = confidence,
            fileKeepOverrides = overrides,
            activeRulePreset = settings.duplicateRulePreset,
            protectedFolders = settings.protectedFolders,
            totalReclaimable = groups.sumOf { it.reclaimableBytes },
            totalSelectedBytes = selectedBytes,
            totalSelectedCount = selectedCount,
            reviewSheetOpen = sheetOpen,
            aiAnalyzingGroupId = aiState.first,
            aiGroupRationale = aiState.second
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DuplicatesUiState()
    )

    private fun isPathProtected(path: String, protectedFolders: Set<String>): Boolean =
        Companion.isPathProtected(path, protectedFolders)

    fun previewRulePreset(preset: DuplicateRulePreset): RulePresetPreview {
        val state = uiState.value
        val groups = state.filteredGroups.ifEmpty { state.allGroups }
        return computeRulePresetPreview(
            groups = groups,
            preset = preset,
            protectedFolders = state.protectedFolders,
            currentOverrides = state.fileKeepOverrides
        )
    }

    fun requestRulePresetPreview(preset: DuplicateRulePreset) {
        _pendingPresetPreview.value = previewRulePreset(preset)
    }

    fun confirmRulePresetPreview() {
        val preview = _pendingPresetPreview.value ?: return
        _pendingPresetPreview.value = null
        applyRulePreset(preview.preset, persist = true)
    }

    fun dismissRulePresetPreview() {
        _pendingPresetPreview.value = null
    }

    fun applyRulePreset(preset: DuplicateRulePreset, persist: Boolean = true) {
        if (persist && settingsRepository != null) {
            viewModelScope.launch {
                settingsRepository.update { it.copy(duplicateRulePreset = preset) }
            }
        }
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        overrides.putAll(computePresetKeepOverrides(uiState.value.filteredGroups, preset, protected))
        commitOverridesWithUndo(overrides)
    }

    companion object {
        internal fun isPathProtected(path: String, protectedFolders: Set<String>): Boolean =
            ProtectedPathMatcher.isProtected(path, protectedFolders)

        internal fun computePresetKeepOverrides(
            groups: List<DuplicateGroupUi>,
            preset: DuplicateRulePreset,
            protectedFolders: Set<String>
        ): Map<String, Boolean> {
            val overrides = mutableMapOf<String, Boolean>()
            for (group in groups) {
                if (group.files.isEmpty()) continue
                val keeper = when (preset) {
                    DuplicateRulePreset.BALANCED -> {
                        group.files.firstOrNull { isPathProtected(it.file.path, protectedFolders) }
                            ?: group.files.firstOrNull { it.recommendedKeep }
                            ?: group.files.first()
                    }
                    DuplicateRulePreset.BEST_QUALITY -> {
                        group.files.maxWithOrNull(
                            compareBy<com.example.domain.model.MemberUi> { isPathProtected(it.file.path, protectedFolders) }
                                .thenBy {
                                    val ext = it.file.extension.uppercase()
                                    if (ext == "FLAC" || ext == "WAV") 2000 else (it.file.bitrateKbps ?: 0)
                                }
                                .thenBy { (it.file.width ?: 0) * (it.file.height ?: 0) }
                                .thenBy { it.file.sizeBytes }
                        ) ?: group.files.first()
                    }
                    DuplicateRulePreset.NEWEST_KEEPER -> {
                        group.files.maxWithOrNull(
                            compareBy<com.example.domain.model.MemberUi> { isPathProtected(it.file.path, protectedFolders) }
                                .thenBy { it.file.modifiedMs }
                                .thenBy { it.file.sizeBytes }
                        ) ?: group.files.first()
                    }
                    DuplicateRulePreset.SPACE_SAVER -> {
                        group.files.maxWithOrNull(
                            compareBy<com.example.domain.model.MemberUi> { isPathProtected(it.file.path, protectedFolders) }
                                .thenBy { -it.file.sizeBytes }
                        ) ?: group.files.first()
                    }
                }
                group.files.forEach { m ->
                    overrides[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protectedFolders)
                }
            }
            return overrides
        }

        fun computeRulePresetPreview(
            groups: List<DuplicateGroupUi>,
            preset: DuplicateRulePreset,
            protectedFolders: Set<String>,
            currentOverrides: Map<String, Boolean> = emptyMap()
        ): RulePresetPreview {
            val nextOverrides = computePresetKeepOverrides(groups, preset, protectedFolders)
            var changedGroups = 0
            var removeFiles = 0
            var reclaimBytes = 0L
            var protectedKept = 0

            for (group in groups) {
                var groupChanged = false
                for (member in group.files) {
                    val isProtected = isPathProtected(member.file.path, protectedFolders)
                    val prevKeep = currentOverrides[member.file.path] ?: if (isProtected) true else member.recommendedKeep
                    val nextKeep = nextOverrides[member.file.path] ?: if (isProtected) true else member.recommendedKeep
                    if (prevKeep != nextKeep) {
                        groupChanged = true
                    }
                    if (isProtected) {
                        protectedKept++
                    }
                    if (!nextKeep) {
                        removeFiles++
                        reclaimBytes += member.file.sizeBytes
                    }
                }
                if (groupChanged) {
                    changedGroups++
                }
            }

            return RulePresetPreview(
                preset = preset,
                totalGroupsCount = groups.size,
                changedGroupsCount = changedGroups,
                removeFilesCount = removeFiles,
                reclaimBytes = reclaimBytes,
                protectedKeptCount = protectedKept
            )
        }
    }

    fun setCategory(cat: MediaCategory?) {
        _selectedCategory.value = cat
    }

    fun setMatchType(matchType: MatchType?) {
        _selectedMatchType.value = matchType
    }

    fun setFormatFilter(fmt: String?) {
        _selectedFormatFilter.value = fmt
    }

    fun setSourceFilter(source: DupSourceFilter) {
        _selectedSourceFilter.value = if (_selectedSourceFilter.value == source && source != DupSourceFilter.ALL) {
            DupSourceFilter.ALL
        } else source
    }

    fun setMinSizeFilter(minSize: DupMinSizeFilter) {
        _selectedMinSizeFilter.value = if (_selectedMinSizeFilter.value == minSize && minSize != DupMinSizeFilter.ALL) {
            DupMinSizeFilter.ALL
        } else minSize
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setSort(s: DupSort) {
        _sort.value = s
        settingsRepository?.let { repo ->
            viewModelScope.launch {
                repo.updateScreenSortMemory { it.copy(duplicatesSort = s.name) }
            }
        }
    }

    fun setGroupByFolderRemembered(enabled: Boolean) {
        settingsRepository?.let { repo ->
            viewModelScope.launch {
                repo.updateScreenSortMemory { it.copy(duplicatesGroupByFolder = enabled) }
            }
        }
    }

    fun toggleConfidence(conf: String) {
        val current = _confidenceFilter.value.toMutableSet()
        if (conf in current) {
            if (current.size > 1) current.remove(conf)
        } else {
            current.add(conf)
        }
        _confidenceFilter.value = current
    }

    fun toggleFileKeep(group: DuplicateGroupUi, filePath: String): Boolean {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        val isTargetProtected = isPathProtected(filePath, protected)
        val currentKeep = overrides[filePath] ?: if (isTargetProtected) true else {
            group.files.find { it.file.path == filePath }?.recommendedKeep ?: true
        }

        // If currently KEEP, user wants to switch to REMOVE.
        // Hard rules: protected folder files cannot be unmarked KEEP, and at least one KEEP must remain in group!
        if (currentKeep) {
            if (isTargetProtected) {
                return false
            }
            val keepCount = group.files.count { m ->
                if (m.file.path == filePath) false
                else overrides[m.file.path] ?: if (isPathProtected(m.file.path, protected)) true else m.recommendedKeep
            }
            if (keepCount == 0) {
                return false // Blocked! Last remaining keep cannot be removed
            }
            overrides[filePath] = false
        } else {
            overrides[filePath] = true
        }

        commitOverridesWithUndo(overrides)
        return true
    }

    fun setGroupSelection(group: DuplicateGroupUi, selectForRemoval: Boolean) {
        if (group.files.size < 2) return
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        if (selectForRemoval) {
            val keeper = group.files.firstOrNull { isPathProtected(it.file.path, protected) }
                ?: group.files.firstOrNull { it.recommendedKeep }
                ?: group.files.first()
            group.files.forEach { m ->
                overrides[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protected)
            }
        } else {
            group.files.forEach { m ->
                overrides[m.file.path] = true
            }
        }
        commitOverridesWithUndo(overrides)
    }

    fun setFolderGroupSelection(groupsInFolder: List<DuplicateGroupUi>, selectForRemoval: Boolean) {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in groupsInFolder) {
            if (group.files.size < 2) continue
            if (selectForRemoval) {
                val keeper = group.files.firstOrNull { isPathProtected(it.file.path, protected) }
                    ?: group.files.firstOrNull { it.recommendedKeep }
                    ?: group.files.first()
                group.files.forEach { m ->
                    overrides[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protected)
                }
            } else {
                group.files.forEach { m ->
                    overrides[m.file.path] = true
                }
            }
        }
        commitOverridesWithUndo(overrides)
    }

    fun applyGroupStrategy(group: DuplicateGroupUi, strategy: KeepStrategy) {
        val protected = uiState.value.protectedFolders
        if (strategy == KeepStrategy.SHARPEST) {
            viewModelScope.launch {
                val keeper = withContext(Dispatchers.IO) {
                    group.files.maxWithOrNull(
                        compareBy<com.example.domain.model.MemberUi> {
                            PhotoQualityAnalyzer.analyzePath(it.file.path)?.score ?: -1
                        }.thenBy { (it.file.width ?: 0) * (it.file.height ?: 0) }
                            .thenBy { it.file.sizeBytes }
                    )
                } ?: return@launch
                val overrides = _fileKeepOverrides.value.toMutableMap()
                group.files.forEach { member ->
                    overrides[member.file.path] = (member.file.path == keeper.file.path) ||
                        isPathProtected(member.file.path, protected)
                }
                commitOverridesWithUndo(overrides)
            }
            return
        }

        val keeper = when (strategy) {
            KeepStrategy.NEWEST -> group.files.maxByOrNull { it.file.modifiedMs }
            KeepStrategy.OLDEST -> group.files.minByOrNull { it.file.modifiedMs }
            KeepStrategy.LARGEST -> group.files.maxByOrNull { it.file.sizeBytes }
            KeepStrategy.PRIORITY_FOLDER -> {
                group.files.minByOrNull { member ->
                    val f = member.file.folder.lowercase()
                    when {
                        f.contains("dcim") -> 0
                        f.contains("music") -> 1
                        f.contains("pictures") -> 2
                        f.contains("documents") -> 3
                        f.contains("download") -> 4
                        else -> 5
                    }
                }
            }
            KeepStrategy.SHARPEST -> null
        } ?: return

        val overrides = _fileKeepOverrides.value.toMutableMap()
        group.files.forEach { member ->
            overrides[member.file.path] = (member.file.path == keeper.file.path) ||
                isPathProtected(member.file.path, protected)
        }
        commitOverridesWithUndo(overrides)
    }

    fun aiPickBestForGroup(
        group: DuplicateGroupUi,
        geminiAdvisorService: com.example.data.ai.GeminiAdvisorService,
        onResult: (String) -> Unit
    ) {
        if (group.category != MediaCategory.IMAGE || group.files.size < 2) return
        viewModelScope.launch {
            val currentRationales = _aiState.value.second
            _aiState.value = group.id to currentRationales
            val res = geminiAdvisorService.pickBestBurstKeeper(group.files.map { it.file })
            res.onSuccess { rec ->
                val protected = uiState.value.protectedFolders
                val overrides = _fileKeepOverrides.value.toMutableMap()
                group.files.forEach { member ->
                    overrides[member.file.path] =
                        (member.file.path == rec.bestPath) || isPathProtected(member.file.path, protected)
                }
                _fileKeepOverrides.value = overrides
                val updatedMap = _aiState.value.second.toMutableMap().apply {
                    put(group.id, "${rec.confidenceLabel} confidence: ${rec.rationale}")
                }
                _aiState.value = null to updatedMap
                val chosenName = group.files.firstOrNull { it.file.path == rec.bestPath }?.file?.name ?: "best photo"
                onResult("AI selected \"$chosenName\" to keep")
            }.onFailure { err ->
                _aiState.value = null to _aiState.value.second
                val msg = err.localizedMessage ?: "Could not evaluate burst photos right now"
                _errorState.value = UiError(DiagnosticsSubsystem.SCAN, "AI Photo Picker Failed", msg, canRetry = false)
                onResult(msg)
            }
        }
    }

    // --- BATCH SELECTION PRESETS ---

    /**
     * Batch Preset: Keep Best Bitrate
     * Keeps highest bitrate/lossless audio file in each group, selecting lower bitrates for REMOVE.
     */
    fun selectBestBitrate() {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in uiState.value.filteredGroups) {
            val keeper = group.files.maxWithOrNull(
                compareBy<com.example.domain.model.MemberUi> {
                    val ext = it.file.extension.uppercase()
                    if (ext == "FLAC" || ext == "WAV") 2000 else (it.file.bitrateKbps ?: 0)
                }.thenBy { it.file.sizeBytes }
            ) ?: group.files.first()

            group.files.forEach { m ->
                overrides[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protected)
            }
        }
        commitOverridesWithUndo(overrides)
    }

    /**
     * Batch Preset: Keep Shortest Path
     * Keeps the file located closest to top-level storage (shortest absolute path) in each group,
     * preferring protected folders and smaller depth/copy suffixes.
     */
    fun selectShortestPath(): Int {
        val protected = uiState.value.protectedFolders
        val groups = uiState.value.filteredGroups
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in groups) {
            if (group.files.isEmpty()) continue
            val keeper = group.files.minWithOrNull(
                compareBy<com.example.domain.model.MemberUi> { !isPathProtected(it.file.path, protected) }
                    .thenBy { it.file.path.count { ch -> ch == '/' } }
                    .thenBy { it.file.path.length }
                    .thenBy { it.file.modifiedMs }
            ) ?: group.files.first()
            group.files.forEach { m ->
                overrides[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protected)
            }
        }
        commitOverridesWithUndo(overrides)
        return groups.size
    }

    /**
     * Batch Preset: Keep Sharpest Photo
     * Evaluates Laplacian sharpness and luminance on image duplicate groups, keeping the sharpest copy
     * and flagging blurry/dark/lower-quality duplicates for removal.
     */
    fun selectSharpestPhotos(onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val protected = uiState.value.protectedFolders
            val imageGroups = uiState.value.filteredGroups.filter { it.category == MediaCategory.IMAGE }
            if (imageGroups.isEmpty()) {
                onComplete(0)
                return@launch
            }
            val computed = withContext(Dispatchers.IO) {
                val map = mutableMapOf<String, Boolean>()
                for (group in imageGroups) {
                    val keeper = group.files.maxWithOrNull(
                        compareBy<com.example.domain.model.MemberUi> {
                            PhotoQualityAnalyzer.analyzePath(it.file.path)?.score ?: -1
                        }.thenBy { (it.file.width ?: 0) * (it.file.height ?: 0) }
                            .thenBy { it.file.sizeBytes }
                    ) ?: group.files.first()

                    group.files.forEach { m ->
                        map[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protected)
                    }
                }
                map
            }
            val overrides = _fileKeepOverrides.value.toMutableMap()
            overrides.putAll(computed)
            commitOverridesWithUndo(overrides)
            onComplete(imageGroups.size)
        }
    }

    /**
     * Batch Preset: Purge Copies (Keep Oldest)
     * Flags numbered copies like "(1)", " - Copy" and newer duplicate edits, keeping original oldest.
     */
    fun selectPurgeCopiesOldest() {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in uiState.value.filteredGroups) {
            val keeper = group.files.minByOrNull { it.file.modifiedMs } ?: group.files.first()
            group.files.forEach { m ->
                overrides[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protected)
            }
        }
        commitOverridesWithUndo(overrides)
    }

    /**
     * Batch Preset: Keep Complete Tags
     * Prioritizes audio files with embedded Title and Artist tags over untagged files.
     */
    fun selectKeepCompleteTags() {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in uiState.value.filteredGroups) {
            val keeper = group.files.maxWithOrNull(
                compareBy<com.example.domain.model.MemberUi> {
                    var tagScore = 0
                    if (!it.file.title.isNullOrBlank()) tagScore += 2
                    if (!it.file.artist.isNullOrBlank()) tagScore += 2
                    if (!it.file.album.isNullOrBlank()) tagScore += 1
                    tagScore
                }.thenBy { it.file.bitrateKbps ?: 0 }.thenBy { it.file.sizeBytes }
            ) ?: group.files.first()

            group.files.forEach { m ->
                overrides[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protected)
            }
        }
        commitOverridesWithUndo(overrides)
    }

    /**
     * Batch Preset: Keep Newest
     * Retains the newest duplicate modification while selecting older files for removal.
     */
    fun selectKeepNewest() {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in uiState.value.filteredGroups) {
            val keeper = group.files.maxByOrNull { it.file.modifiedMs } ?: group.files.first()
            group.files.forEach { m ->
                overrides[m.file.path] = (m.file.path == keeper.file.path) || isPathProtected(m.file.path, protected)
            }
        }
        commitOverridesWithUndo(overrides)
    }

    /**
     * Batch Preset: Select All Duplicates
     * Sets all recommended non-keeper files to REMOVE across all groups (never removes protected folders).
     */
    fun selectAllDuplicates() {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in uiState.value.filteredGroups) {
            val hasKeeper = group.files.any { it.recommendedKeep || isPathProtected(it.file.path, protected) }
            group.files.forEachIndexed { idx, m ->
                val keep = if (isPathProtected(m.file.path, protected)) true
                else if (hasKeeper) m.recommendedKeep else (idx == 0)
                overrides[m.file.path] = keep
            }
        }
        commitOverridesWithUndo(overrides)
    }

    /**
     * Batch Preset: Deselect All
     * Sets every file to KEEP (clearing any deletion selection).
     */
    fun deselectAllDuplicates() {
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in uiState.value.filteredGroups) {
            group.files.forEach { m ->
                overrides[m.file.path] = true
            }
        }
        commitOverridesWithUndo(overrides)
    }

    /**
     * Batch Preset: Invert Selection
     * Inverts selection while guaranteeing at least one file remains KEEP in every group.
     */
    fun invertSelection() {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        for (group in uiState.value.filteredGroups) {
            val currentStates = group.files.map { overrides[it.file.path] ?: it.recommendedKeep }
            val inverted = currentStates.mapIndexed { i, wasKeep ->
                !wasKeep || isPathProtected(group.files[i].file.path, protected)
            }
            if (inverted.any { it }) {
                group.files.forEachIndexed { i, m ->
                    overrides[m.file.path] = inverted[i]
                }
            } else {
                group.files.forEachIndexed { i, m ->
                    overrides[m.file.path] = (i == 0)
                }
            }
        }
        commitOverridesWithUndo(overrides)
    }

    fun selectRecommendedForCertain() {
        val protected = uiState.value.protectedFolders
        val overrides = _fileKeepOverrides.value.toMutableMap()
        val groups = uiState.value.filteredGroups.filter { it.score >= 0.95f }
        for (g in groups) {
            for (m in g.files) {
                overrides[m.file.path] = m.recommendedKeep || isPathProtected(m.file.path, protected)
            }
        }
        commitOverridesWithUndo(overrides)
    }

    fun setReviewSheetOpen(open: Boolean) {
        _reviewSheetOpen.value = open
    }

    fun updateMetadata(path: String, title: String?, artist: String?, album: String?, onComplete: () -> Unit) {
        viewModelScope.launch {
            fileRepository.updateFileMetadata(path, title, artist, album)
            onComplete()
        }
    }

    fun updateBatchFullAudioMetadata(
        updates: Map<String, com.example.ui.components.EntryMetadataState>,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            fileRepository.batchUpdateFullAudioMetadata(updates)
            onComplete()
        }
    }

    fun markNotDuplicate(group: DuplicateGroupUi, onUndoReady: (suspend () -> Unit) -> Unit) {
        viewModelScope.launch {
            fileRepository.markNotDuplicate(group)
            onUndoReady {
                fileRepository.undoNotDuplicate(group)
            }
        }
    }

    fun renameFile(path: String, newName: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val ok = fileRepository.renameFile(path, newName)
            if (ok) {
                onResult("Renamed to $newName")
            } else {
                val msg = "Unable to rename file to $newName"
                diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, msg, path)
                _errorState.value = UiError(DiagnosticsSubsystem.STORAGE, "Rename Failed", msg, path, false)
                onResult(msg)
            }
        }
    }

    fun cleanGroup(group: DuplicateGroupUi, onFinished: (BatchResult) -> Unit) {
        viewModelScope.launch {
            try {
                val state = uiState.value
                val overrides = state.fileKeepOverrides
                val protected = state.protectedFolders
                var filesToRemove = group.files.filter { m ->
                    !isPathProtected(m.file.path, protected) && !(overrides[m.file.path] ?: m.recommendedKeep)
                }.map { it.file }

                if (filesToRemove.isEmpty() && group.files.size > 1) {
                    val keeper = group.files.firstOrNull { isPathProtected(it.file.path, protected) }
                        ?: group.files.firstOrNull { it.recommendedKeep }
                        ?: group.files.first()
                    filesToRemove = group.files.filter {
                        it.file.path != keeper.file.path && !isPathProtected(it.file.path, protected)
                    }.map { it.file }
                }

                if (filesToRemove.isNotEmpty()) {
                    val safePipeline = safeCleanupUseCase
                    val res = if (safePipeline != null) {
                        val summary = safePipeline.execute(
                            action = CleanupAction.MOVE_TO_TRASH,
                            toolSource = "DUPLICATES",
                            summaryTitle = "Duplicate Set #${group.id} (${filesToRemove.size} file${if (filesToRemove.size == 1) "" else "s"})",
                            candidates = filesToRemove.map { CleanupCandidate(file = it, groupId = group.id) }
                        )
                        BatchResult(summary.trashedEntities, summary.failedMessages, summary.movedToTrashBytes)
                    } else {
                        trashUseCase.trashFromGroups(mapOf(group.id to filesToRemove))
                    }
                    if (res.succeeded.isNotEmpty()) {
                        _lastCleanedTrashIds.value = res.succeeded.map { it.id }
                    }
                    if (res.failed.isNotEmpty()) {
                        diagnostics?.logWarning(DiagnosticsSubsystem.TRASH, "Clean group had failures", res.failed.first())
                    }
                    onFinished(res)
                } else {
                    onFinished(BatchResult(emptyList(), listOf("No duplicate files found to remove"), 0L))
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Failed to clean duplicate set", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Clean Failed", e.localizedMessage ?: "Failed to clean group")
                _errorState.value = err
                onFinished(BatchResult(emptyList(), listOf(err.message), 0L))
            }
        }
    }

    fun cleanAllSelected(permanent: Boolean, onFinished: (BatchResult) -> Unit) {
        viewModelScope.launch {
            try {
                val state = uiState.value
                val overrides = state.fileKeepOverrides
                val protected = state.protectedFolders
                val requests = mutableMapOf<Long, MutableList<MediaFile>>()

                for (g in state.allGroups) {
                    val list = mutableListOf<MediaFile>()
                    for (m in g.files) {
                        val isProtected = isPathProtected(m.file.path, protected)
                        val isKeep = overrides[m.file.path] ?: if (isProtected) true else m.recommendedKeep
                        if (!isKeep && !isProtected) {
                            list.add(m.file)
                        }
                    }
                    if (list.isNotEmpty()) {
                        requests[g.id] = list
                    }
                }

                _reviewSheetOpen.value = false

                val safePipeline = safeCleanupUseCase
                val result = if (safePipeline != null) {
                    val candidates = requests.flatMap { (gid, files) ->
                        files.map { CleanupCandidate(file = it, groupId = gid) }
                    }
                    val action = if (permanent) CleanupAction.DELETE_PERMANENT else CleanupAction.MOVE_TO_TRASH
                    val title = if (permanent) {
                        "Duplicates (Permanent, ${candidates.size} file${if (candidates.size == 1) "" else "s"})"
                    } else {
                        "Duplicates (${candidates.size} file${if (candidates.size == 1) "" else "s"})"
                    }
                    val summary = safePipeline.execute(
                        action = action,
                        toolSource = "DUPLICATES",
                        summaryTitle = title,
                        candidates = candidates
                    )
                    BatchResult(
                        succeeded = summary.trashedEntities,
                        failed = summary.failedMessages,
                        bytes = if (permanent) summary.permanentlyDeletedBytes else summary.movedToTrashBytes
                    )
                } else if (permanent) {
                    val flatFiles = requests.values.flatten()
                    trashUseCase.deletePermanently(flatFiles)
                } else {
                    trashUseCase.trashFromGroups(requests)
                }
                if (!permanent && result.succeeded.isNotEmpty()) {
                    _lastCleanedTrashIds.value = result.succeeded.map { it.id }
                }
                if (result.failed.isNotEmpty()) {
                    diagnostics?.logWarning(
                        DiagnosticsSubsystem.TRASH,
                        "Skipped ${result.failed.size} file(s) during clean",
                        result.failed.first()
                    )
                }
                onFinished(result)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.TRASH, "Batch clean failed", e)
                    ?: UiError(DiagnosticsSubsystem.TRASH, "Clean Failed", e.localizedMessage ?: "Failed to clean files")
                _errorState.value = err
                onFinished(BatchResult(emptyList(), listOf(err.message), 0L))
            }
        }
    }

    fun undoTrash(ids: List<Long>) {
        viewModelScope.launch {
            try {
                trashUseCase.restore(ids)
                if (_lastCleanedTrashIds.value == ids) {
                    _lastCleanedTrashIds.value = emptyList()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _errorState.value = diagnostics?.logError(
                    DiagnosticsSubsystem.TRASH,
                    "Could not undo recent trash action",
                    e
                ) ?: UiError(DiagnosticsSubsystem.TRASH, "Restore Failed", e.localizedMessage ?: "Restore failed")
            }
        }
    }

    fun ignoreFolder(folderPath: String, onDone: () -> Unit = {}) {
        val repo = settingsRepository ?: return
        viewModelScope.launch {
            repo.update { it.copy(protectedFolders = it.protectedFolders + folderPath) }
            onDone()
        }
    }

    fun undoIgnoreFolder(folderPath: String) {
        val repo = settingsRepository ?: return
        viewModelScope.launch {
            repo.update { it.copy(protectedFolders = it.protectedFolders - folderPath) }
        }
    }
}
