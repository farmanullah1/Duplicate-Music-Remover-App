package com.example.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.CleanupHistoryDao
import com.example.data.db.DuplicateDao
import com.example.data.db.ScannedFileDao
import com.example.data.db.ScreenshotOcrDao
import com.example.data.db.SmartRuleDao
import com.example.data.settings.SettingsRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SpotlightSearchViewModel(
    private val scannedFileDao: ScannedFileDao,
    private val duplicateDao: DuplicateDao,
    private val screenshotOcrDao: ScreenshotOcrDao,
    private val cleanupHistoryDao: CleanupHistoryDao,
    private val smartRuleDao: SmartRuleDao,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(SpotlightFilter.ALL)
    val filter: StateFlow<SpotlightFilter> = _filter.asStateFlow()

    val recentQueries: StateFlow<List<String>> = settingsRepository.flow
        .map { it.recentSpotlightQueries }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val debouncedQuery = _query.debounce(150L)

    private val fileMatches = debouncedQuery.flatMapLatest { raw ->
        val q = raw.trim()
        if (q.length < 2) flowOf(emptyList())
        else scannedFileDao.searchFlow(q).map { it.take(12) }
    }

    private val ocrMatches = debouncedQuery.flatMapLatest { raw ->
        val q = raw.trim()
        if (q.length < 2) flowOf(emptyList())
        else screenshotOcrDao.searchFlow(q).map { it.take(10) }
    }

    val results: StateFlow<SpotlightResults> = combine(
        debouncedQuery,
        fileMatches,
        ocrMatches,
        duplicateDao.groups(),
        cleanupHistoryDao.recentFlow(),
        smartRuleDao.allFlow()
    ) { arr ->
        val raw = arr[0] as String
        @Suppress("UNCHECKED_CAST")
        val files = arr[1] as List<com.example.data.db.ScannedFileEntity>
        @Suppress("UNCHECKED_CAST")
        val ocr = arr[2] as List<com.example.data.db.ScreenshotOcrEntity>
        @Suppress("UNCHECKED_CAST")
        val dups = arr[3] as List<com.example.data.db.DuplicateGroupEntity>
        @Suppress("UNCHECKED_CAST")
        val history = arr[4] as List<com.example.data.db.CleanupHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val rules = arr[5] as List<com.example.data.db.SmartRuleEntity>

        val q = raw.trim()
        if (q.isEmpty()) {
            SpotlightResults(query = "")
        } else {
            SpotlightResults(
                query = q,
                tools = SpotlightCatalog.matchTools(q, limit = 8),
                files = files,
                duplicates = SpotlightCatalog.matchDuplicates(q, dups, limit = 6),
                screenshots = ocr,
                history = SpotlightCatalog.matchHistory(q, history, limit = 6),
                rules = SpotlightCatalog.matchRules(q, rules, limit = 6)
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SpotlightResults())

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setFilter(filter: SpotlightFilter) {
        _filter.value = filter
    }

    fun saveRecentQuery(raw: String) {
        val clean = raw.trim()
        if (clean.length < 2) return
        viewModelScope.launch {
            settingsRepository.update { s ->
                val next = (listOf(clean) + s.recentSpotlightQueries.filterNot { it.equals(clean, ignoreCase = true) }).take(6)
                s.copy(recentSpotlightQueries = next)
            }
        }
    }

    fun clearRecentQueries() {
        viewModelScope.launch {
            settingsRepository.update { s -> s.copy(recentSpotlightQueries = emptyList()) }
        }
    }
}
