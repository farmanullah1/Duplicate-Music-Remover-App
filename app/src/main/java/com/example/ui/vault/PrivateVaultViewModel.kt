package com.example.ui.vault

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.VaultItemEntity
import com.example.data.repository.StatsRepository
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class VaultCategoryFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    DOCS("Docs & Other")
}

class PrivateVaultViewModel(
    private val vaultRepository: VaultRepository,
    private val statsRepository: StatsRepository,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    val items: StateFlow<List<VaultItemEntity>> = vaultRepository.items.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _filter = MutableStateFlow(VaultCategoryFilter.ALL)
    val filter: StateFlow<VaultCategoryFilter> = _filter.asStateFlow()

    val filteredItems: StateFlow<List<VaultItemEntity>> = combine(items, _filter) { list, f ->
        when (f) {
            VaultCategoryFilter.ALL -> list
            VaultCategoryFilter.PHOTOS -> list.filter { it.mime?.startsWith("image/") == true }
            VaultCategoryFilter.VIDEOS -> list.filter { it.mime?.startsWith("video/") == true }
            VaultCategoryFilter.DOCS -> list.filter { it.mime?.startsWith("image/") != true && it.mime?.startsWith("video/") != true }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalBytes: StateFlow<Long> = vaultRepository.totalBytes.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0L
    )

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    fun setFilter(filter: VaultCategoryFilter) {
        _filter.value = filter
    }

    fun resetFilter() {
        _filter.value = VaultCategoryFilter.ALL
    }

    fun unlock() {
        _isUnlocked.value = true
        _authError.value = null
    }

    fun lock() {
        _isUnlocked.value = false
        vaultRepository.purgeTempPreviews()
    }

    fun setAuthError(msg: String?) {
        _authError.value = msg
        if (!msg.isNullOrBlank()) {
            diagnostics?.logWarning(DiagnosticsSubsystem.VAULT, msg)
        }
    }

    fun importUris(uris: List<Uri>, onFinished: (String) -> Unit) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                var successCount = 0
                var lastError: String? = null
                for (uri in uris) {
                    when (val res = vaultRepository.importFromUri(uri)) {
                        is VaultImportResult.Success -> successCount++
                        is VaultImportResult.Failure -> lastError = res.reason
                    }
                }
                statsRepository.refresh()
                if (successCount > 0) {
                    onFinished("Encrypted $successCount item(s) into Private Vault")
                } else if (lastError != null) {
                    diagnostics?.logWarning(DiagnosticsSubsystem.VAULT, lastError)
                    _errorState.value = UiError(DiagnosticsSubsystem.VAULT, "Vault Import Failed", lastError, canRetry = false)
                    onFinished(lastError)
                }
            } catch (e: Exception) {
                val err = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Could not encrypt file into vault", e)
                    ?: UiError(DiagnosticsSubsystem.VAULT, "Vault Import Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onFinished(err.message)
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun loadDecryptedBytes(item: VaultItemEntity): ByteArray? =
        runCatching { vaultRepository.decryptToBytes(item) }
            .onFailure { err ->
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Could not decrypt ${item.displayName}", err)
            }
            .getOrNull()

    suspend fun decryptPreviewFile(item: VaultItemEntity): File? =
        runCatching { vaultRepository.decryptToTempFile(item) }
            .onFailure { err ->
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Could not prepare preview for ${item.displayName}", err)
            }
            .getOrNull()

    fun restoreItem(item: VaultItemEntity, onFinished: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = vaultRepository.restoreItem(item)
                statsRepository.refresh()
                res.onSuccess {
                    onFinished("Restored ${item.displayName}")
                }.onFailure { err ->
                    _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Failed restoring ${item.displayName}", err)
                    onFinished(err.localizedMessage ?: "Restore failed")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun shredItem(item: VaultItemEntity, onFinished: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                vaultRepository.shredItem(item)
                onFinished("Permanently removed ${item.displayName}")
            } catch (e: Exception) {
                val err = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Failed removing ${item.displayName}", e)
                    ?: UiError(DiagnosticsSubsystem.VAULT, "Vault Delete Error", e.localizedMessage ?: "Failed")
                _errorState.value = err
                onFinished(err.message)
            } finally {
                _isBusy.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        vaultRepository.purgeTempPreviews()
    }
}
