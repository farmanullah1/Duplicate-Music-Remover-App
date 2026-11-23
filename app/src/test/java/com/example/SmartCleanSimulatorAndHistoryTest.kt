package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.junk.JunkScanner
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.scan.FileScanner
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.SmartCleanUseCase
import com.example.domain.usecase.SmartPlan
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SmartCleanSimulatorAndHistoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var trashUseCase: TrashUseCase
    private lateinit var historyRepo: CleanupHistoryRepository
    private lateinit var smartCleanUseCase: SmartCleanUseCase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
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
        historyRepo = CleanupHistoryRepository(
            dao = db.cleanupHistoryDao(),
            trashUseCase = trashUseCase,
            ioDispatcher = Dispatchers.Unconfined
        )
        smartCleanUseCase = SmartCleanUseCase(
            duplicateDao = db.duplicateDao(),
            scannedFileDao = db.scannedFileDao(),
            junkScanner = JunkScanner(context, FileScanner(context), Dispatchers.Unconfined),
            trashUseCase = trashUseCase,
            settingsRepository = SettingsRepository(context),
            cleanupHistoryRepository = historyRepo
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun simulateDoesZeroDiskMutationsWhileBreakingDownRecoverableAndPermanentBytes() = runBlocking {
        val dupFile = tempFolder.newFile("dup_track.mp3").apply { writeBytes(ByteArray(2048) { 7 }) }
        val junkFile = tempFolder.newFile("stale.tmp").apply { writeBytes(ByteArray(512) { 3 }) }

        val plan = SmartPlan(
            exactDuplicateFiles = listOf(
                MediaFile(
                    path = dupFile.absolutePath,
                    name = dupFile.name,
                    sizeBytes = dupFile.length(),
                    modifiedMs = dupFile.lastModified(),
                    category = MediaCategory.AUDIO,
                    mime = "audio/mpeg",
                    extension = "mp3"
                )
            ),
            junk = listOf(
                JunkCategoryResult(
                    kind = JunkKind.TEMP_LOG,
                    items = listOf(
                        JunkItem(
                            path = junkFile.absolutePath,
                            sizeBytes = junkFile.length(),
                            modifiedMs = junkFile.lastModified(),
                            kind = JunkKind.TEMP_LOG,
                            isDir = false
                        )
                    ),
                    totalBytes = junkFile.length(),
                    preselected = true
                )
            ),
            totalBytes = dupFile.length() + junkFile.length(),
            skippedProtectedCount = 2
        )

        val report = smartCleanUseCase.simulate(plan, setOf(dupFile.absolutePath, junkFile.absolutePath))

        assertEquals(2, report.totalItems)
        assertEquals(2048L, report.recoverableBytes)
        assertEquals(512L, report.permanentJunkBytes)
        assertEquals(2560L, report.totalBytesToReclaim)
        assertEquals(2, report.skippedProtectedCount)
        assertEquals(2, report.buckets.size)
        // Dry-run must NEVER delete or move files!
        assertTrue(dupFile.exists())
        assertTrue(junkFile.exists())
        assertTrue(db.cleanupHistoryDao().recent().isEmpty())
    }

    @Test
    fun executeLogsHistoryRunAndRollbackRestoresFilesFromTrash() = runBlocking {
        val dupFile = tempFolder.newFile("photo_copy.jpg").apply {
            writeBytes(ByteArray(1536) { idx -> (idx % 127).toByte() })
        }
        val origBytes = dupFile.readBytes()

        val plan = SmartPlan(
            exactDuplicateFiles = listOf(
                MediaFile(
                    path = dupFile.absolutePath,
                    name = dupFile.name,
                    sizeBytes = dupFile.length(),
                    modifiedMs = dupFile.lastModified(),
                    category = MediaCategory.IMAGE,
                    mime = "image/jpeg",
                    extension = "jpg"
                )
            ),
            junk = emptyList(),
            totalBytes = dupFile.length()
        )

        val res = smartCleanUseCase.execute(plan, setOf(dupFile.absolutePath))
        assertEquals(1, res.succeeded.size)
        assertFalse(dupFile.exists())

        val entries = historyRepo.historyFlow.first()
        assertEquals(1, entries.size)
        val entry = entries.first()
        assertEquals("SMART_CLEAN", entry.toolSource)
        assertFalse(entry.rolledBack)
        assertEquals(1536L, historyRepo.netFreedFlow.first())

        val rollback = historyRepo.rollbackRun(entry.id)
        assertEquals(1, rollback.restoredCount)
        assertTrue(File(dupFile.absolutePath).exists())
        assertEquals(origBytes.size, File(dupFile.absolutePath).readBytes().size)

        val updated = db.cleanupHistoryDao().byId(entry.id)!!
        assertTrue(updated.rolledBack)
        assertEquals(0L, historyRepo.netFreedFlow.first())
    }
}
