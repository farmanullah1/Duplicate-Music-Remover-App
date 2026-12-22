package com.example.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.R
import com.example.core.DiagnosticsEntry
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.UiError
import com.example.data.db.ExclusionDao
import com.example.data.db.ExclusionEntity
import com.example.data.db.ScanSessionDao
import com.example.data.db.ScanSessionEntity
import com.example.data.db.ScannedFileDao
import com.example.data.repository.FileRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.DuplicateRulePreset
import com.example.data.settings.SettingsRepository
import com.example.data.vault.VaultPinCrypto
import com.example.service.AutoCleanWorker
import com.example.ui.duplicates.DuplicatesViewModel
import com.example.ui.duplicates.RulePresetPreview
import android.annotation.SuppressLint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class SettingsViewModel(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val scanSessionDao: ScanSessionDao,
    private val scannedFileDao: ScannedFileDao,
    private val fileRepository: FileRepository,
    private val exclusionDao: ExclusionDao,
    private val diagnostics: DiagnosticsLogger? = null
) : ViewModel() {

    @SuppressLint("StaticFieldLeak")
    private val context: Context = context.applicationContext ?: context

    val settings: StateFlow<AppSettings> = settingsRepository.flow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettings()
    )

    val history: StateFlow<List<ScanSessionEntity>> = scanSessionDao.history().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val exclusions: StateFlow<List<ExclusionEntity>> = exclusionDao.allFlow().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val exclusionCount: StateFlow<Int> = exclusionDao.count().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0
    )

    val diagnosticsEntries: StateFlow<List<DiagnosticsEntry>> =
        diagnostics?.entries ?: MutableStateFlow(emptyList())

    private val _pendingPresetPreview = MutableStateFlow<RulePresetPreview?>(null)
    val pendingPresetPreview: StateFlow<RulePresetPreview?> = _pendingPresetPreview.asStateFlow()

    private val _errorState = MutableStateFlow<UiError?>(null)
    val errorState: StateFlow<UiError?> = _errorState.asStateFlow()

    fun clearError() {
        _errorState.value = null
    }

    fun clearDiagnostics() {
        diagnostics?.clear()
    }

    fun exportDiagnosticsText(): String =
        diagnostics?.exportText() ?: "Safai Diagnostics Log — No entries."

    fun updateSettings(block: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            runCatching {
                settingsRepository.update(block)
            }.onFailure { err ->
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "Failed saving preference", err)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, "Settings Error", err.localizedMessage ?: "Failed saving setting")
            }
        }
    }

    fun setSavingsGoalBytes(goalBytes: Long) {
        updateSettings { it.copy(storageSavingsGoalBytes = goalBytes.coerceAtLeast(100_000_000L)) }
    }

    fun runAutoCleanNow() {
        runCatching {
            val req = OneTimeWorkRequestBuilder<AutoCleanWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "safai_manual_autoclean_now",
                ExistingWorkPolicy.REPLACE,
                req
            )
            diagnostics?.logInfo(DiagnosticsSubsystem.WORKER, "Manual Auto-Clean worker enqueued")
        }.onFailure { err ->
            _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.WORKER, "Could not schedule Auto-Clean", err)
        }
    }

    fun setVaultDisguisePins(realPin: String, decoyPin: String?): Result<Unit> {
        val cleanReal = realPin.trim()
        val cleanDecoy = decoyPin?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanReal.length < 4 || !cleanReal.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("Real PIN must be at least 4 digits (0-9)."))
        }
        if (cleanDecoy != null) {
            if (cleanDecoy.length < 4 || !cleanDecoy.all { it.isDigit() }) {
                return Result.failure(IllegalArgumentException("Decoy PIN must be at least 4 digits (0-9)."))
            }
            if (cleanDecoy == cleanReal) {
                return Result.failure(IllegalArgumentException("Decoy PIN must be different from Real PIN."))
            }
        }

        val realSalt = VaultPinCrypto.generateSaltHex()
        val realHash = VaultPinCrypto.hashPin(cleanReal, realSalt)
        val decoySalt = cleanDecoy?.let { VaultPinCrypto.generateSaltHex() }
        val decoyHash = if (cleanDecoy != null && decoySalt != null) {
            VaultPinCrypto.hashPin(cleanDecoy, decoySalt)
        } else null

        updateSettings { s ->
            s.copy(
                vaultDisguiseEnabled = true,
                vaultPinHash = realHash,
                vaultPinSalt = realSalt,
                vaultDecoyPinHash = decoyHash,
                vaultDecoyPinSalt = decoySalt
            )
        }
        diagnostics?.logInfo(DiagnosticsSubsystem.VAULT, "Calculator PIN disguise configured")
        return Result.success(Unit)
    }

    fun disableVaultDisguise() {
        updateSettings { s ->
            s.copy(
                vaultDisguiseEnabled = false,
                vaultPinHash = null,
                vaultPinSalt = null,
                vaultDecoyPinHash = null,
                vaultDecoyPinSalt = null
            )
        }
    }

    fun verifyCurrentVaultPin(pin: String): Boolean {
        val current = settings.value
        if (!current.vaultDisguiseEnabled || current.vaultPinHash.isNullOrBlank()) return true
        return VaultPinCrypto.verifyPin(pin.trim(), current.vaultPinSalt, current.vaultPinHash)
    }

    fun setVaultBackupReminderDays(days: Int) {
        val normalized = SettingsRepository.normalizeVaultBackupDays(days)
        updateSettings { it.copy(vaultBackupReminderDays = normalized) }
    }

    fun addExcludedFolder(path: String) {
        updateSettings {
            it.copy(excludedFolders = it.excludedFolders + path)
        }
    }

    fun removeExcludedFolder(path: String) {
        updateSettings {
            it.copy(excludedFolders = it.excludedFolders - path)
        }
    }

    fun addPriorityFolder(path: String) {
        updateSettings {
            it.copy(priorityFolders = it.priorityFolders + path)
        }
    }

    fun removePriorityFolder(path: String) {
        updateSettings {
            it.copy(priorityFolders = it.priorityFolders - path)
        }
    }

    fun addProtectedFolder(path: String) {
        updateSettings {
            it.copy(protectedFolders = it.protectedFolders + path)
        }
    }

    fun removeProtectedFolder(path: String) {
        updateSettings {
            it.copy(protectedFolders = it.protectedFolders - path)
        }
    }

    fun requestDuplicateRulePresetChange(preset: DuplicateRulePreset) {
        viewModelScope.launch {
            val groups = runCatching { fileRepository.groupsUi().first() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())
            if (groups.isEmpty()) {
                setDuplicateRulePreset(preset)
            } else {
                _pendingPresetPreview.value = DuplicatesViewModel.computeRulePresetPreview(
                    groups = groups,
                    preset = preset,
                    protectedFolders = settings.value.protectedFolders,
                    currentOverrides = emptyMap()
                )
            }
        }
    }

    fun confirmPendingPreset() {
        val preview = _pendingPresetPreview.value ?: return
        _pendingPresetPreview.value = null
        setDuplicateRulePreset(preview.preset)
    }

    fun dismissPendingPreset() {
        _pendingPresetPreview.value = null
    }

    fun setDuplicateRulePreset(preset: DuplicateRulePreset) {
        updateSettings {
            it.copy(duplicateRulePreset = preset)
        }
    }

    fun removeExclusion(e: ExclusionEntity) {
        viewModelScope.launch {
            runCatching { exclusionDao.remove(e) }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _errorState.value = diagnostics?.logError(
                        DiagnosticsSubsystem.STORAGE,
                        context.getString(R.string.vm_settings_remove_exclusion_failed),
                        err
                    )
                }
        }
    }

    fun clearAllExclusions() {
        viewModelScope.launch {
            runCatching { exclusionDao.clear() }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _errorState.value = diagnostics?.logError(
                        DiagnosticsSubsystem.STORAGE,
                        context.getString(R.string.vm_settings_clear_exclusions_failed),
                        err
                    )
                }
        }
    }

    suspend fun getFileNameForHash(hash: String): String? {
        return scannedFileDao.getByHash(hash)?.name
    }

    fun hasCrashLog(): Boolean {
        val f = File(context.filesDir, "crash.log")
        return f.exists() && f.length() > 0
    }

    fun clearCrashLog(): Boolean {
        val f = File(context.filesDir, "crash.log")
        return if (f.exists()) f.delete() else true
    }

    fun shareCrashLogIntent(): Intent? {
        val f = File(context.filesDir, "crash.log")
        if (!f.exists() || f.length() == 0L) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Safai Crash Log")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun exportCsv(uri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                val csvData = fileRepository.exportCsv()
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: throw IOException(context.getString(R.string.vm_settings_csv_open_failed))
                    stream.use { it.write(csvData.toByteArray(Charsets.UTF_8)) }
                }
                onResult(true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val msg = context.getString(R.string.vm_settings_csv_export_failed)
                _errorState.value = diagnostics?.logError(DiagnosticsSubsystem.STORAGE, msg, e)
                    ?: UiError(DiagnosticsSubsystem.STORAGE, context.getString(R.string.vm_settings_export_error_title), e.localizedMessage ?: msg)
                onResult(false)
            }
        }
    }
}
