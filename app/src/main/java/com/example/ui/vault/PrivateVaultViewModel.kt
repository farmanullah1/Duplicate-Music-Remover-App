package com.example.ui.vault

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.StringResolver
import com.example.core.UiError
import com.example.data.db.VaultItemEntity
import com.example.data.repository.StatsRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultPinCrypto
import com.example.data.vault.VaultRepository
import kotlinx.coroutines.CancellationException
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
    private val diagnostics: DiagnosticsLogger? = null,
    private val stringResolver: StringResolver? = null,
    private val settingsRepository: SettingsRepository? = null
) : ViewModel() {

    private fun text(@StringRes resId: Int, fallback: String, vararg args: Any): String =
        stringResolver?.get(resId, *args) ?: if (args.isEmpty()) fallback else String.format(fallback, *args)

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

    private val _isDecoyMode = MutableStateFlow(false)
    val isDecoyMode: StateFlow<Boolean> = _isDecoyMode.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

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
        _isDecoyMode.value = false
        _authError.value = null
    }

    fun unlockWithPin(pin: String, settings: AppSettings): Boolean {
        if (VaultPinCrypto.verifyPin(pin, settings.vaultPinSalt, settings.vaultPinHash)) {
            unlock()
            return true
        }
        if (VaultPinCrypto.verifyPin(pin, settings.vaultDecoyPinSalt, settings.vaultDecoyPinHash)) {
            _isUnlocked.value = true
            _isDecoyMode.value = true
            _authError.value = null
            return true
        }
        return false
    }

    fun toggleSelection(id: Long) {
        val next = _selectedIds.value.toMutableSet()
        if (id in next) next.remove(id) else next.add(id)
        _selectedIds.value = next
    }

    fun setItemSelected(id: Long, selected: Boolean) {
        val next = _selectedIds.value.toMutableSet()
        if (selected) next.add(id) else next.remove(id)
        _selectedIds.value = next
    }

    fun setIdsSelected(ids: Collection<Long>, selected: Boolean) {
        val next = _selectedIds.value.toMutableSet()
        if (selected) next.addAll(ids) else next.removeAll(ids.toSet())
        _selectedIds.value = next
    }

    fun fillSelectedRange(orderedIds: List<Long>) {
        val selected = _selectedIds.value
        val indices = orderedIds.mapIndexedNotNull { idx, id -> if (id in selected) idx else null }
        if (indices.size < 2) return
        val lo = indices.first()
        val hi = indices.last()
        val next = selected.toMutableSet()
        for (i in lo..hi) {
            next.add(orderedIds[i])
        }
        _selectedIds.value = next
    }

    fun selectAllVisible() {
        _selectedIds.value = filteredItems.value.map { it.id }.toSet()
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun lock() {
        _isUnlocked.value = false
        _isDecoyMode.value = false
        _selectedIds.value = emptySet()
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
        if (_isDecoyMode.value) {
            onFinished("Added ${uris.size} item(s)")
            return
        }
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
                    if (!_isDecoyMode.value) {
                        val now = System.currentTimeMillis()
                        runCatching { settingsRepository?.update { it.copy(lastVaultItemAddedAtMs = now) } }
                            .onFailure { if (it is CancellationException) throw it }
                    }
                    onFinished(text(R.string.vm_vault_import_success, "Encrypted %1\$d item(s) into Private Vault", successCount))
                } else if (lastError != null) {
                    diagnostics?.logWarning(DiagnosticsSubsystem.VAULT, lastError)
                    _errorState.value = UiError(DiagnosticsSubsystem.VAULT, text(R.string.vm_vault_import_failed_title, "Vault Import Failed"), lastError, canRetry = false)
                    onFinished(lastError)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val msg = text(R.string.vm_vault_import_error_msg, "Could not encrypt file into vault")
                val err = diagnostics?.logError(DiagnosticsSubsystem.VAULT, msg, e)
                    ?: UiError(DiagnosticsSubsystem.VAULT, text(R.string.vm_vault_import_error_title, "Vault Import Error"), e.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed"))
                _errorState.value = err
                onFinished(err.message)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportVaultArchive(destUri: Uri, passphrase: String, onFinished: (String) -> Unit) {
        if (_isDecoyMode.value) {
            onFinished(text(R.string.vm_vault_export_decoy_empty, "Vault is empty — nothing to export"))
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = vaultRepository.exportEncryptedArchive(destUri, passphrase)
                res.onSuccess { count ->
                    if (!_isDecoyMode.value) {
                        val now = System.currentTimeMillis()
                        runCatching {
                            settingsRepository?.update {
                                it.copy(
                                    lastVaultBackupAtMs = now,
                                    vaultBackupBannerDismissedAtMs = 0L
                                )
                            }
                        }.onFailure { if (it is CancellationException) throw it }
                    }
                    onFinished(text(R.string.vm_vault_export_success, "Exported %1\$d encrypted item(s) to .safai-vault backup", count))
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    val msg = text(R.string.vm_vault_export_failed, "Vault export failed")
                    _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.VAULT, msg, err)
                        ?: UiError(DiagnosticsSubsystem.VAULT, text(R.string.vm_vault_export_failed_title, "Export Failed"), err.localizedMessage ?: msg)
                    onFinished(err.localizedMessage ?: msg)
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun importVaultArchive(srcUri: Uri, passphrase: String, onFinished: (String) -> Unit) {
        if (_isDecoyMode.value) {
            onFinished(text(R.string.vm_vault_import_decoy_blocked, "Cannot import backup in decoy session"))
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = vaultRepository.importEncryptedArchive(srcUri, passphrase)
                statsRepository.refresh()
                res.onSuccess { count ->
                    if (count > 0 && !_isDecoyMode.value) {
                        val now = System.currentTimeMillis()
                        runCatching { settingsRepository?.update { it.copy(lastVaultItemAddedAtMs = now) } }
                            .onFailure { if (it is CancellationException) throw it }
                    }
                    onFinished(text(R.string.vm_vault_archive_import_success, "Imported %1\$d encrypted item(s) into Private Vault", count))
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    val msg = text(R.string.vm_vault_archive_import_failed, "Vault archive import failed")
                    val wrongPass = text(R.string.vm_vault_archive_import_wrong_pass, "Wrong passphrase or corrupt archive")
                    _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.VAULT, msg, err)
                        ?: UiError(DiagnosticsSubsystem.VAULT, text(R.string.vm_vault_archive_import_failed_title, "Import Failed"), err.localizedMessage ?: wrongPass)
                    onFinished(err.localizedMessage ?: wrongPass)
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun loadDecryptedBytes(item: VaultItemEntity): ByteArray? =
        runCatching { vaultRepository.decryptToBytes(item) }
            .onFailure { err ->
                if (err is CancellationException) throw err
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Could not decrypt ${item.displayName}", err)
            }
            .getOrNull()

    suspend fun decryptPreviewFile(item: VaultItemEntity): File? =
        runCatching { vaultRepository.decryptToTempFile(item) }
            .onFailure { err ->
                if (err is CancellationException) throw err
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
                    onFinished(text(R.string.vm_vault_restore_success, "Restored %1\$s", item.displayName))
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Failed restoring ${item.displayName}", err)
                    onFinished(err.localizedMessage ?: text(R.string.vm_vault_restore_failed, "Restore failed"))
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
                _selectedIds.value = _selectedIds.value - item.id
                onFinished(text(R.string.vm_vault_shred_success, "Permanently removed %1\$s", item.displayName))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val err = diagnostics?.logError(DiagnosticsSubsystem.VAULT, "Failed removing ${item.displayName}", e)
                    ?: UiError(DiagnosticsSubsystem.VAULT, text(R.string.vm_vault_shred_error_title, "Vault Delete Error"), e.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed"))
                _errorState.value = err
                onFinished(err.message)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun restoreSelected(onFinished: (String) -> Unit) {
        val ids = _selectedIds.value
        val targets = items.value.filter { it.id in ids }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            var restored = 0
            try {
                for (item in targets) {
                    if (vaultRepository.restoreItem(item).isSuccess) restored++
                }
                _selectedIds.value = emptySet()
                statsRepository.refresh()
                onFinished(text(R.string.vm_vault_batch_restore_success, "Restored %1\$d item(s) out of Private Vault", restored))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val msg = text(R.string.vm_vault_batch_restore_failed, "Batch restore failed")
                val err = diagnostics?.logError(DiagnosticsSubsystem.VAULT, msg, e)
                    ?: UiError(DiagnosticsSubsystem.VAULT, text(R.string.vm_vault_batch_restore_error_title, "Batch Restore Error"), e.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed"))
                _errorState.value = err
                onFinished(err.message)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun shredSelected(onFinished: (String) -> Unit) {
        val ids = _selectedIds.value
        val targets = items.value.filter { it.id in ids }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            var shredded = 0
            try {
                for (item in targets) {
                    if (vaultRepository.shredItem(item)) shredded++
                }
                _selectedIds.value = emptySet()
                statsRepository.refresh()
                onFinished(text(R.string.vm_vault_batch_shred_success, "Permanently shredded %1\$d item(s)", shredded))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val msg = text(R.string.vm_vault_batch_shred_failed, "Batch shred failed")
                val err = diagnostics?.logError(DiagnosticsSubsystem.VAULT, msg, e)
                    ?: UiError(DiagnosticsSubsystem.VAULT, text(R.string.vm_vault_batch_shred_error_title, "Batch Shred Error"), e.localizedMessage ?: text(R.string.vm_generic_failed, "Operation failed"))
                _errorState.value = err
                onFinished(err.message)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun snoozeBackupBanner() {
        if (_isDecoyMode.value) return
        val repo = settingsRepository ?: return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            runCatching { repo.update { it.copy(vaultBackupBannerDismissedAtMs = now) } }
                .onFailure { if (it is CancellationException) throw it }
        }
    }

    override fun onCleared() {
        super.onCleared()
        vaultRepository.purgeTempPreviews()
    }
}
