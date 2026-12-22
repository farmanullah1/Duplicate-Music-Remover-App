package com.example.di

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import com.example.core.ContextStringResolver
import com.example.core.DiagnosticsLogger
import com.example.core.StringResolver
import com.example.data.db.AppDatabase
import com.example.data.inspector.ApkAndDownloadInspector
import com.example.data.junk.JunkScanner
import com.example.data.cleaner.FolderZipArchiver
import com.example.data.privacy.ExifPrivacyStripper
import com.example.data.privacy.SecureShredder
import com.example.data.quality.BurstShotDetector
import com.example.data.quality.ScreenshotOcrIndexer
import com.example.data.report.StorageReportExporter
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.data.rules.SmartRulesRepository
import com.example.data.scan.FileScanner
import com.example.data.scan.Hasher
import com.example.data.scan.MediaStoreScanner
import com.example.data.scan.MetadataReader
import com.example.data.scan.ThermalThrottleController
import com.example.data.settings.SettingsRepository
import com.example.data.storage.StorageAnalyzer
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.ScopedDeleteCoordinator
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultRepository
import com.example.domain.usecase.ComputeStorageDiffUseCase
import com.example.domain.usecase.RecommendKeeperUseCase
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.ScanUseCase
import com.example.domain.usecase.SmartCleanUseCase
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("No AppContainer provided")
}

inline fun <reified VM : ViewModel> viewModelFactory(crossinline creator: () -> VM): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
    }

interface AppContainer {
    val context: Context
    val database: AppDatabase
    val diagnosticsLogger: DiagnosticsLogger
    val settingsRepository: SettingsRepository
    val fileRepository: FileRepository
    val statsRepository: StatsRepository
    val hasher: Hasher
    val fileScanner: FileScanner
    val mediaStoreScanner: MediaStoreScanner
    val metadataReader: MetadataReader
    val recycleBinManager: RecycleBinManager
    val fileOps: FileOps
    val junkScanner: JunkScanner
    val storageAnalyzer: StorageAnalyzer
    val socialMediaScanner: com.example.data.social.SocialMediaScanner
    val quickFolderScanner: com.example.data.cleaner.QuickFolderScanner
    val vaultCryptoManager: VaultCryptoManager
    val vaultRepository: VaultRepository
    val apkAndDownloadInspector: ApkAndDownloadInspector
    val recommendKeeperUseCase: RecommendKeeperUseCase
    val scanUseCase: ScanUseCase
    val trashUseCase: TrashUseCase
    val safeCleanupUseCase: SafeCleanupUseCase
    val smartCleanUseCase: SmartCleanUseCase
    val geminiAdvisorService: com.example.data.ai.GeminiAdvisorService
    val exifPrivacyStripper: ExifPrivacyStripper
    val computeStorageDiffUseCase: ComputeStorageDiffUseCase
    val cleanupHistoryRepository: CleanupHistoryRepository
    val screenshotOcrIndexer: ScreenshotOcrIndexer
    val smartRulesRepository: SmartRulesRepository
    val storageReportExporter: StorageReportExporter
    val thermalThrottleController: ThermalThrottleController
    val burstShotDetector: BurstShotDetector
    val folderZipArchiver: FolderZipArchiver
    val secureShredder: SecureShredder
    val scopedDeleteCoordinator: ScopedDeleteCoordinator
    val stringResolver: StringResolver
    val ioDispatcher: CoroutineDispatcher
    val defaultDispatcher: CoroutineDispatcher
}

class DefaultAppContainer(override val context: Context) : AppContainer {

    override val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    override val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default

