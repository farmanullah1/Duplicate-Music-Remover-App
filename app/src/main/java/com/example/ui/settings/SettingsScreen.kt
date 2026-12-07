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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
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

    var showFolderDialog by remember { mutableStateOf<String?>(null) }
    var showExclusionsDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showVaultPinSetupDialog by remember { mutableStateOf(false) }
    var showSafetyTourModal by remember { mutableStateOf(false) }
    var diagSeverityFilter by remember { mutableStateOf<DiagnosticsSeverity?>(null) }
    var hasCrashLog by remember { mutableStateOf(false) }

    var scanningExpanded by rememberSaveable { mutableStateOf(false) }
    var cleaningExpanded by rememberSaveable { mutableStateOf(true) }
    var autoCleanExpanded by rememberSaveable { mutableStateOf(false) }
    var vaultSecurityExpanded by rememberSaveable { mutableStateOf(false) }
    var matchingExpanded by rememberSaveable { mutableStateOf(false) }
    var privacyCenterExpanded by rememberSaveable { mutableStateOf(true) }
    var safGrants by remember { mutableStateOf<List<PersistedSafGrant>>(emptyList()) }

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
                if (persisted) "Granted persistent access to ${StorageAccess.describeTreeUri(uri)}"
                else "Could not persist folder permission"
            )
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsv(uri) { success ->
                onShowSnackbar(if (success) "Report exported successfully" else "Failed to export report")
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
                        if (enabled) "Cloud AI features enabled"
                        else "Cloud AI disabled — running 100% offline"
                    )
                },
                onRevokeSafGrant = { uriString ->
                    StorageAccess.releaseTreeGrant(context, uriString)
                    safGrants = StorageAccess.persistedSafGrants(context)
                    onShowSnackbar("Revoked folder access")
                },
                onLaunchSafPicker = { safTreeLauncher.launch(null) },
                onOpenDiagnostics = { showDiagnosticsDialog = true }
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
                    onShowSnackbar("Background Auto-Clean queued")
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
                    onShowSnackbar("Calculator disguise disabled")
                }
            )
        }

        val quickTileCard: @Composable () -> Unit = {
            QuickSettingsTileCard(
                context = context,
                onShowSnackbar = onShowSnackbar
            )
        }

        val appearanceCard: @Composable () -> Unit = {
            SettingsAppearanceCard(
                settings = settings,
                onUpdateSettings = viewModel::updateSettings,
                onRestoreTips = {
                    viewModel.updateSettings { s -> s.copy(dismissedTips = emptySet()) }
                    onShowSnackbar("Guided tips restored")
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
                    onShowSnackbar("Crash log cleared")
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
                    item { quickTileCard() }
                    item { appearanceCard() }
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
                    item { scanningCard() }
                    item { cleaningCard() }
                    item { autoCleanCard() }
                    item { savingsGoalCard() }
                    item { vaultDisguiseCard() }
                    item { quickTileCard() }
                    item { appearanceCard() }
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
                onShowSnackbar("All ignored pairs cleared")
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
                onShowSnackbar("Diagnostics log cleared")
            },
            exportDiagnosticsText = viewModel::exportDiagnosticsText,
            onShowSnackbar = onShowSnackbar,
            onDismiss = { showDiagnosticsDialog = false }
        )
    }

    if (showVaultPinSetupDialog) {
        VaultPinSetupDialog(
            onSavePins = viewModel::setVaultDisguisePins,
            onSuccess = {
                showVaultPinSetupDialog = false
                onShowSnackbar("Vault Calculator Disguise PIN saved")
            },
            onDismiss = { showVaultPinSetupDialog = false }
        )
    }

    if (showSafetyTourModal) {
        SafetyTourSheet(
            onFinish = {
                showSafetyTourModal = false
                viewModel.updateSettings { it.copy(safetyTourCompleted = true) }
                onShowSnackbar("Safety Tour completed")
            },
            onDismiss = { showSafetyTourModal = false }
        )
    }

    pendingPresetPreview?.let { preview ->
        RulePresetPreviewDialog(
            preview = preview,
            onConfirm = {
                viewModel.confirmPendingPreset()
                onShowSnackbar("Default rule set to '${preview.preset.label}'")
            },
            onDismiss = viewModel::dismissPendingPreset
        )
    }
}
