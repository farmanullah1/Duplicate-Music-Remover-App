package com.example.ui.tools

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.HomeStats
import com.example.data.repository.StatsRepository
import com.example.data.rules.SmartRulesRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.vault.VaultRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class ToolsHubUiState(
    val stats: HomeStats? = null,
    val settings: AppSettings = AppSettings(),
    val vaultCount: Int = 0,
    val activeRulesCount: Int = 0
)

class ToolsHubViewModel(
    statsRepository: StatsRepository,
    private val settingsRepository: SettingsRepository,
    vaultRepository: VaultRepository,
    smartRulesRepository: SmartRulesRepository
) : ViewModel() {

    private val statsFlow: Flow<HomeStats?> = statsRepository.stats

    val uiState: StateFlow<ToolsHubUiState> = combine(
        statsFlow.onStart { emit(null) },
        settingsRepository.flow.onStart { emit(AppSettings()) },
        vaultRepository.count.onStart { emit(0) },
        smartRulesRepository.enabledCount.onStart { emit(0) }
    ) { stats, settings, vaultCount, activeRulesCount ->
        ToolsHubUiState(
            stats = stats,
            settings = settings,
            vaultCount = vaultCount,
            activeRulesCount = activeRulesCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ToolsHubUiState()
    )

    fun toggleFavoriteTool(toolId: String) {
        viewModelScope.launch {
            settingsRepository.toggleFavoriteTool(toolId)
        }
    }
}
