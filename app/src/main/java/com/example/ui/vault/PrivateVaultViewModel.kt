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
import com.example.data.vault.VaultFolder
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultNote
import com.example.data.vault.VaultPinCrypto
import com.example.data.vault.VaultRepository
import com.example.data.vault.VaultWorkspaceData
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

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    private val _workspace = MutableStateFlow(VaultWorkspaceData())
    val workspace: StateFlow<VaultWorkspaceData> = _workspace.asStateFlow()

    val filteredNotes: StateFlow<List<VaultNote>> = combine(
        _workspace,
        _searchQuery,
        _selectedFolderId
    ) { ws, query, folderId ->
        val q = query.trim()
        ws.notes.filter { note ->
            val matchFolder = folderId == null || folderId == NOTES_ONLY_FILTER_ID || note.folderId == folderId
            val matchQuery = q.isEmpty() ||
                note.title.contains(q, ignoreCase = true) ||
                note.body.contains(q, ignoreCase = true)
            matchFolder && matchQuery
        }.sortedByDescending { it.updatedAtMs }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredItems: StateFlow<List<VaultItemEntity>> = combine(
        items,
        _filter,
        _searchQuery,
        _selectedFolderId,
        _workspace
    ) { list, f, query, folderId, ws ->
        if (folderId == NOTES_ONLY_FILTER_ID) return@combine emptyList()
        val q = query.trim()
        list.filter { item ->
            val matchCat = when (f) {
                VaultCategoryFilter.ALL -> true
                VaultCategoryFilter.PHOTOS -> item.mime?.startsWith("image/") == true
                VaultCategoryFilter.VIDEOS -> item.mime?.startsWith("video/") == true
                VaultCategoryFilter.DOCS -> item.mime?.startsWith("image/") != true && item.mime?.startsWith("video/") != true
            }
            val matchFolder = folderId == null || ws.itemFolderMap[item.id] == folderId
            val matchQuery = q.isEmpty() ||
                item.displayName.contains(q, ignoreCase = true) ||
                item.originalPath.contains(q, ignoreCase = true)
            matchCat && matchFolder && matchQuery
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

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedFolder(folderId: String?) {
        _selectedFolderId.value = folderId
    }

    fun resetFilter() {
        _filter.value = VaultCategoryFilter.ALL
        _searchQuery.value = ""
        _selectedFolderId.value = null
    }

    fun loadWorkspaceData() {
        if (_isDecoyMode.value) {
            _workspace.value = VaultWorkspaceData()
            return
        }
        viewModelScope.launch {
            _workspace.value = vaultRepository.loadWorkspace()
        }
    }

    fun createFolder(name: String, colorHex: Long = 0xFF0D9488L) {
        val clean = name.trim().take(40)
        if (_isDecoyMode.value || clean.isBlank()) return
        val next = _workspace.value.copy(
            folders = (_workspace.value.folders + VaultFolder(name = clean, colorHex = colorHex))
                .take(VaultWorkspaceData.MAX_FOLDERS)
        )
        _workspace.value = next
        viewModelScope.launch { vaultRepository.saveWorkspace(next) }
    }

    fun deleteFolder(folderId: String) {
        if (_isDecoyMode.value) return
        val cur = _workspace.value
        val next = cur.copy(
            folders = cur.folders.filterNot { it.id == folderId },
            itemFolderMap = cur.itemFolderMap.filterValues { it != folderId },
            notes = cur.notes.map { if (it.folderId == folderId) it.copy(folderId = null) else it }
        )
        if (_selectedFolderId.value == folderId) _selectedFolderId.value = null
        _workspace.value = next
        viewModelScope.launch { vaultRepository.saveWorkspace(next) }
    }

    fun assignItemToFolder(itemId: Long, folderId: String?) {
        if (_isDecoyMode.value) return
        val cur = _workspace.value
        val nextMap = if (folderId.isNullOrBlank()) cur.itemFolderMap - itemId else cur.itemFolderMap + (itemId to folderId)
        val next = cur.copy(itemFolderMap = nextMap)
        _workspace.value = next
        viewModelScope.launch { vaultRepository.saveWorkspace(next) }
    }

    fun saveNote(noteId: String?, title: String, body: String, folderId: String?) {
        if (_isDecoyMode.value) return
        val cleanTitle = title.trim().ifBlank { "Untitled Note" }.take(80)
        val cleanBody = body.take(20_000)
        if (cleanBody.isBlank() && title.isBlank()) return
        val cur = _workspace.value
        val now = System.currentTimeMillis()
        val updated = if (noteId != null && cur.notes.any { it.id == noteId }) {
            cur.notes.map {
                if (it.id == noteId) it.copy(title = cleanTitle, body = cleanBody, folderId = folderId, updatedAtMs = now)
                else it
            }
        } else {
            val newNote = VaultNote(title = cleanTitle, body = cleanBody, folderId = folderId, updatedAtMs = now)
            (listOf(newNote) + cur.notes).take(VaultWorkspaceData.MAX_NOTES)
        }
        val next = cur.copy(notes = updated)
        _workspace.value = next
        viewModelScope.launch { vaultRepository.saveWorkspace(next) }
    }

    fun deleteNote(noteId: String) {
        if (_isDecoyMode.value) return
        val next = _workspace.value.copy(notes = _workspace.value.notes.filterNot { it.id == noteId })
        _workspace.value = next
        viewModelScope.launch { vaultRepository.saveWorkspace(next) }
    }

    fun unlock() {
        _isUnlocked.value = true
        _isDecoyMode.value = false
        _authError.value = null
        loadWorkspaceData()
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
        _searchQuery.value = ""
        _selectedFolderId.value = null
        _workspace.value = VaultWorkspaceData()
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

    companion object {
        const val NOTES_ONLY_FILTER_ID = "__notes__"
    }
}
