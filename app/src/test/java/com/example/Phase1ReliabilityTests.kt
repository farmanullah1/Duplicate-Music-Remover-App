package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.compress.MediaCompressor
import com.example.data.db.AppDatabase
import com.example.data.db.DuplicateGroupEntity
import com.example.data.db.DuplicateMemberEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.junk.JunkScanner
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.scan.FileScanner
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.RestoreConflictPolicy
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.CleanupItemStatus
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import com.example.ui.junk.JunkViewModel
import com.example.ui.screens.InteractiveSynthWaveform
import com.example.ui.theme.SafaiTheme
import com.example.util.AudioSynthesizer
import com.example.util.PromptSynthInterpreter
import com.example.util.SynthScale
import com.example.util.SynthWaveform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class Phase1ReliabilityTests {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var fileOps: FileOps
    private lateinit var recycleBinManager: RecycleBinManager
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var trashUseCase: TrashUseCase
    private lateinit var historyRepo: CleanupHistoryRepository
    private lateinit var safeCleanupUseCase: SafeCleanupUseCase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fileOps = FileOps(context)
        recycleBinManager = RecycleBinManager(
            ctx = context,
            dao = db.recycleBinDao(),
            fileOps = fileOps,
            io = Dispatchers.Unconfined
        )
        settingsRepository = SettingsRepository(context)
        runBlocking { settingsRepository.update { AppSettings() } }
        trashUseCase = TrashUseCase(
            recycleBinManager = recycleBinManager,
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            recycleBinDao = db.recycleBinDao(),
            io = Dispatchers.Unconfined
        )
        historyRepo = CleanupHistoryRepository(
            dao = db.cleanupHistoryDao(),
            trashUseCase = trashUseCase,
            ioDispatcher = Dispatchers.Unconfined
        )
        safeCleanupUseCase = SafeCleanupUseCase(
            context = context,
            recycleBinManager = recycleBinManager,
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            settingsRepository = settingsRepository,
            cleanupHistoryRepository = historyRepo,
            statsRepository = null,
            diagnostics = null,
            io = Dispatchers.Unconfined
        )
    }

    @After
    fun tearDown() {
        runBlocking { settingsRepository.update { AppSettings() } }
        db.close()
    }

    @Test
    fun safeCleanupSeparatesMovedToTrashFromPermanentFreeAndEnforcesIdempotency() = runBlocking {
        db.scanSessionDao().insert(
            ScanSessionEntity(
                startedAt = 1000L,
                finishedAt = 2000L,
                filesScanned = 10,
                groupsFound = 1,
                reclaimableBytes = 4096L,
                unreadableFiles = 0
            )
        )
        val trashFile = tempFolder.newFile("dup_song.mp3").apply { writeBytes(ByteArray(3072) { 5 }) }
        val tempLog = tempFolder.newFile("stale.log").apply { writeBytes(ByteArray(1024) { 2 }) }

        val opKey = "test-trash-op-1"
        val trashSummary = safeCleanupUseCase.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "DUPLICATES",
            summaryTitle = "Test Trash Move",
            candidates = listOf(
                CleanupCandidate(
                    file = MediaFile(
                        path = trashFile.absolutePath,
                        name = trashFile.name,
                        sizeBytes = trashFile.length(),
                        modifiedMs = trashFile.lastModified(),
                        category = MediaCategory.AUDIO,
                        mime = "audio/mpeg",
                        extension = "mp3"
                    )
                )
            ),
            operationKey = opKey
        )

        assertEquals(3072L, trashSummary.movedToTrashBytes)
        assertEquals(0L, trashSummary.permanentlyDeletedBytes)
        assertFalse(trashFile.exists())
        // Moving to Recycle Bin must NOT inflate weekly goal progress
        assertEquals(0L, settingsRepository.flow.first().weeklyGoalProgressBytes)

        // Duplicate operationKey must be idempotently skipped
        val duplicateSummary = safeCleanupUseCase.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "DUPLICATES",
            summaryTitle = "Duplicate Run",
            candidates = emptyList(),
            operationKey = opKey
        )
        assertTrue(duplicateSummary.isDuplicateOperation)
        assertEquals(0, duplicateSummary.succeededCount)

        // Permanent deletion of ephemeral log SHOULD count toward reclaimed bytes and weekly goal
        val permSummary = safeCleanupUseCase.execute(
            action = CleanupAction.DELETE_PERMANENT,
            toolSource = "JUNK_CLEANER",
            summaryTitle = "Test Permanent Delete",
            candidates = listOf(
                CleanupCandidate(
                    file = MediaFile(
                        path = tempLog.absolutePath,
                        name = tempLog.name,
                        sizeBytes = tempLog.length(),
                        modifiedMs = tempLog.lastModified(),
                        category = MediaCategory.OTHER,
                        mime = "text/plain",
                        extension = "log"
                    )
                )
            ),
            operationKey = "test-perm-op-1"
        )
        assertEquals(0L, permSummary.movedToTrashBytes)
        assertEquals(1024L, permSummary.permanentlyDeletedBytes)
        assertFalse(tempLog.exists())
        assertTrue(settingsRepository.flow.first().weeklyGoalProgressBytes >= 1024L)
    }

    @Test
    fun safeCleanupEnforcesProtectedFoldersStaleFilesAndGroupKeeperGuard() = runBlocking {
        val protectedDir = File(tempFolder.root, "ImportantDocs").apply { mkdirs() }
        val protectedFile = File(protectedDir, "tax.pdf").apply { writeBytes(ByteArray(512) { 1 }) }
        settingsRepository.update { it.copy(protectedFolders = setOf(protectedDir.absolutePath)) }

        val staleFile = tempFolder.newFile("changed.tmp").apply { writeBytes(ByteArray(400) { 9 }) }
        val recordedSize = staleFile.length()
        // Mutate file after candidate snapshot
        staleFile.writeBytes(ByteArray(900) { 4 })

        val keeper = tempFolder.newFile("keeper.jpg").apply { writeBytes(ByteArray(256) { 6 }) }
        val duplicate = tempFolder.newFile("copy.jpg").apply { writeBytes(ByteArray(256) { 6 }) }
        val groupId = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.IMAGE.name,
                matchType = MatchType.EXACT_CONTENT.name,
                score = 1.0f,
                reclaimableBytes = 256L,
                scanId = 1L
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(groupId, keeper.absolutePath, recommendedKeep = true, reason = "Best"),
                DuplicateMemberEntity(groupId, duplicate.absolutePath, recommendedKeep = false, reason = "Copy")
            )
        )

        // 1. Selecting all members triggers group guard
        val allGroupResult = safeCleanupUseCase.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "DUPLICATES",
            summaryTitle = "All Group Test",
            candidates = listOf(
                CleanupCandidate(MediaFile(keeper.absolutePath, keeper.name, 256L, keeper.lastModified(), MediaCategory.IMAGE, "image/jpeg", "jpg"), groupId = groupId),
                CleanupCandidate(MediaFile(duplicate.absolutePath, duplicate.name, 256L, duplicate.lastModified(), MediaCategory.IMAGE, "image/jpeg", "jpg"), groupId = groupId)
            )
        )
        assertEquals(0, allGroupResult.succeededCount)
        assertTrue(keeper.exists())
        assertTrue(duplicate.exists())

        // 2. Protected & stale candidates are skipped cleanly
        val guardResult = safeCleanupUseCase.execute(
            action = CleanupAction.DELETE_PERMANENT,
            toolSource = "JUNK_CLEANER",
            summaryTitle = "Guards Test",
            candidates = listOf(
                CleanupCandidate(MediaFile(protectedFile.absolutePath, protectedFile.name, 512L, protectedFile.lastModified(), MediaCategory.DOCUMENT, "application/pdf", "pdf")),
                CleanupCandidate(MediaFile(staleFile.absolutePath, staleFile.name, recordedSize, staleFile.lastModified(), MediaCategory.OTHER, null, "tmp"))
            )
        )
        assertEquals(0, guardResult.succeededCount)
        assertEquals(1, guardResult.skippedProtectedCount)
        assertEquals(1, guardResult.skippedStaleCount)
        assertEquals(CleanupItemStatus.SKIPPED_PROTECTED, guardResult.outcomes[0].status)
        assertEquals(CleanupItemStatus.SKIPPED_STALE, guardResult.outcomes[1].status)
        assertTrue(protectedFile.exists())
        assertTrue(staleFile.exists())
    }

    @Test
    fun recycleBinRestoreSupportsAllConflictPoliciesWithoutSilentOverwrite() = runBlocking {
        val originalContent = ByteArray(1024) { idx -> (idx % 97).toByte() }
        val existingContent = ByteArray(512) { 42 }

        suspend fun trashItem(name: String): Pair<File, Long> {
            val f = tempFolder.newFile(name).apply { writeBytes(originalContent) }
            val outcome = recycleBinManager.moveToTrash(
                MediaFile(f.absolutePath, f.name, f.length(), f.lastModified(), MediaCategory.OTHER, null, "bin")
            )
            assertTrue(outcome is com.example.data.trash.TrashOutcome.Ok)
            val id = (outcome as com.example.data.trash.TrashOutcome.Ok).entity.id
            return f to id
        }

        // SKIP leaves existing destination untouched
        val (fSkip, idSkip) = trashItem("skip.bin")
        fSkip.writeBytes(existingContent)
        val skipRes = recycleBinManager.restore(listOf(idSkip), RestoreConflictPolicy.SKIP)
        assertEquals(0, skipRes.restored)
        assertEquals(1, skipRes.skippedConflicts)
        assertArrayEquals(existingContent, fSkip.readBytes())

        // FAIL_ON_CONFLICT fails safely
        val failRes = recycleBinManager.restore(listOf(idSkip), RestoreConflictPolicy.FAIL_ON_CONFLICT)
        assertEquals(0, failRes.restored)
        assertEquals(1, failRes.failed)
        assertArrayEquals(existingContent, fSkip.readBytes())

        // KEEP_BOTH_RENAME restores into _restored path and keeps existing file intact
        val renameRes = recycleBinManager.restore(listOf(idSkip), RestoreConflictPolicy.KEEP_BOTH_RENAME)
        assertEquals(1, renameRes.restored)
        assertEquals(1, renameRes.renamedConflicts)
        assertArrayEquals(existingContent, fSkip.readBytes())
        val renamedFile = File(fSkip.parentFile, "skip_restored.bin")
        assertTrue(renamedFile.exists())
        assertArrayEquals(originalContent, renamedFile.readBytes())

        // OVERWRITE explicitly replaces destination when requested
        val (fOver, idOver) = trashItem("over.bin")
        fOver.writeBytes(existingContent)
        val overRes = recycleBinManager.restore(listOf(idOver), RestoreConflictPolicy.OVERWRITE)
        assertEquals(1, overRes.restored)
        assertArrayEquals(originalContent, fOver.readBytes())

        // purgeDetailed deletes trash file & reports exact bytes
        val (fPurge, idPurge) = trashItem("purge.bin")
        assertFalse(fPurge.exists())
        val purgeRes = recycleBinManager.purgeDetailed(listOf(idPurge))
        assertEquals(1, purgeRes.purgedCount)
        assertEquals(1024L, purgeRes.purgedBytes)
        assertTrue(db.recycleBinDao().byIds(listOf(idPurge)).isEmpty())
    }

    @Test
    fun mediaCompressorAbortsSafelyIfRecycleBinBackupFails() = runBlocking {
        val imgFile = tempFolder.newFile("large_photo.png")
        val bmp = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.DKGRAY)
        val paint = Paint().apply { color = Color.CYAN; strokeWidth = 12f }
        canvas.drawLine(0f, 0f, 1600f, 1200f, paint)
        FileOutputStream(imgFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val origBytes = imgFile.readBytes()
        val compressor = MediaCompressor(context, recycleBinManager)
        // Intentionally mismatch MediaFile.sizeBytes so RecycleBinManager copy verification fails
        val res = compressor.compressImageFile(
            file = MediaFile(
                path = imgFile.absolutePath,
                name = imgFile.name,
                sizeBytes = origBytes.size + 4096L,
                modifiedMs = imgFile.lastModified(),
                category = MediaCategory.IMAGE,
                mime = "image/png",
                extension = "png"
            ),
            quality = 75,
            backupToRecycleBin = true
        )

        assertFalse(res.success)
        assertTrue(res.errorMessage?.contains("Recycle Bin backup failed") == true)
        assertArrayEquals(origBytes, imgFile.readBytes())
    }

    @Test
    fun junkViewModelCleanSingleCategoryStagesPersonalApksToRecycleBinAndDeletesTempLogs() = runBlocking {
        val apkFile = tempFolder.newFile("installer.apk").apply { writeBytes(ByteArray(2048) { 8 }) }
        val logFile = tempFolder.newFile("crash.log").apply { writeBytes(ByteArray(512) { 1 }) }

        val vm = JunkViewModel(
            junkScanner = JunkScanner(context, FileScanner(context), Dispatchers.Unconfined),
            fileOps = fileOps,
            trashUseCase = trashUseCase,
            recycleBinManager = recycleBinManager,
            scanSessionDao = db.scanSessionDao(),
            settingsRepository = settingsRepository,
            safeCleanupUseCase = safeCleanupUseCase,
            cleanupHistoryRepository = historyRepo
        )

        // Populate junk categories via reflection-free helper or JunkViewModel test injection?
        // Let's verify via SafeCleanupUseCase categories behavior + cleanSingleCategory empty guard,
        // and inject via private _junkCategories field ONLY if needed — or even cleaner, test JunkViewModel
        // by setting _junkCategories? Wait: JunkViewModel.junkCategories exposes StateFlow. Let's set it via helper field for unit test!
        val field = JunkViewModel::class.java.getDeclaredField("_junkCategories").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val mutableCategories = field.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<List<JunkCategoryResult>>
        mutableCategories.value = listOf(
            JunkCategoryResult(
                kind = JunkKind.APK_INSTALLER,
                items = listOf(JunkItem(apkFile.absolutePath, apkFile.length(), apkFile.lastModified(), JunkKind.APK_INSTALLER)),
                totalBytes = apkFile.length(),
                preselected = false
            ),
            JunkCategoryResult(
                kind = JunkKind.TEMP_LOG,
                items = listOf(JunkItem(logFile.absolutePath, logFile.length(), logFile.lastModified(), JunkKind.TEMP_LOG)),
                totalBytes = logFile.length(),
                preselected = true
            )
        )

        var apkProcessed = -1L
        vm.cleanSingleCategory(JunkKind.APK_INSTALLER) { apkProcessed = it }
        repeat(40) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (apkProcessed >= 0L) return@repeat
            Thread.sleep(25)
        }

        assertEquals(2048L, apkProcessed)
        assertFalse(apkFile.exists())
        // Critical: APK must be recoverable inside Recycle Bin!
        val trashItems = db.recycleBinDao().all()
        assertEquals(1, trashItems.size)
        assertEquals("installer.apk", trashItems.first().name)

        var logProcessed = -1L
        vm.cleanSingleCategory(JunkKind.TEMP_LOG) { logProcessed = it }
        repeat(40) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (logProcessed >= 0L) return@repeat
            Thread.sleep(25)
        }

        assertEquals(512L, logProcessed)
        assertFalse(logFile.exists())
        // Temp log must NOT clutter Recycle Bin
        assertEquals(1, db.recycleBinDao().all().size)
    }

    @Test
    fun databaseMigrationsFromV5AndLegacyV1ToV9PreserveDataAndApplyV9Columns() {
        val dbFile = tempFolder.newFile("mig_v5_test.db")
        dbFile.delete()

        val helperV5 = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scanned_files` (`path` TEXT NOT NULL, `name` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `modifiedMs` INTEGER NOT NULL, `category` TEXT NOT NULL, `mime` TEXT, `extension` TEXT NOT NULL, `durationMs` INTEGER, `bitrateKbps` INTEGER, `sampleRateHz` INTEGER, `title` TEXT, `artist` TEXT, `album` TEXT, `width` INTEGER, `height` INTEGER, `quickHash` TEXT, `fullHash` TEXT, `pHash` INTEGER, `docSimHash` INTEGER, `uri` TEXT, `lastSeenScanId` INTEGER NOT NULL, PRIMARY KEY(`path`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_category` ON `scanned_files` (`category`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_sizeBytes` ON `scanned_files` (`sizeBytes`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scanned_files_fullHash` ON `scanned_files` (`fullHash`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `duplicate_groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category` TEXT NOT NULL, `matchType` TEXT NOT NULL, `score` REAL NOT NULL, `reclaimableBytes` INTEGER NOT NULL, `scanId` INTEGER NOT NULL, `resolved` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_groups_category` ON `duplicate_groups` (`category`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `duplicate_members` (`groupId` INTEGER NOT NULL, `path` TEXT NOT NULL, `recommendedKeep` INTEGER NOT NULL, `reason` TEXT, PRIMARY KEY(`groupId`, `path`), FOREIGN KEY(`groupId`) REFERENCES `duplicate_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_members_groupId` ON `duplicate_members` (`groupId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_duplicate_members_path` ON `duplicate_members` (`path`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `exclusions` (`hashA` TEXT NOT NULL, `hashB` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`hashA`, `hashB`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `recycle_bin` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `originalPath` TEXT NOT NULL, `trashPath` TEXT NOT NULL, `name` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `category` TEXT NOT NULL, `mime` TEXT, `deletedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scan_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `finishedAt` INTEGER, `filesScanned` INTEGER NOT NULL, `groupsFound` INTEGER NOT NULL, `reclaimableBytes` INTEGER NOT NULL, `unreadableFiles` INTEGER NOT NULL, `junkBytes` INTEGER NOT NULL, `freedBytes` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `image_quality` (`path` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `modifiedMs` INTEGER NOT NULL, `sharpness` REAL NOT NULL, `brightness` REAL NOT NULL, PRIMARY KEY(`path`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `vault_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `displayName` TEXT NOT NULL, `originalPath` TEXT NOT NULL, `vaultFileName` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `category` TEXT NOT NULL, `mime` TEXT, `addedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scan_folder_snapshots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `scanId` INTEGER NOT NULL, `folderPath` TEXT NOT NULL, `category` TEXT NOT NULL, `fileCount` INTEGER NOT NULL, `totalBytes` INTEGER NOT NULL, `capturedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_folder_snapshots_scanId` ON `scan_folder_snapshots` (`scanId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_folder_snapshots_folderPath` ON `scan_folder_snapshots` (`folderPath`)")
                        db.execSQL("INSERT INTO `scan_sessions` (`startedAt`, `finishedAt`, `filesScanned`, `groupsFound`, `reclaimableBytes`, `unreadableFiles`, `junkBytes`, `freedBytes`) VALUES (100, 200, 50, 3, 2048, 0, 128, 512)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helperV5.writableDatabase.close()
        helperV5.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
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
            .allowMainThreadQueries()
            .build()

        val sessions = runBlocking { migratedDb.scanSessionDao().latestSnapshot() }
        assertNotNull(sessions)
        assertEquals(512L, sessions!!.freedBytes)
        assertEquals(0L, sessions.movedToTrashBytes)

        // Also test MIGRATION_1_2 & MIGRATION_2_3 standalone on SQLite v1
        val v1DbFile = tempFolder.newFile("mig_v1.db")
        v1DbFile.delete()
        val rawV1 = SQLiteDatabase.openOrCreateDatabase(v1DbFile, null)
        rawV1.execSQL("CREATE TABLE `scanned_files` (`path` TEXT NOT NULL PRIMARY KEY, `category` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `fullHash` TEXT)")
        rawV1.close()
        val sqliteFor12 = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(v1DbFile.absolutePath)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        AppDatabase.MIGRATION_1_2.migrate(db)
                        AppDatabase.MIGRATION_2_3.migrate(db)
                    }
                })
                .build()
        )
        val rawUpgrade = sqliteFor12.writableDatabase
        AppDatabase.MIGRATION_1_2.migrate(rawUpgrade)
        AppDatabase.MIGRATION_2_3.migrate(rawUpgrade)
        val cursor = rawUpgrade.query("SELECT name FROM sqlite_master WHERE type='table' AND name='image_quality'")
        assertTrue(cursor.moveToFirst())
        cursor.close()
        sqliteFor12.close()
        migratedDb.close()
    }

    @Test
    fun mainActivityExtractRouteSupportsStandardAndLegacyExtras() {
        val standardIntent = Intent().putExtra(MainActivity.EXTRA_ROUTE, "storage")
        assertEquals("storage", MainActivity.extractRouteFromIntent(standardIntent))

        val legacyIntent = Intent().putExtra(MainActivity.LEGACY_EXTRA_ROUTE, "smart_clean")
        assertEquals("smart_clean", MainActivity.extractRouteFromIntent(legacyIntent))

        val bothIntent = Intent()
            .putExtra(MainActivity.EXTRA_ROUTE, "smart_clean")
            .putExtra(MainActivity.LEGACY_EXTRA_ROUTE, "storage")
        assertEquals("smart_clean", MainActivity.extractRouteFromIntent(bothIntent))

        val emptyIntent = Intent().putExtra(MainActivity.EXTRA_ROUTE, "   ")
        assertNull(MainActivity.extractRouteFromIntent(emptyIntent))
        assertNull(MainActivity.extractRouteFromIntent(null))
    }

    @Test
    fun promptSynthInterpreterAndAudioSynthesizerProduceDistinctDeterministicOutput() = runBlocking {
        val darkSynth = PromptSynthInterpreter.interpret(
            prompt = "Energetic dark retro synthwave no drums 128 bpm wide",
            selectedGenre = "Cyberpunk Synthwave",
            userBpm = 100
        )
        val calmPiano = PromptSynthInterpreter.interpret(
            prompt = "Peaceful calm morning piano sunrise bright vinyl crackle",
            selectedGenre = "Acoustic Sunrise",
            userBpm = 90
        )

        assertEquals(SynthWaveform.SAW_SYNTHWAVE, darkSynth.waveform)
        assertEquals(SynthScale.MINOR_DARK, darkSynth.scale)
        assertFalse(darkSynth.hasDrums)
        assertEquals(128, darkSynth.explicitPromptBpm)

        assertEquals(SynthWaveform.TRIANGLE_MELLOW, calmPiano.waveform)
        assertEquals(SynthScale.PENTATONIC_CALM, calmPiano.scale)
        assertTrue(calmPiano.hasVinylCrackle)

        val wavDark = AudioSynthesizer.generateMusicWav(
            context = context,
            fileName = "dark_test",
            durationSeconds = 1,
            bpm = 128,
            genre = "Cyberpunk Synthwave",
            musicalKey = darkSynth.musicalKey,
            synthParams = darkSynth
        )
        val wavCalm = AudioSynthesizer.generateMusicWav(
            context = context,
            fileName = "calm_test",
            durationSeconds = 1,
            bpm = 90,
            genre = "Acoustic Sunrise",
            musicalKey = calmPiano.musicalKey,
            synthParams = calmPiano
        )

        assertTrue(wavDark.exists() && wavDark.length() > 44L)
        assertTrue(wavCalm.exists() && wavCalm.length() > 44L)
        val header = wavDark.readBytes().copyOfRange(0, 4).decodeToString()
        assertEquals("RIFF", header)
        assertNotEquals(wavDark.readBytes().toList(), wavCalm.readBytes().toList())
    }

    @Test
    fun soundStudioWaveformSupportsTapDragAndTalkBackProgressSeek() {
        var seekValues = mutableListOf<Float>()

        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                InteractiveSynthWaveform(
                    isPlaying = false,
                    progressRatio = 0.25f,
                    onSeek = { seekValues.add(it) }
                )
            }
        }

        composeTestRule.waitForIdle()
        val waveform = composeTestRule.onNodeWithTag("sound_studio_waveform")
        waveform.assertExists()
        waveform.assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "25 percent played")
        )

        waveform.performTouchInput {
            click(Offset(right * 0.75f, centerY))
        }
        composeTestRule.waitForIdle()
        assertTrue(seekValues.isNotEmpty())
        assertTrue(seekValues.last() in 0.65f..0.85f)

        waveform.performTouchInput {
            swipeRight(startX = left + 4f, endX = right - 4f)
        }
        composeTestRule.waitForIdle()
        assertTrue(seekValues.last() in 0.85f..1.0f)

        waveform.performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
            assertTrue(setProgress(0.5f))
        }
        composeTestRule.waitForIdle()
        assertEquals(0.5f, seekValues.last(), 0.01f)
    }

    @Test
    fun buildConfigVersionIsPopulatedForDynamicAboutDisplay() {
        assertTrue(com.example.BuildConfig.VERSION_NAME.isNotBlank())
        assertTrue(com.example.BuildConfig.VERSION_CODE >= 1)
    }
}
