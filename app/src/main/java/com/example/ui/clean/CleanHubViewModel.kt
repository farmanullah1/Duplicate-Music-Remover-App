package com.example.ui.clean

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.HomeStats
import com.example.data.repository.StatsRepository
import com.example.data.scan.ScanState
import com.example.data.scan.ScanStateHolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

@Immutable
data class CleanHubUiState(
    val stats: HomeStats? = null,
    val isScanning: Boolean = false
)

class CleanHubViewModel(
    statsRepository: StatsRepository,
    scanStateFlow: Flow<ScanState> = ScanStateHolder.state
) : ViewModel() {

    private val statsFlow: Flow<HomeStats?> = statsRepository.stats

    val uiState: StateFlow<CleanHubUiState> = combine(
        statsFlow.onStart { emit(null) },
        scanStateFlow.onStart { emit(ScanState.Idle) }
    ) { stats, scanState ->
        CleanHubUiState(
            stats = stats,
            isScanning = scanState is ScanState.Running
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CleanHubUiState()
    )
}