    override val database: AppDatabase by lazy {
        Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "safai_db"
        )
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9
            )
            .build()
    }

    override val diagnosticsLogger: DiagnosticsLogger by lazy {
        DiagnosticsLogger(context.filesDir)
    }

    override val stringResolver: StringResolver by lazy {
        ContextStringResolver(context)
    }

    override val scopedDeleteCoordinator: ScopedDeleteCoordinator by lazy {
        ScopedDeleteCoordinator()
    }

    override val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(context)
    }

    override val fileRepository: FileRepository by lazy {
        FileRepository(
            scannedFileDao = database.scannedFileDao(),
            duplicateDao = database.duplicateDao(),
            exclusionDao = database.exclusionDao(),
            ioDispatcher = ioDispatcher,
            defaultDispatcher = defaultDispatcher
        )
    }

    override val statsRepository: StatsRepository by lazy {
        StatsRepository(
            scannedFileDao = database.scannedFileDao(),
            duplicateDao = database.duplicateDao(),
            recycleBinDao = database.recycleBinDao(),
            scanSessionDao = database.scanSessionDao(),
            ioDispatcher = ioDispatcher
        )
    }

    override val hasher: Hasher by lazy {
        Hasher()
    }

    override val fileScanner: FileScanner by lazy {
        FileScanner(context)
    }

    override val mediaStoreScanner: MediaStoreScanner by lazy {
        MediaStoreScanner(context)
    }

    override val metadataReader: MetadataReader by lazy {
        MetadataReader(context)
    }

    override val fileOps: FileOps by lazy {
        FileOps(context)
    }

    override val recycleBinManager: RecycleBinManager by lazy {
        RecycleBinManager(
            ctx = context,
            dao = database.recycleBinDao(),
            fileOps = fileOps,
            io = ioDispatcher,
            scopedDeletePrompter = scopedDeleteCoordinator
        )
    }

    override val junkScanner: JunkScanner by lazy {
        JunkScanner(
            ctx = context,
            scanner = fileScanner,
            io = ioDispatcher
        )
    }

    override val storageAnalyzer: StorageAnalyzer by lazy {
        StorageAnalyzer(fileScanner)
    }

    override val socialMediaScanner: com.example.data.social.SocialMediaScanner by lazy {
        com.example.data.social.SocialMediaScanner()
    }

    override val quickFolderScanner: com.example.data.cleaner.QuickFolderScanner by lazy {
        com.example.data.cleaner.QuickFolderScanner(ioDispatcher, context)
    }

    override val vaultCryptoManager: VaultCryptoManager by lazy {
        VaultCryptoManager()
    }

    override val vaultRepository: VaultRepository by lazy {
        VaultRepository(
            context = context,
            vaultDao = database.vaultDao(),
            scannedFileDao = database.scannedFileDao(),
            duplicateDao = database.duplicateDao(),
            fileOps = fileOps,
            cryptoManager = vaultCryptoManager,
            io = ioDispatcher
        )
    }

    override val apkAndDownloadInspector: ApkAndDownloadInspector by lazy {
        ApkAndDownloadInspector(
            context = context,
            scannedFileDao = database.scannedFileDao(),
            io = ioDispatcher
        )
    }

    override val recommendKeeperUseCase: RecommendKeeperUseCase by lazy {
        RecommendKeeperUseCase()
    }

    override val scanUseCase: ScanUseCase by lazy {
        ScanUseCase(
            context = context,
            fileScanner = fileScanner,
            mediaStoreScanner = mediaStoreScanner,
            metadataReader = metadataReader,
            hasher = hasher,
            recommendKeeperUseCase = recommendKeeperUseCase,
            scannedFileDao = database.scannedFileDao(),
            duplicateDao = database.duplicateDao(),
            exclusionDao = database.exclusionDao(),
            scanSessionDao = database.scanSessionDao(),
            ioDispatcher = ioDispatcher,
            defaultDispatcher = defaultDispatcher,
            diagnosticsLogger = diagnosticsLogger,
            scanSnapshotDao = database.scanSnapshotDao(),
            folderSyncStampDao = database.folderSyncStampDao(),
            scanCheckpointDao = database.scanCheckpointDao(),
            settingsRepository = settingsRepository,
            thermalThrottleController = thermalThrottleController,
            burstShotDetector = burstShotDetector
        )
    }

    override val trashUseCase: TrashUseCase by lazy {
        TrashUseCase(
            recycleBinManager = recycleBinManager,
            fileOps = fileOps,
            scannedFileDao = database.scannedFileDao(),
            duplicateDao = database.duplicateDao(),
            scanSessionDao = database.scanSessionDao(),
            recycleBinDao = database.recycleBinDao(),
            io = ioDispatcher,
            onStorageChanged = { com.example.widget.WidgetUpdater.updateAll(context) },
            context = context,
            settingsRepository = settingsRepository,
            scopedDeletePrompter = scopedDeleteCoordinator
        )
    }

    override val safeCleanupUseCase: SafeCleanupUseCase by lazy {
        SafeCleanupUseCase(
            context = context,
            recycleBinManager = recycleBinManager,
            fileOps = fileOps,
            scannedFileDao = database.scannedFileDao(),
            duplicateDao = database.duplicateDao(),
            scanSessionDao = database.scanSessionDao(),
            settingsRepository = settingsRepository,
            cleanupHistoryRepository = cleanupHistoryRepository,
            statsRepository = statsRepository,
            diagnostics = diagnosticsLogger,
            io = ioDispatcher,
            onStorageChanged = { com.example.widget.WidgetUpdater.updateAll(context) },
            scopedDeletePrompter = scopedDeleteCoordinator
        )
    }

    override val smartCleanUseCase: SmartCleanUseCase by lazy {
        SmartCleanUseCase(
            duplicateDao = database.duplicateDao(),
            scannedFileDao = database.scannedFileDao(),
            junkScanner = junkScanner,
            trashUseCase = trashUseCase,
            settingsRepository = settingsRepository,
            apkInspector = apkAndDownloadInspector,
            quickFolderScanner = quickFolderScanner,
            socialMediaScanner = socialMediaScanner,
            diagnostics = diagnosticsLogger,
            cleanupHistoryRepository = cleanupHistoryRepository,
            safeCleanupUseCase = safeCleanupUseCase
        )
    }

    override val geminiAdvisorService: com.example.data.ai.GeminiAdvisorService by lazy {
        com.example.data.ai.GeminiAdvisorService(
            diagnostics = diagnosticsLogger,
            settingsRepository = settingsRepository,
            context = context
        )
    }

    override val exifPrivacyStripper: ExifPrivacyStripper by lazy {
        ExifPrivacyStripper(
            context = context,
            recycleBinManager = recycleBinManager,
            diagnostics = diagnosticsLogger,
            ioDispatcher = ioDispatcher,
            settingsRepository = settingsRepository
        )
    }

    override val computeStorageDiffUseCase: ComputeStorageDiffUseCase by lazy {
        ComputeStorageDiffUseCase(
            scanSnapshotDao = database.scanSnapshotDao(),
            scanSessionDao = database.scanSessionDao(),
            ioDispatcher = ioDispatcher
        )
    }

    override val cleanupHistoryRepository: CleanupHistoryRepository by lazy {
        CleanupHistoryRepository(
            dao = database.cleanupHistoryDao(),
            trashUseCase = trashUseCase,
            ioDispatcher = ioDispatcher
        )
    }

    override val screenshotOcrIndexer: ScreenshotOcrIndexer by lazy {
        ScreenshotOcrIndexer(
            screenshotOcrDao = database.screenshotOcrDao(),
            ioDispatcher = ioDispatcher,
            diagnostics = diagnosticsLogger
        )
    }

    override val smartRulesRepository: SmartRulesRepository by lazy {
        SmartRulesRepository(
            smartRuleDao = database.smartRuleDao(),
            scannedFileDao = database.scannedFileDao(),
            quickFolderScanner = quickFolderScanner,
            socialMediaScanner = socialMediaScanner,
            settingsRepository = settingsRepository,
            trashUseCase = trashUseCase,
            vaultRepository = vaultRepository,
            cleanupHistoryRepository = cleanupHistoryRepository,
            statsRepository = statsRepository,
            ioDispatcher = ioDispatcher,
            safeCleanupUseCase = safeCleanupUseCase
        )
    }

    override val storageReportExporter: StorageReportExporter by lazy {
        StorageReportExporter(
            statsRepository = statsRepository,
            cleanupHistoryDao = database.cleanupHistoryDao(),
            settingsRepository = settingsRepository
        )
    }

    override val thermalThrottleController: ThermalThrottleController by lazy {
        ThermalThrottleController(context)
    }

    override val burstShotDetector: BurstShotDetector by lazy {
        BurstShotDetector()
    }

    override val folderZipArchiver: FolderZipArchiver by lazy {
        FolderZipArchiver(
            trashUseCase = trashUseCase,
            cleanupHistoryRepository = cleanupHistoryRepository,
            diagnostics = diagnosticsLogger,
            ioDispatcher = ioDispatcher
        )
    }

    override val secureShredder: SecureShredder by lazy {
        SecureShredder(
            scannedFileDao = database.scannedFileDao(),
            duplicateDao = database.duplicateDao(),
            cleanupHistoryRepository = cleanupHistoryRepository,
            diagnostics = diagnosticsLogger,
            ioDispatcher = ioDispatcher,
            settingsRepository = settingsRepository
        )
    }
}
