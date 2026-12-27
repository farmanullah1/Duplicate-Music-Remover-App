package com.example.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.settings.CustomizationDefaults
import com.example.data.settings.SettingsBackupJsonCodec
import com.example.data.settings.SettingsBackupParseResult
import com.example.ui.theme.CustomAccentColorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.core.DiagnosticsSeverity
import com.example.core.PersistedSafGrant
import com.example.core.StorageAccess
import com.example.di.LocalAppContainer
import com.example.di.viewModelFactory
import com.example.ui.components.SafaiScreenScaffold
import com.example.ui.components.SafetyTourSheet
import com.example.ui.components.TwoPaneSplitLayout
import com.example.ui.duplicates.RulePresetPreviewDialog
import com.example.ui.theme.Spacing

@Composable
fun SettingsScreen(
    onShowSnackbar: (String) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = run {
        val c = LocalAppContainer.current
        viewModel(factory = viewModelFactory {
            SettingsViewModel(
                context = c.context,
                settingsRepository = c.settingsRepository,
                scanSessionDao = c.database.scanSessionDao(),
                scannedFileDao = c.database.scannedFileDao(),
                fileRepository = c.fileRepository,
                exclusionDao = c.database.exclusionDao(),
                diagnostics = c.diagnosticsLogger
            )
        })
    }
) {
    val context = LocalContext.current
    val appContainer = LocalAppContainer.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val exclusions by viewModel.exclusions.collectAsStateWithLifecycle()
    val exclusionCount by viewModel.exclusionCount.collectAsStateWithLifecycle()
    val diagnosticsEntries by viewModel.diagnosticsEntries.collectAsStateWithLifecycle()
    val errorState by viewModel.errorState.collectAsStateWithLifecycle()
    val pendingPresetPreview by viewModel.pendingPresetPreview.collectAsStateWithLifecycle()

    var showFolderDialog by rememberSaveable { mutableStateOf<String?>(null) }
    var showExclusionsDialog by rememberSaveable { mutableStateOf(false) }
    var showDiagnosticsDialog by rememberSaveable { mutableStateOf(false) }
    var showVaultPinSetupDialog by rememberSaveable { mutableStateOf(false) }
    var showSafetyTourModal by rememberSaveable { mutableStateOf(false) }
    var diagSeverityFilter by rememberSaveable { mutableStateOf<DiagnosticsSeverity?>(null) }
    var hasCrashLog by remember { mutableStateOf(false) }

    var scanningExpanded by rememberSaveable { mutableStateOf(false) }
    var cleaningExpanded by rememberSaveable { mutableStateOf(true) }
    var autoCleanExpanded by rememberSaveable { mutableStateOf(false) }
    var vaultSecurityExpanded by rememberSaveable { mutableStateOf(false) }
    var matchingExpanded by rememberSaveable { mutableStateOf(false) }
    var privacyCenterExpanded by rememberSaveable { mutableStateOf(true) }
    var layoutExpanded by rememberSaveable { mutableStateOf(true) }
    var quietHoursExpanded by rememberSaveable { mutableStateOf(false) }
    var unitsBackupExpanded by rememberSaveable { mutableStateOf(false) }
    var showCustomAccentDialog by rememberSaveable { mutableStateOf(false) }
    var pendingBackupImport by remember { mutableStateOf<SettingsBackupParseResult.Valid?>(null) }
    var safGrants by remember { mutableStateOf<List<PersistedSafGrant>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            hasCrashLog = viewModel.hasCrashLog()
            safGrants = StorageAccess.persistedSafGrants(context)
        }
    }

    val safTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val persisted = StorageAccess.persistTreeGrant(context, uri)
            safGrants = StorageAccess.persistedSafGrants(context)
            onShowSnackbar(
                if (persisted) {
                    context.getString(R.string.settings_snack_saf_granted, StorageAccess.describeTreeUri(uri))
                } else {
                    context.getString(R.string.settings_snack_saf_failed)
                }
            )
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsv(uri) { success ->
                onShowSnackbar(
                    context.getString(
                        if (success) R.string.settings_snack_csv_success else R.string.settings_snack_csv_failed
                    )
                )
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val rules = appContainer.database.smartRuleDao().all()
                        val json = SettingsBackupJsonCodec.exportJson(settings, rules)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Output stream unavailable")
                        rules.size
                    }
                }
                result.onSuccess { ruleCount ->
                    onShowSnackbar(context.getString(R.string.custom_backup_export_ok, ruleCount))
                }.onFailure {
                    onShowSnackbar(context.getString(R.string.custom_backup_export_fail))
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val parsed = runCatching {
                    withContext(Dispatchers.IO) {
                        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: ""
                        SettingsBackupJsonCodec.parseBackup(raw, settings)
                    }
                }.getOrElse { err ->
                    SettingsBackupParseResult.Invalid(err.localizedMessage ?: "Unreadable file")
                }
                when (parsed) {
                    is SettingsBackupParseResult.Valid -> pendingBackupImport = parsed
                    is SettingsBackupParseResult.Invalid -> {
                        onShowSnackbar(context.getString(R.string.custom_backup_import_invalid, parsed.reason))
                    }
                }
            }
        }
    }

    SafaiScreenScaffold(
        title = stringResource(R.string.settings_title),
        onNavigateBack = onNavigateBack,
        showSettingsButton = false,
        error = errorState,
        onRetryError = { viewModel.clearError() },
        onDismissError = { viewModel.clearError() },
        modifier = modifier
    ) { contentModifier ->
        val permissionsCard: @Composable () -> Unit = {
            PermissionsModeCard(
                context = context,
                diagnostics = appContainer.diagnosticsLogger,
                onShowSnackbar = onShowSnackbar
            )
        }

        val privacyCenterCard: @Composable () -> Unit = {
            PrivacyCenterCard(
                settings = settings,
                expanded = privacyCenterExpanded,
                onToggleExpanded = { privacyCenterExpanded = !privacyCenterExpanded },
                safGrants = safGrants,
                diagnosticsCount = diagnosticsEntries.size,
                onToggleCloudAi = { enabled ->
                    viewModel.updateSettings { s ->
                        s.copy(
                            cloudAiEnabled = enabled,
                            cloudAiConsentGrantedAtMs = if (enabled) System.currentTimeMillis() else 0L
                        )
                    }
                    onShowSnackbar(
                        context.getString(
                            if (enabled) R.string.settings_snack_cloud_ai_on else R.string.settings_snack_cloud_ai_off
                        )
                    )
                },
                onRevokeSafGrant = { uriString ->
                    StorageAccess.releaseTreeGrant(context, uriString)
                    safGrants = StorageAccess.persistedSafGrants(context)
                    onShowSnackbar(context.getString(R.string.settings_snack_saf_revoked))
                },
                onLaunchSafPicker = { safTreeLauncher.launch(null) },
                onOpenDiagnostics = { showDiagnosticsDialog = true }
            )
        }

        val privacyHealthCard: @Composable () -> Unit = {
            PrivacyHealthChecklistCard(
                settings = settings,
                onFixCheck = { checkId ->
                    if (checkId == PrivacyCheckId.PROTECTED_FOLDERS) {
                        showFolderDialog = "protected"
                    } else {
                        viewModel.updateSettings { s -> applyPrivacyHealthFix(s, checkId) }
                        onShowSnackbar(context.getString(R.string.privacy_check_fixed_snack))
                    }
                }
            )
        }

        val scanningCard: @Composable () -> Unit = {
            ScanningSettingsCard(
                context = context,
                settings = settings,
                expanded = scanningExpanded,
                diagnostics = appContainer.diagnosticsLogger,
                onToggleExpanded = { scanningExpanded = !scanningExpanded },
                onUpdateSettings = viewModel::updateSettings,
                onRemoveExcludedFolder = viewModel::removeExcludedFolder,
                onOpenAddExcludedFolder = { showFolderDialog = "excluded" },
                onShowSnackbar = onShowSnackbar
            )
        }

        val cleaningCard: @Composable () -> Unit = {
            CleaningSettingsCard(
                settings = settings,
                exclusionCount = exclusionCount,
                expanded = cleaningExpanded,
                onToggleExpanded = { cleaningExpanded = !cleaningExpanded },
                onSelectPreset = viewModel::requestDuplicateRulePresetChange,
                onAddProtectedFolder = viewModel::addProtectedFolder,
                onRemoveProtectedFolder = viewModel::removeProtectedFolder,
                onOpenBrowseProtected = { showFolderDialog = "protected" },
                onOpenExclusions = { showExclusionsDialog = true },
                onRemovePriorityFolder = viewModel::removePriorityFolder,
                onOpenAddPriorityFolder = { showFolderDialog = "priority" },
                onUpdateSettings = viewModel::updateSettings
            )
        }

        val autoCleanCard: @Composable () -> Unit = {
            AutoCleanRulesCard(
                settings = settings,
                expanded = autoCleanExpanded,
                onToggleExpanded = { autoCleanExpanded = !autoCleanExpanded },
                onUpdateSettings = viewModel::updateSettings,
                onRunAutoCleanNow = {
                    viewModel.runAutoCleanNow()
                    onShowSnackbar(context.getString(R.string.settings_snack_autoclean_queued))
                }
            )
        }

        val savingsGoalCard: @Composable () -> Unit = {
            SavingsGoalSettingsCard(
                settings = settings,
                onSelectGoalBytes = viewModel::setSavingsGoalBytes
            )
        }

        val vaultDisguiseCard: @Composable () -> Unit = {
            VaultDisguiseCard(
                settings = settings,
                expanded = vaultSecurityExpanded,
                onToggleExpanded = { vaultSecurityExpanded = !vaultSecurityExpanded },
                onConfigurePins = { showVaultPinSetupDialog = true },
                onDisableDisguise = {
                    viewModel.disableVaultDisguise()
                    onShowSnackbar(context.getString(R.string.settings_snack_disguise_disabled))
                },
                onSelectBackupCadence = viewModel::setVaultBackupReminderDays,
                onSelectVaultAutoLockSeconds = { secs ->
                    viewModel.updateSettings { s ->
                        s.copy(vaultAutoLockSeconds = CustomizationDefaults.normalizeVaultAutoLockSeconds(secs))
                    }
                }
            )
        }

        val quickTileCard: @Composable () -> Unit = {
            QuickSettingsTileCard(
                context = context,
                onShowSnackbar = onShowSnackbar
            )
        }

        val layoutCard: @Composable () -> Unit = {
            SettingsLayoutCard(
                settings = settings,
                expanded = layoutExpanded,
                onToggleExpanded = { layoutExpanded = !layoutExpanded },
                onUpdateSettings = viewModel::updateSettings,
                onResetLayout = {
                    viewModel.updateSettings { s ->
                        s.copy(
                            startTabRoute = "home",
                            homeCardOrder = CustomizationDefaults.DEFAULT_HOME_CARD_ORDER,
                            hiddenHomeCards = CustomizationDefaults.DEFAULT_HIDDEN_HOME_CARDS
                        )
                    }
                    onShowSnackbar(context.getString(R.string.custom_layout_reset_snack))
                }
            )
        }

        val quietHoursCard: @Composable () -> Unit = {
            SettingsQuietHoursAndAlertsCard(
                settings = settings,
                expanded = quietHoursExpanded,
                onToggleExpanded = { quietHoursExpanded = !quietHoursExpanded },
                onUpdateSettings = viewModel::updateSettings
            )
        }

        val unitsBackupCard: @Composable () -> Unit = {
            SettingsUnitsHapticsBackupCard(
                settings = settings,
                expanded = unitsBackupExpanded,
                onToggleExpanded = { unitsBackupExpanded = !unitsBackupExpanded },
                onUpdateSettings = viewModel::updateSettings,
                onExportJsonBackup = {
                    exportBackupLauncher.launch("safai_settings_backup_${System.currentTimeMillis()}.json")
                },
                onImportJsonBackup = {
                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )
        }

        val appearanceCard: @Composable () -> Unit = {
            SettingsAppearanceCard(
                settings = settings,
                onUpdateSettings = viewModel::updateSettings,
                onOpenCustomAccentPicker = { showCustomAccentDialog = true },
                onRestoreTips = {
                    viewModel.updateSettings { s -> s.copy(dismissedTips = emptySet()) }
                    onShowSnackbar(context.getString(R.string.settings_snack_tips_restored))
                },
                onReplaySafetyTour = { showSafetyTourModal = true }
            )
        }

        val historyCard: @Composable () -> Unit = {
            SettingsHistoryCard(
                history = history,
                onExportCsv = { csvLauncher.launch("safai_duplicates_report_${System.currentTimeMillis()}.csv") }
            )
        }

        val matchingCard: @Composable () -> Unit = {
            HowMatchingWorksCard(
                expanded = matchingExpanded,
                onToggle = { matchingExpanded = !matchingExpanded }
            )
        }

        val diagnosticsCard: @Composable () -> Unit = {
            DiagnosticsSummaryCard(
                entryCount = diagnosticsEntries.size,
                onOpenDiagnostics = { showDiagnosticsDialog = true }
            )
        }

        val aboutCard: @Composable () -> Unit = {
            SettingsAboutCard(
                context = context,
                diagnostics = appContainer.diagnosticsLogger,
                hasCrashLog = hasCrashLog,
                shareCrashLogIntent = viewModel::shareCrashLogIntent,
                onClearCrashLog = {
                    viewModel.clearCrashLog()
                    hasCrashLog = false
                    onShowSnackbar(context.getString(R.string.settings_snack_crash_log_cleared))
                },
                onShowSnackbar = onShowSnackbar
            )
        }

        TwoPaneSplitLayout(
            modifier = contentModifier.padding(horizontal = Spacing.md),
            primaryWeight = 0.48f,
            secondaryWeight = 0.52f,
            primaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(end = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                ) {
                    item { permissionsCard() }
                    item { privacyCenterCard() }
                    item { privacyHealthCard() }
                    item { scanningCard() }
                    item { cleaningCard() }
                    item { autoCleanCard() }
                    item { savingsGoalCard() }
                }
            },
            secondaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                ) {
                    item { vaultDisguiseCard() }
                    item { quietHoursCard() }
                    item { layoutCard() }
                    item { quickTileCard() }
                    item { appearanceCard() }
                    item { unitsBackupCard() }
                    item { historyCard() }
                    item { matchingCard() }
                    item { diagnosticsCard() }
                    item { aboutCard() }
                }
            },
            compactContent = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(top = Spacing.xs, bottom = Spacing.xxl)
                ) {
                    item { permissionsCard() }
                    item { privacyCenterCard() }
                    item { privacyHealthCard() }
                    item { scanningCard() }
                    item { cleaningCard() }
                    item { autoCleanCard() }
                    item { savingsGoalCard() }
                    item { vaultDisguiseCard() }
                    item { quietHoursCard() }
                    item { layoutCard() }
                    item { quickTileCard() }
                    item { appearanceCard() }
                    item { unitsBackupCard() }
                    item { historyCard() }
                    item { matchingCard() }
                    item { diagnosticsCard() }
                    item { aboutCard() }
                }
            }
        )
    }

    if (showFolderDialog != null) {
        SettingsFolderPickerDialog(
            onSelectPath = { path ->
                when (showFolderDialog) {
                    "excluded" -> viewModel.addExcludedFolder(path)
                    "priority" -> viewModel.addPriorityFolder(path)
                    "protected" -> viewModel.addProtectedFolder(path)
                }
                showFolderDialog = null
            },
            onDismiss = { showFolderDialog = null }
        )
    }

    if (showExclusionsDialog) {
        IgnoredPairsDialog(
            exclusions = exclusions,
            resolveFileName = viewModel::getFileNameForHash,
            onRemoveExclusion = viewModel::removeExclusion,
            onClearAll = {
                viewModel.clearAllExclusions()
                onShowSnackbar(context.getString(R.string.settings_snack_exclusions_cleared))
            },
            onDismiss = { showExclusionsDialog = false }
        )
    }

    if (showDiagnosticsDialog) {
        DiagnosticsLogDialog(
            context = context,
            diagnosticsEntries = diagnosticsEntries,
            diagnosticsLogger = appContainer.diagnosticsLogger,
            severityFilter = diagSeverityFilter,
            onSelectSeverity = { diagSeverityFilter = it },
            onClearDiagnostics = {
                viewModel.clearDiagnostics()
                onShowSnackbar(context.getString(R.string.settings_snack_diagnostics_cleared))
            },
            exportDiagnosticsText = viewModel::exportDiagnosticsText,
            onShowSnackbar = onShowSnackbar,
            onDismiss = { showDiagnosticsDialog = false }
        )
    }

    if (showVaultPinSetupDialog) {
        VaultPinSetupDialog(
            hasExistingPin = settings.vaultDisguiseEnabled && !settings.vaultPinHash.isNullOrBlank(),
            onVerifyCurrentPin = viewModel::verifyCurrentVaultPin,
            onSavePins = viewModel::setVaultDisguisePins,
            onSuccess = {
                showVaultPinSetupDialog = false
                onShowSnackbar(context.getString(R.string.settings_snack_vault_pin_saved))
            },
            onDismiss = { showVaultPinSetupDialog = false }
        )
    }

    if (showSafetyTourModal) {
        SafetyTourSheet(
            onFinish = {
                showSafetyTourModal = false
                viewModel.updateSettings { it.copy(safetyTourCompleted = true) }
                onShowSnackbar(context.getString(R.string.settings_snack_tour_completed))
            },
            onDismiss = { showSafetyTourModal = false }
        )
    }

    if (showCustomAccentDialog) {
        CustomAccentPickerDialog(
            initialArgb = settings.customAccentHex,
            onApply = { argb ->
                showCustomAccentDialog = false
                viewModel.updateSettings { s ->
                    s.copy(customAccentHex = argb, dynamicColor = false)
                }
                onShowSnackbar(
                    context.getString(R.string.custom_accent_applied_snack, CustomAccentColorMath.formatHex(argb))
                )
            },
            onReset = {
                showCustomAccentDialog = false
                viewModel.updateSettings { s -> s.copy(customAccentHex = null) }
                onShowSnackbar(context.getString(R.string.custom_accent_reset_snack))
            },
            onDismiss = { showCustomAccentDialog = false }
        )
    }

    pendingBackupImport?.let { valid ->
        ImportBackupConfirmDialog(
            pending = valid,
            onConfirm = {
                pendingBackupImport = null
                coroutineScope.launch {
                    viewModel.updateSettings { valid.bundle.settings }
                    val inserted = withContext(Dispatchers.IO) {
                        val dao = appContainer.database.smartRuleDao()
                        val existingSignatures = dao.all().map { r ->
                            "${r.name.lowercase()}|${r.sourceType}|${r.minAgeDays}|${r.minSizeMb}|${r.nameContains.lowercase()}|${r.actionType}"
                        }.toMutableSet()
                        var count = 0
                        for (rule in valid.bundle.smartRules) {
                            val sig = "${rule.name.lowercase()}|${rule.sourceType}|${rule.minAgeDays}|${rule.minSizeMb}|${rule.nameContains.lowercase()}|${rule.actionType}"
                            if (existingSignatures.add(sig)) {
                                dao.insert(rule)
                                count++
                            }
                        }
                        count
                    }
                    onShowSnackbar(context.getString(R.string.custom_backup_import_ok, inserted))
                }
            },
            onDismiss = { pendingBackupImport = null }
        )
    }

    pendingPresetPreview?.let { preview ->
        RulePresetPreviewDialog(
            preview = preview,
            onConfirm = {
                viewModel.confirmPendingPreset()
                onShowSnackbar(context.getString(R.string.settings_snack_preset_updated, preview.preset.label))
            },
            onDismiss = viewModel::dismissPendingPreset
        )
    }
}
