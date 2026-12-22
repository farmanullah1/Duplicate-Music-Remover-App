package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.example.data.db.AppDatabase
import com.example.data.db.DuplicateGroupEntity
import com.example.data.db.DuplicateMemberEntity
import com.example.data.db.ScannedFileEntity
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultRepository
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.usecase.TrashUseCase
import com.example.service.DigestActionReceiver
import com.example.service.StorageDigestPolicy
import com.example.ui.audit.AuditFilter
import com.example.ui.audit.PhotoAuditViewModel
import com.example.ui.audit.computeGridDragRangePaths
import com.example.ui.duplicates.DuplicatesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave3And4UpgradeRegressionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var fileOps: FileOps
    private lateinit var trashUseCase: TrashUseCase
    private val mainDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepository = SettingsRepository(context)
        fileOps = FileOps(context)
        val recycleBin = RecycleBinManager(context, db.recycleBinDao(), fileOps, Dispatchers.IO)
        trashUseCase = TrashUseCase(
            recycleBinManager = recycleBin,
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            recycleBinDao = db.recycleBinDao(),
            io = Dispatchers.IO,
            settingsRepository = settingsRepository
        )
    }

    @After
    fun tearDown() {
        db.close()
        fileOps.trashDir.listFiles()?.forEach { it.deleteRecursively() }
        Dispatchers.resetMain()
    }

    @Test
    fun duplicatesViewModel_selectShortestPath_respectsProtectedFolders_andUndoRestoresSelection() = runBlocking {
        val shortDir = tempFolder.newFolder("A")
        val deepDir = tempFolder.newFolder("Deep", "Nested", "Protected")
        val shortFile = File(shortDir, "song.mp3").apply { writeBytes(ByteArray(128) { 1 }) }
        val deepFile = File(deepDir, "song_copy.mp3").apply { writeBytes(ByteArray(128) { 1 }) }

        val now = System.currentTimeMillis()
        db.scannedFileDao().upsertAll(
            listOf(
                scannedEntity(shortFile, MediaCategory.AUDIO, now - 10_000L),
                scannedEntity(deepFile, MediaCategory.AUDIO, now)
            )
        )
        val groupId = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.AUDIO.name,
                matchType = MatchType.EXACT_CONTENT.name,
                score = 1.0f,
                reclaimableBytes = 128L,
                scanId = 1L
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(groupId, shortFile.path, true, "keep"),
                DuplicateMemberEntity(groupId, deepFile.path, false, "dup")
            )
        )

        val fileRepo = FileRepository(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            exclusionDao = db.exclusionDao(),
            ioDispatcher = Dispatchers.IO,
            defaultDispatcher = Dispatchers.Default
        )
        val vm = DuplicatesViewModel(fileRepo, trashUseCase, settingsRepository)
        withTimeout(5_000L) { vm.uiState.first { it.allGroups.size == 1 } }

        val updatedCount = vm.selectShortestPath()
        assertEquals(1, updatedCount)
        val afterShortest = withTimeout(5_000L) {
            vm.uiState.first { it.fileKeepOverrides.containsKey(shortFile.path) }
        }
        assertEquals(true, afterShortest.fileKeepOverrides[shortFile.path])
        assertEquals(false, afterShortest.fileKeepOverrides[deepFile.path])

        // Invert selection, verify undo restores previous shortest-path selection
        vm.invertSelection()
        val afterInvert = withTimeout(5_000L) {
            vm.uiState.first { it.fileKeepOverrides[shortFile.path] == false }
        }
        assertEquals(true, afterInvert.fileKeepOverrides[deepFile.path])

        assertTrue(vm.undoLastSelection())
        val afterUndo = withTimeout(5_000L) {
            vm.uiState.first { it.fileKeepOverrides[shortFile.path] == true }
        }
        assertEquals(false, afterUndo.fileKeepOverrides[deepFile.path])

        // Keep-one guard prevents marking the sole keeper copy for removal
        val group = afterUndo.filteredGroups.single()
        assertFalse(vm.toggleFileKeep(group, shortFile.path))
    }

    @Test
    fun photoAuditViewModel_stageCandidates_stagesOnlySelectedAndSupportsUndo() = runBlocking {
        val dir = tempFolder.newFolder("Photos")
        val p1 = File(dir, "Screenshot_1.png").apply { writeBytes(ByteArray(256) { 2 }) }
        val p2 = File(dir, "Screenshot_2.png").apply { writeBytes(ByteArray(256) { 3 }) }
        val p3 = File(dir, "Screenshot_3.png").apply { writeBytes(ByteArray(256) { 4 }) }
        val oldMs = System.currentTimeMillis() - (60L * 86_400_000L)

        db.scannedFileDao().upsertAll(
            listOf(
                scannedEntity(p1, MediaCategory.IMAGE, oldMs),
                scannedEntity(p2, MediaCategory.IMAGE, oldMs),
                scannedEntity(p3, MediaCategory.IMAGE, oldMs)
            )
        )

        val statsRepo = StatsRepository(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            recycleBinDao = db.recycleBinDao(),
            scanSessionDao = db.scanSessionDao(),
            ioDispatcher = Dispatchers.IO
        )
        val vaultRepo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = fileOps,
            cryptoManager = VaultCryptoManager(),
            io = Dispatchers.IO
        )
        val vm = PhotoAuditViewModel(
            scannedFileDao = db.scannedFileDao(),
            imageQualityDao = db.imageQualityDao(),
            settingsRepository = settingsRepository,
            trashUseCase = trashUseCase,
            vaultRepository = vaultRepo,
            statsRepository = statsRepo,
            appContext = context
        )

        vm.setFilter(AuditFilter.ALL_PHOTOS)
        withTimeout(5_000L) { vm.deck.first { it.size == 3 } }

        var stagedCount = 0
        vm.stageCandidates(setOf(p1.path, p3.path)) { stagedCount = it }
        assertEquals(2, stagedCount)
        assertEquals(2, vm.stagedTrash.value.size)
        assertEquals(listOf(p2.path), vm.deck.value.map { it.file.path })
        assertTrue(withTimeout(5_000L) { vm.canUndo.first { it } })

        // Undo restores the most recently staged candidate back to deck
        vm.undoLast()
        assertEquals(1, vm.stagedTrash.value.size)
        assertEquals(2, vm.deck.value.size)
    }

    @Test
    fun storageDigestPolicy_cadenceSnoozeAndSafeActions_areValid() {
        val now = 200L * StorageDigestPolicy.WEEK_MS
        val settings = AppSettings(weeklyDigestEnabled = true, lastDigestWeekIndex = 0L)
        assertTrue(StorageDigestPolicy.shouldSendWeeklyDigest(settings, now))
        assertFalse(
            StorageDigestPolicy.shouldSendWeeklyDigest(
                settings.copy(lastDigestWeekIndex = StorageDigestPolicy.weekIndex(now)),
                now
            )
        )
        // Snooze 7d advances weekIndex by +1 so both current and next week stay quiet
        val snoozedWeek = StorageDigestPolicy.snoozedWeekIndex(now)
        val snoozedSettings = settings.copy(lastDigestWeekIndex = snoozedWeek)
        assertFalse(StorageDigestPolicy.shouldSendWeeklyDigest(snoozedSettings, now))
        assertFalse(
            StorageDigestPolicy.shouldSendWeeklyDigest(
                snoozedSettings,
                now + StorageDigestPolicy.WEEK_MS
            )
        )
        assertTrue(
            StorageDigestPolicy.shouldSendWeeklyDigest(
                snoozedSettings,
                now + (2L * StorageDigestPolicy.WEEK_MS)
            )
        )

        val monthlySettings = AppSettings(cleanupReminder = true, lastReminderMs = 0L)
        assertTrue(StorageDigestPolicy.shouldSendMonthlyReminder(monthlySettings, lastScanMs = 0L, nowMs = now))
        assertFalse(
            StorageDigestPolicy.shouldSendMonthlyReminder(
                monthlySettings.copy(lastReminderMs = now - 5L * 86_400_000L),
                lastScanMs = 0L,
                nowMs = now
            )
        )

        val weeklyNotif = StorageDigestPolicy.buildWeeklyDigestNotification(context, "Test weekly body")
        assertNotNull(weeklyNotif.actions)
        assertEquals(3, weeklyNotif.actions.size)
        assertEquals("Smart Clean", weeklyNotif.actions[0].title.toString())
        assertEquals("Photo Audit", weeklyNotif.actions[1].title.toString())
        assertEquals("Snooze 7d", weeklyNotif.actions[2].title.toString())

        val monthlyNotif = StorageDigestPolicy.buildMonthlyReminderNotification(context, "Test monthly body")
        assertEquals(3, monthlyNotif.actions.size)
    }

    @Test
    fun androidManifest_declaresDigestActionReceiverAsNotExported_withoutQueryAllPackages() {
        val manifest = File("src/main/AndroidManifest.xml").let {
            if (it.exists()) it else File("app/src/main/AndroidManifest.xml")
        }
        assertTrue("AndroidManifest.xml must exist", manifest.exists())
        val xml = manifest.readText()
        assertTrue(xml.contains("android:name=\".service.DigestActionReceiver\""))
        val receiverIdx = xml.indexOf(".service.DigestActionReceiver")
        val receiverBlock = xml.substring(receiverIdx, (receiverIdx + 120).coerceAtMost(xml.length))
        assertTrue("DigestActionReceiver must be android:exported=\"false\"", receiverBlock.contains("android:exported=\"false\""))
        assertFalse("QUERY_ALL_PACKAGES is strictly prohibited", xml.contains("QUERY_ALL_PACKAGES"))
        assertNotNull(DigestActionReceiver::class.java)
    }

    @Test
    fun wave3And4Strings_formatArgumentsResolveCleanly() {
        assertTrue(context.getString(R.string.dup_restored_snack, 3).contains("3"))
        assertTrue(context.getString(R.string.dup_preset_applied_shortest, 4).contains("4"))
        assertTrue(context.getString(R.string.dup_inline_compare_position, 2, 7).contains("2"))
        assertTrue(context.getString(R.string.compare_group_counter, 1, 5).contains("5"))
        assertTrue(context.getString(R.string.photo_audit_grid_select_all, 12).contains("12"))
        assertTrue(context.getString(R.string.photo_audit_grid_stage_btn, 4).contains("4"))
        assertTrue(context.getString(R.string.photo_audit_moved_snack, 2, "4 MB").contains("4 MB"))
        assertTrue(context.getString(R.string.digest_streak_active, 3, 5).contains("3"))
        assertTrue(context.getString(R.string.compare_clean_dialog_body, 2, "1 MB").contains("1 MB"))
        assertTrue(context.getString(R.string.dup_dialog_clean_group_body, 2, "1 MB", "a.mp3").contains("a.mp3"))
    }

    @Test
    fun computeGridDragRangePaths_handlesForwardBackwardEmptyAndOutOfBounds() {
        val paths = listOf("/a.jpg", "/b.jpg", "/c.jpg", "/d.jpg")
        assertEquals(setOf("/b.jpg", "/c.jpg", "/d.jpg"), computeGridDragRangePaths(paths, 1, 3))
        assertEquals(setOf("/a.jpg", "/b.jpg", "/c.jpg"), computeGridDragRangePaths(paths, 2, 0))
        assertEquals(setOf("/b.jpg"), computeGridDragRangePaths(paths, 1, 1))
        assertEquals(emptySet<String>(), computeGridDragRangePaths(emptyList(), 0, 0))
        assertEquals(emptySet<String>(), computeGridDragRangePaths(paths, -1, 2))
        assertEquals(emptySet<String>(), computeGridDragRangePaths(paths, 1, 9))
    }

    @Test
    fun wave5Strings_formatArgumentsResolveCleanly() {
        assertTrue(context.getString(R.string.dup_card_why_keep, "Largest").contains("Largest"))
        assertTrue(context.getString(R.string.dup_card_details_size, "2 MB", 2048L).contains("2048"))
        assertTrue(context.getString(R.string.dup_card_details_bitrate, 320).contains("320"))
        assertTrue(context.getString(R.string.compare_audio_track_label, "A", "320 kbps").contains("A"))
        assertTrue(context.getString(R.string.preview_modified_at, "Dec 22").contains("Dec 22"))
        assertTrue(context.getString(R.string.preview_shred_dialog_body, "secret.pdf", "4 KB", "Flash notice").contains("Flash notice"))
        assertTrue(context.getString(R.string.batch_tools_title, 5).contains("5"))
        assertTrue(context.getString(R.string.batch_tools_preview_header, 5).contains("5"))
        assertTrue(context.getString(R.string.batch_tools_preview_more, 3).contains("3"))
    }

    private fun scannedEntity(file: File, category: MediaCategory, modifiedMs: Long): ScannedFileEntity =
        ScannedFileEntity(
            path = file.path,
            name = file.name,
            extension = file.extension,
            category = category.name,
            sizeBytes = file.length(),
            modifiedMs = modifiedMs,
            mime = if (category == MediaCategory.IMAGE) "image/png" else "audio/mpeg",
            uri = null,
            durationMs = if (category == MediaCategory.AUDIO) 120_000L else null,
            bitrateKbps = if (category == MediaCategory.AUDIO) 320 else null,
            sampleRateHz = if (category == MediaCategory.AUDIO) 44100 else null,
            width = if (category == MediaCategory.IMAGE) 1080 else null,
            height = if (category == MediaCategory.IMAGE) 1920 else null,
            title = null,
            artist = null,
            album = null,
            quickHash = "q_${file.name}",
            fullHash = "f_${file.name}",
            pHash = null,
            lastSeenScanId = 1L
        )
}
