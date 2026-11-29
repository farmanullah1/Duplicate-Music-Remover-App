package com.example

import android.app.Application
import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.cleaner.QuickFolderScanner
import com.example.data.db.AppDatabase
import com.example.data.db.FolderSyncStampEntity
import com.example.data.db.ScanCheckpointEntity
import com.example.data.db.ScannedFileEntity
import com.example.data.db.SmartRuleEntity
import com.example.data.scan.FileScanner
import com.example.data.settings.AppSettings
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.StatsRepository
import com.example.data.rules.RuleActionType
import com.example.data.rules.RuleSourceType
import com.example.data.rules.SmartRulesRepository
import com.example.data.scan.MetadataReader
import com.example.data.settings.SettingsRepository
import com.example.data.social.SocialMediaScanner
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultRepository
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DeltaSyncAndCheckpointTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var trashUseCase: TrashUseCase
    private lateinit var smartRulesRepository: SmartRulesRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepository = SettingsRepository(context)
        val fileOps = FileOps(context)
        val recycleBinManager = RecycleBinManager(
            ctx = context,
            dao = db.recycleBinDao(),
            fileOps = fileOps,
            io = Dispatchers.Unconfined
        )
        trashUseCase = TrashUseCase(
            recycleBinManager = recycleBinManager,
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            recycleBinDao = db.recycleBinDao(),
            io = Dispatchers.Unconfined
        )
        val historyRepo = CleanupHistoryRepository(
            dao = db.cleanupHistoryDao(),
            trashUseCase = trashUseCase,
            ioDispatcher = Dispatchers.Unconfined
        )
        val vaultRepo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = fileOps,
            cryptoManager = VaultCryptoManager(),
            io = Dispatchers.Unconfined
        )
        val statsRepo = StatsRepository(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            recycleBinDao = db.recycleBinDao(),
            scanSessionDao = db.scanSessionDao(),
            ioDispatcher = Dispatchers.Unconfined
        )
        smartRulesRepository = SmartRulesRepository(
            smartRuleDao = db.smartRuleDao(),
            scannedFileDao = db.scannedFileDao(),
            quickFolderScanner = QuickFolderScanner(Dispatchers.Unconfined),
            socialMediaScanner = SocialMediaScanner(),
            settingsRepository = settingsRepository,
            trashUseCase = trashUseCase,
            vaultRepository = vaultRepo,
            cleanupHistoryRepository = historyRepo,
            statsRepository = statsRepo,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @After
    fun tearDown() {
        ShadowMediaMetadataRetriever.reset()
        db.close()
    }

    @Test
    fun folderSyncStampsAndScanCheckpointDaoRoundTrip() = runBlocking {
        val stamp = FolderSyncStampEntity(
            folderPath = "/storage/emulated/0/Download",
            folderModifiedMs = 1_730_000_000_000L,
            fileCount = 42,
            lastSyncedScanId = 9L,
            updatedAtMs = 1_730_000_005_000L
        )
        db.folderSyncStampDao().upsertAll(listOf(stamp))
        val fetchedStamps = db.folderSyncStampDao().all()
        assertEquals(1, fetchedStamps.size)
        assertEquals(42, fetchedStamps.first().fileCount)

        val checkpoint = ScanCheckpointEntity(
            id = 1,
            scanId = 9L,
            accessMode = "ALL_FILES",
            phase = "HASHING",
            totalCandidates = 500,
            processedCount = 240,
            lastProcessedPath = "/storage/emulated/0/Download/item.mp4",
            updatedAtMs = 1_730_000_010_000L,
            isCompleted = false
        )
        db.scanCheckpointDao().upsert(checkpoint)
        val loaded = db.scanCheckpointDao().getActive()
        assertNotNull(loaded)
        assertEquals(240, loaded?.processedCount)
        assertFalse(loaded?.isCompleted == true)

        db.scanCheckpointDao().markCompleted(1_730_000_020_000L)
        assertTrue(db.scanCheckpointDao().getActive()?.isCompleted == true)

        db.scanCheckpointDao().clear()
        assertNull(db.scanCheckpointDao().getActive())
    }

    @Test
    fun metadataReaderCachesResultsAndClearsCleanly() {
        val audioFile = tempFolder.newFile("voice_memo.mp3").apply {
            writeBytes(ByteArray(256) { 1 })
        }
        ShadowMediaMetadataRetriever.addMetadata(
            audioFile.absolutePath,
            MediaMetadataRetriever.METADATA_KEY_TITLE,
            "Daily Standup"
        )
        ShadowMediaMetadataRetriever.addMetadata(
            audioFile.absolutePath,
            MediaMetadataRetriever.METADATA_KEY_DURATION,
            "12500"
        )

        val reader = MetadataReader(context)
        assertEquals(0, reader.cachedEntriesCount())

        val first = reader.audio(audioFile.absolutePath, audioFile.length(), audioFile.lastModified())
        assertEquals("Daily Standup", first?.title)
        assertEquals(12_500L, first?.durationMs)
        assertEquals(1, reader.cachedEntriesCount())

        // Second lookup hits LruCache without incrementing cache entry count
        val second = reader.audio(audioFile.absolutePath, audioFile.length(), audioFile.lastModified())
        assertEquals(first, second)
        assertEquals(1, reader.cachedEntriesCount())

        reader.clearCaches()
        assertEquals(0, reader.cachedEntriesCount())
    }

    @Test
    fun smartRulePreviewAndExecuteRespectAgeSizeKeywordAndProtectedFolders() = runBlocking {
        val root = tempFolder.newFolder("storage_root")
        val downloadDir = File(root, "Download").apply { mkdirs() }
        val protectedSubDir = File(downloadDir, "KeepSafe").apply { mkdirs() }

        val now = System.currentTimeMillis()
        val oldMs = now - 45L * 86_400_000L

        val targetFile = File(downloadDir, "old_invoice_backup.pdf").apply {
            writeBytes(ByteArray(2 * 1024 * 1024) { 5 })
            setLastModified(oldMs)
        }
        val freshFile = File(downloadDir, "recent_invoice_backup.pdf").apply {
            writeBytes(ByteArray(2 * 1024 * 1024) { 6 })
            setLastModified(now)
        }
        val protectedFile = File(protectedSubDir, "old_invoice_safe.pdf").apply {
            writeBytes(ByteArray(2 * 1024 * 1024) { 7 })
            setLastModified(oldMs)
        }

        settingsRepository.update {
            it.copy(protectedFolders = it.protectedFolders + protectedSubDir.absolutePath)
        }

        val rule = SmartRuleEntity(
            name = "Old PDF Invoices",
            sourceType = RuleSourceType.DOWNLOADS.name,
            minAgeDays = 30,
            minSizeMb = 1,
            nameContains = "invoice",
            actionType = RuleActionType.RECYCLE_BIN.name,
            enabled = true,
            includeInAutoClean = true,
            createdAtMs = now
        )
        val savedId = smartRulesRepository.saveRule(rule)
        val savedRule = rule.copy(id = savedId)

        val preview = smartRulesRepository.previewRule(savedRule, rootOverride = root)
        assertEquals(1, preview.matchedFiles.size)
        assertEquals(targetFile.absolutePath, preview.matchedFiles.first().path)
        assertTrue(freshFile.exists())
        assertTrue(protectedFile.exists())

        val outcome = smartRulesRepository.executeRule(savedRule, rootOverride = root)
        assertEquals(1, outcome.movedOrDeletedCount)
        assertFalse(targetFile.exists())
        assertTrue(freshFile.exists())
        assertTrue(protectedFile.exists())

        val history = db.cleanupHistoryDao().recent(10)
        assertEquals(1, history.size)
        assertEquals("SMART_RULE", history.first().toolSource)
        assertEquals(1, db.recycleBinDao().all().size)
        assertEquals(1, smartRulesRepository.enabledAutoCleanRules().size)
        assertEquals(savedId, db.smartRuleDao().byId(savedId)?.id)
        assertEquals(1, settingsRepository.flow.first().protectedFolders.size)
    }

    @Test
    fun enumerateDeltaSkipsUnchangedFolderWhenStampMatches() = runBlocking {
        val scanRoot = tempFolder.newFolder("delta_scan_root")
        val subDir = File(scanRoot, "Music").apply { mkdirs() }
        val track = File(subDir, "song.mp3").apply { writeBytes(ByteArray(1024) { 2 }) }

        val scanner = FileScanner(context)
        val settings = AppSettings(minFileSizeKb = 0)
        val firstPass = scanner.enumerateDelta(
            settings = settings,
            cachedStamps = emptyMap(),
            cachedFilesByFolder = emptyMap(),
            scanId = 1L,
            rootOverride = scanRoot.absolutePath
        ) { _, _ -> }

        assertEquals(0, firstPass.skippedUnchangedFolders)
        assertEquals(1, firstPass.stubs.size)
        assertEquals(track.absolutePath, firstPass.stubs.first().path)

        val cachedStamps = firstPass.stamps.associateBy { it.folderPath }
        val cachedFilesByFolder = mapOf(
            subDir.absolutePath to listOf(
                ScannedFileEntity(
                    path = track.absolutePath,
                    name = track.name,
                    sizeBytes = track.length(),
                    modifiedMs = track.lastModified(),
                    category = "AUDIO",
                    mime = "audio/mpeg",
                    extension = "mp3",
                    durationMs = 120_000L,
                    bitrateKbps = 320,
                    sampleRateHz = 44100,
                    title = "Song",
                    artist = "Artist",
                    album = "Album",
                    width = null,
                    height = null,
                    quickHash = "qh",
                    fullHash = "fh",
                    pHash = null,
                    docSimHash = null,
                    uri = null,
                    lastSeenScanId = 1L
                )
            ),
            scanRoot.absolutePath to emptyList()
        )

        val secondPass = scanner.enumerateDelta(
            settings = settings,
            cachedStamps = cachedStamps,
            cachedFilesByFolder = cachedFilesByFolder,
            scanId = 2L,
            rootOverride = scanRoot.absolutePath
        ) { _, _ -> }

        assertEquals(2, secondPass.skippedUnchangedFolders)
        assertEquals(1, secondPass.stubs.size)
        assertEquals(track.absolutePath, secondPass.stubs.first().path)
    }
}
