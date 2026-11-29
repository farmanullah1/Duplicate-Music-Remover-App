package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.CategoryTotal
import com.example.data.db.CleanupHistoryEntity
import com.example.data.report.StorageReportExporter
import com.example.data.report.StorageReportSnapshot
import com.example.data.repository.StatsRepository
import com.example.data.settings.SettingsRepository
import com.example.data.social.SocialApp
import com.example.data.social.SocialCategory
import com.example.data.social.SocialMediaScanner
import kotlinx.coroutines.Dispatchers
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
class ReportExporterAndMemeScannerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var exporter: StorageReportExporter

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val statsRepo = StatsRepository(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            recycleBinDao = db.recycleBinDao(),
            scanSessionDao = db.scanSessionDao(),
            ioDispatcher = Dispatchers.Unconfined
        )
        exporter = StorageReportExporter(
            statsRepository = statsRepo,
            cleanupHistoryDao = db.cleanupHistoryDao(),
            settingsRepository = SettingsRepository(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun buildCsvEscapesCommasAndQuotesAndIncludesAllSections() {
        val snapshot = StorageReportSnapshot(
            generatedAtMs = 1_730_000_000_000L,
            totalStorageBytes = 64_000_000_000L,
            freeStorageBytes = 20_000_000_000L,
            healthScore = 88,
            reclaimableBytes = 512_000_000L,
            totalFreedBytes = 2_048_000_000L,
            cleanupStreakWeeks = 4,
            categoryTotals = mapOf(
                "IMAGE" to CategoryTotal("IMAGE", 120, 4_500_000_000L),
                "AUDIO" to CategoryTotal("AUDIO", 35, 320_000_000L)
            ),
            historyEntries = listOf(
                CleanupHistoryEntity(
                    id = 1L,
                    timestampMs = 1_729_950_000_000L,
                    toolSource = "SMART_CLEAN",
                    summaryTitle = "Weekly \"Deep\", Clean",
                    itemCount = 12,
                    bytesFreed = 250_000_000L,
                    rolledBack = false
                )
            )
        )

        val csv = exporter.buildCsv(snapshot)
        assertTrue(csv.startsWith("Section,Metric,Count,Bytes,Formatted,Timestamp,Status"))
        assertTrue(csv.contains("\"Summary\",\"Total Storage\""))
        assertTrue(csv.contains("\"Summary\",\"Storage Health Score\",\"88\""))
        assertTrue(csv.contains("\"Category\",\"IMAGE\",\"120\""))
        assertTrue(csv.contains("\"SMART_CLEAN: Weekly \"\"Deep\"\", Clean\""))
        assertTrue(csv.contains("\"Applied\""))
    }

    @Test
    fun createShareFileGeneratesPdfHeaderAndCsvUnderCacheReports() = runBlocking {
        val snapshot = StorageReportSnapshot(
            generatedAtMs = 1_730_000_000_000L,
            totalStorageBytes = 128_000_000_000L,
            freeStorageBytes = 40_000_000_000L,
            healthScore = 76,
            reclaimableBytes = 1_200_000_000L,
            totalFreedBytes = 3_400_000_000L,
            cleanupStreakWeeks = 2,
            categoryTotals = mapOf("VIDEO" to CategoryTotal("VIDEO", 14, 2_200_000_000L)),
            historyEntries = emptyList()
        )

        val pdfFile = exporter.createShareFile(context, isPdf = true, snapshot = snapshot)
        assertTrue(pdfFile.exists())
        assertTrue(pdfFile.parentFile?.name == "reports")
        assertTrue(pdfFile.name.endsWith(".pdf"))
        assertTrue(pdfFile.length() > 100L)
        val header = pdfFile.inputStream().use { inp ->
            val buf = ByteArray(4)
            inp.read(buf)
            String(buf, Charsets.US_ASCII)
        }
        assertEquals("%PDF", header)

        val csvFile = exporter.createShareFile(context, isPdf = false, snapshot = snapshot)
        assertTrue(csvFile.exists())
        assertTrue(csvFile.name.endsWith(".csv"))
        assertTrue(csvFile.readText().contains("\"Storage Health Score\""))
    }

    @Test
    fun socialMediaScannerDetectsDeviceVoiceMemosAndForwardedMemesLeavingCameraSafe() = runBlocking {
        val root = tempFolder.newFolder("device_storage")
        val recordingsDir = File(root, "Recordings").apply { mkdirs() }
        val voiceFile = File(recordingsDir, "meeting_memo.m4a").apply {
            writeBytes(ByteArray(4096) { 9 })
        }

        val waImagesDir = File(root, "WhatsApp/Media/WhatsApp Images").apply { mkdirs() }
        val waVideoDir = File(root, "WhatsApp/Media/WhatsApp Video").apply { mkdirs() }
        val telegramImgDir = File(root, "Telegram/Telegram Images").apply { mkdirs() }
        val cameraDir = File(root, "DCIM/Camera").apply { mkdirs() }

        val sharedPayload = ByteArray(2048) { idx -> (idx % 97).toByte() }
        val waMeme1 = File(waImagesDir, "IMG-20260101-WA0001.jpg").apply { writeBytes(sharedPayload) }
        val tgMeme2 = File(telegramImgDir, "forwarded_clip_copy.jpg").apply { writeBytes(sharedPayload) }
        val waStatusClip = File(waVideoDir, "VID-20260101-WA0005.mp4").apply {
            writeBytes(ByteArray(150_000) { 3 })
        }
        val cameraPhoto = File(cameraDir, "IMG_family.jpg").apply { writeBytes(sharedPayload) }

        val result = SocialMediaScanner().scan(rootOverride = root)

        val voices = result.categories[SocialCategory.VOICE_NOTES]?.items.orEmpty()
        assertTrue(voices.any { it.file.absolutePath == voiceFile.absolutePath && it.app == SocialApp.DEVICE_RECORDINGS })

        val memes = result.categories[SocialCategory.FORWARDED_MEMES]?.items.orEmpty()
        assertTrue(memes.any { it.file.absolutePath == waMeme1.absolutePath })
        assertTrue(memes.any { it.file.absolutePath == tgMeme2.absolutePath })
        assertTrue(memes.any { it.file.absolutePath == waStatusClip.absolutePath })
        assertFalse(memes.any { it.file.absolutePath == cameraPhoto.absolutePath })
    }
}
