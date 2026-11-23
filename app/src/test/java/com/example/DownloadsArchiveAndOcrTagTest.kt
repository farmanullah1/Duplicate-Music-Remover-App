package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.ScannedFileEntity
import com.example.data.inspector.ApkAndDownloadInspector
import com.example.data.quality.ScreenshotOcrIndexer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class DownloadsArchiveAndOcrTagTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun ocrClassifierIdentifiesReceiptOtpTicketWifiAndErrorTags() {
        val receiptTags = ScreenshotOcrIndexer.classifyExtractedTags(
            fileName = "IMG_001.png",
            extractedText = "Invoice #4821 Subtotal $42.00 Tax $3.10 Total Paid"
        )
        assertTrue("Receipt" in receiptTags)

        val otpTags = ScreenshotOcrIndexer.classifyExtractedTags(
            fileName = "Screenshot_2026_05.png",
            extractedText = "Your verification code is 492817 for login. Do not share OTP."
        )
        assertTrue("OTP" in otpTags)
        assertTrue("Screenshot" in otpTags)

        val ticketWifiTags = ScreenshotOcrIndexer.classifyExtractedTags(
            fileName = "gate.png",
            extractedText = "Boarding Pass Gate B12 PNR XYZ890 Wi-Fi SSID GuestNet Password secret"
        )
        assertTrue("Ticket" in ticketWifiTags)
        assertTrue("Wi-Fi" in ticketWifiTags)
    }

    @Test
    fun screenshotOcrDaoSearchesExtractedTextAndTags() = runBlocking {
        val dao = db.screenshotOcrDao()
        val now = System.currentTimeMillis()
        dao.upsertAll(
            listOf(
                com.example.data.db.ScreenshotOcrEntity(
                    path = "/storage/emulated/0/Pictures/Screenshots/receipt_coffee.png",
                    fileName = "receipt_coffee.png",
                    extractedText = "Blue Bottle Coffee Total $8.75 Receipt #991",
                    detectedTagsCsv = "Receipt,Screenshot",
                    fileModifiedMs = now,
                    indexedAt = now
                ),
                com.example.data.db.ScreenshotOcrEntity(
                    path = "/storage/emulated/0/Pictures/Screenshots/flight.png",
                    fileName = "flight.png",
                    extractedText = "SFO to JFK Gate A9 Boarding 08:15",
                    detectedTagsCsv = "Ticket,Screenshot",
                    fileModifiedMs = now - 5000L,
                    indexedAt = now
                )
            )
        )

        val coffeeHits = dao.search("Blue Bottle")
        assertEquals(1, coffeeHits.size)
        assertEquals("receipt_coffee.png", coffeeHits.first().fileName)

        val ticketHits = dao.searchFlow("ticket").first()
        assertEquals(1, ticketHits.size)
        assertEquals("flight.png", ticketHits.first().fileName)
    }

    @Test
    fun downloadsInspectorFlagsArchivesAndDuplicateDownloads() = runBlocking {
        val downloadDir = File(tempFolder.root, "Download").apply { mkdirs() }
        val zipFile = File(downloadDir, "backup_photos.zip").apply { writeBytes(ByteArray(256) { 1 }) }
        val dupCopy1 = File(downloadDir, "manual.pdf").apply { writeBytes(ByteArray(512) { 2 }) }
        val dupCopy2 = File(downloadDir, "manual (1).pdf").apply { writeBytes(ByteArray(512) { 2 }) }
        val isoFile = File(downloadDir, "ubuntu.iso").apply { writeBytes(ByteArray(1024) { 3 }) }

        val now = System.currentTimeMillis()
        db.scannedFileDao().upsertAll(
            listOf(zipFile, dupCopy1, dupCopy2, isoFile).map { f ->
                ScannedFileEntity(
                    path = f.absolutePath,
                    name = f.name,
                    sizeBytes = f.length(),
                    modifiedMs = now,
                    category = if (f.extension == "zip" || f.extension == "iso") "ARCHIVE" else "DOCUMENT",
                    mime = null,
                    extension = f.extension,
                    durationMs = null,
                    bitrateKbps = null,
                    sampleRateHz = null,
                    title = null,
                    artist = null,
                    album = null,
                    width = null,
                    height = null,
                    quickHash = null,
                    fullHash = null,
                    pHash = null,
                    uri = null,
                    lastSeenScanId = 1L
                )
            }
        )

        val inspector = ApkAndDownloadInspector(context, db.scannedFileDao(), Dispatchers.Unconfined)
        val snapshot = inspector.inspect(com.example.data.settings.AppSettings(oldDownloadsDays = 30))

        assertEquals(2, snapshot.archivesCount)
        assertTrue(snapshot.duplicateDownloadsCount >= 2)
        assertTrue(snapshot.oldDownloads.any { it.fileName == "backup_photos.zip" && it.isArchive })
        assertTrue(snapshot.oldDownloads.any { it.fileName == "manual (1).pdf" && it.isDuplicateDownload })
    }
}
