package com.example

import android.app.Application
import android.content.Context
import android.os.PowerManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.cleaner.FolderZipArchiver
import com.example.data.db.AppDatabase
import com.example.data.db.ScannedFileEntity
import com.example.data.privacy.SecureShredder
import com.example.data.quality.BurstShotDetector
import com.example.data.quality.PhotoQualityScore
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.scan.Hasher
import com.example.data.scan.ThermalThrottleController
import com.example.data.scan.ThermalThrottleStatus
import com.example.data.scan.VideoSimilarityMatcher
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CategoryGrowthDelta
import com.example.domain.usecase.ComputeStorageDiffUseCase
import com.example.domain.usecase.FolderGrowthDelta
import com.example.domain.usecase.StorageGrowthDiff
import com.example.domain.usecase.TrashUseCase
import kotlinx.coroutines.Dispatchers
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
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SafaiV9EngineTest {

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
    fun hasherFileChannelAndMemoryMappedPathsMatchStreamHashesAcrossSizes() {
        val hasher = Hasher()
        val tiny = tempFolder.newFile("tiny.bin").apply {
            writeBytes(ByteArray(32) { (it * 7).toByte() })
        }
        val medium = tempFolder.newFile("medium.bin").apply {
            writeBytes(ByteArray(210 * 1024) { ((it * 13) % 251).toByte() })
        }
        // >= 16 MB exercises the FileChannel.MapMode.READ_ONLY chunked mmap path
        val large = tempFolder.newFile("large_video.mp4").apply {
            outputStream().buffered().use { out ->
                val chunk = ByteArray(1024 * 1024) { idx -> ((idx * 31) % 253).toByte() }
                repeat(17) { round ->
                    chunk[0] = round.toByte()
                    out.write(chunk)
                }
            }
        }

        for (file in listOf(tiny, medium, large)) {
            assertEquals(
                "quickFile parity for ${file.name}",
                hasher.quick({ file.inputStream() }, file.length()),
                hasher.quickFile(file)
            )
            assertEquals(
                "fullFile parity for ${file.name}",
                hasher.full { file.inputStream() },
                hasher.fullFile(file)
            )
        }
    }

    @Test
    fun thermalThrottleControllerMapsNormalPowerSaveModerateAndSevereStates() {
        val normal = ThermalThrottleController.resolveStatus(PowerManager.THERMAL_STATUS_NONE, batterySaver = false)
        assertEquals(ThermalThrottleStatus.Level.NORMAL, normal.level)
        assertEquals(4, normal.maxConcurrency)
        assertNull(normal.label)

        val powerSave = ThermalThrottleController.resolveStatus(PowerManager.THERMAL_STATUS_LIGHT, batterySaver = true)
        assertEquals(ThermalThrottleStatus.Level.POWER_SAVE, powerSave.level)
        assertEquals(2, powerSave.maxConcurrency)
        assertNotNull(powerSave.label)

        val moderate = ThermalThrottleController.resolveStatus(PowerManager.THERMAL_STATUS_MODERATE, batterySaver = false)
        assertEquals(ThermalThrottleStatus.Level.THERMAL_MODERATE, moderate.level)
        assertEquals(2, moderate.maxConcurrency)

        val severe = ThermalThrottleController.resolveStatus(PowerManager.THERMAL_STATUS_SEVERE, batterySaver = false)
        assertEquals(ThermalThrottleStatus.Level.THERMAL_SEVERE, severe.level)
        assertEquals(1, severe.maxConcurrency)
        assertTrue(severe.batchDelayMs >= 40L)
    }

    @Test
    fun videoSimilarityMatcherFindsReencodedCopiesWithinDurationAndHammingTolerance() {
        val sigOriginal = VideoSimilarityMatcher.formatSignature(0x0F0F0F0F0F0F0F0FL, 0x1122334455667788L, -0x5544332211001122L)
        // Differ by 1 bit in middle keyframe => avg distance 0.33f
        val sigReencoded = VideoSimilarityMatcher.formatSignature(0x0F0F0F0F0F0F0F0FL, 0x1122334455667789L, -0x5544332211001122L)
        val sigUnrelated = VideoSimilarityMatcher.formatSignature(-0x0F0F0F0F0F0F0F10L, -0x1122334455667789L, 0x5544332211001121L)

        assertNotNull(VideoSimilarityMatcher.parseSignature(sigOriginal))

        val videos = listOf(
            MediaFile(
                path = "/DCIM/clip_orig.mp4",
                name = "clip_orig.mp4",
                sizeBytes = 25_000_000L,
                modifiedMs = 1_730_000_000_000L,
                category = MediaCategory.VIDEO,
                mime = "video/mp4",
                extension = "mp4",
                durationMs = 14_000L,
                fullHash = "hash_a",
                videoFrameHash = sigOriginal
            ),
            MediaFile(
                path = "/WhatsApp/clip_compressed.mp4",
                name = "clip_compressed.mp4",
                sizeBytes = 6_000_000L,
                modifiedMs = 1_730_000_050_000L,
                category = MediaCategory.VIDEO,
                mime = "video/mp4",
                extension = "mp4",
                durationMs = 14_400L,
                fullHash = "hash_b",
                videoFrameHash = sigReencoded
            ),
            MediaFile(
                path = "/Movies/other.mp4",
                name = "other.mp4",
                sizeBytes = 12_000_000L,
                modifiedMs = 1_730_000_090_000L,
                category = MediaCategory.VIDEO,
                mime = "video/mp4",
                extension = "mp4",
                durationMs = 14_100L,
                fullHash = "hash_c",
                videoFrameHash = sigUnrelated
            )
        )

        val matches = VideoSimilarityMatcher.findSimilarVideoMatches(videos)
        assertEquals(1, matches.size)
        assertEquals(0, matches.first().indexA)
        assertEquals(1, matches.first().indexB)
        assertTrue(matches.first().similarityScore >= 0.9f)
    }

    @Test
    fun burstShotDetectorRanksSharpestFrameAsBestShotAndSkipsScreenshots() {
        val baseTime = 1_730_000_000_000L
        val photos = listOf(
            MediaFile("/DCIM/Camera/IMG_001.jpg", "IMG_001.jpg", 3_000_000L, baseTime, MediaCategory.IMAGE, "image/jpeg", "jpg"),
            MediaFile("/DCIM/Camera/IMG_002.jpg", "IMG_002.jpg", 3_400_000L, baseTime + 1_200L, MediaCategory.IMAGE, "image/jpeg", "jpg"),
            MediaFile("/DCIM/Camera/IMG_003.jpg", "IMG_003.jpg", 2_800_000L, baseTime + 2_400L, MediaCategory.IMAGE, "image/jpeg", "jpg"),
            // Screenshots taken in rapid succession should never be flagged as camera burst
            MediaFile("/Pictures/Screenshots/Screenshot_1.png", "Screenshot_1.png", 900_000L, baseTime, MediaCategory.IMAGE, "image/png", "png"),
            MediaFile("/Pictures/Screenshots/Screenshot_2.png", "Screenshot_2.png", 900_000L, baseTime + 500L, MediaCategory.IMAGE, "image/png", "png")
        )
        val detector = BurstShotDetector { file ->
            when (file.name) {
                "IMG_001.jpg" -> PhotoQualityScore(score = 52, sharpnessScore = 48, brightnessPercent = 60, isBlurry = true, isDark = false, isOverexposed = false, label = "Soft")
                "IMG_002.jpg" -> PhotoQualityScore(score = 92, sharpnessScore = 95, brightnessPercent = 65, isBlurry = false, isDark = false, isOverexposed = false, label = "Crisp")
                else -> PhotoQualityScore(score = 68, sharpnessScore = 64, brightnessPercent = 58, isBlurry = false, isDark = false, isOverexposed = false, label = "Fair")
            }
        }

        val clusters = detector.detectClusters(photos)
        assertEquals(1, clusters.size)
        val cluster = clusters.first()
        assertEquals("IMG_002.jpg", cluster.bestShot.file.name)
        assertEquals(2, cluster.candidatesToTrash.size)
        assertEquals(5_800_000L, cluster.totalReclaimableBytes)
    }

    @Test
    fun folderZipArchiverCreatesValidArchiveAndDeduplicatesEntryNames() = runBlocking {
        val dirA = tempFolder.newFolder("srcA")
        val dirB = tempFolder.newFolder("srcB")
        val doc1 = File(dirA, "report.txt").apply { writeText("Quarter 1 financial summary ".repeat(40)) }
        val doc2 = File(dirB, "report.txt").apply { writeText("Quarter 2 notes ".repeat(30)) }
        val outDir = tempFolder.newFolder("archives")

        val mediaFiles = listOf(doc1, doc2).map { f ->
            MediaFile(
                path = f.absolutePath,
                name = f.name,
                sizeBytes = f.length(),
                modifiedMs = f.lastModified(),
                category = MediaCategory.DOCUMENT,
                mime = "text/plain",
                extension = "txt"
            )
        }

        val archiver = FolderZipArchiver(ioDispatcher = Dispatchers.Unconfined)
        val preview = archiver.estimateSavings(mediaFiles)
        assertEquals(2, preview.fileCount)
        assertTrue(preview.estimatedSavingsBytes > 0L)

        val result = archiver.archiveFiles(
            files = mediaFiles,
            outputDir = outDir,
            archiveBaseName = "Downloads",
            moveOriginalsToTrash = false
        )
        assertEquals(2, result.archivedCount)
        assertNotNull(result.archiveFile)
        assertTrue(result.archiveFile!!.exists())
        assertTrue(result.archiveBytes > 0L)

        ZipFile(result.archiveFile!!).use { zip ->
            val names = zip.entries().toList().map { it.name }
            assertEquals(2, names.size)
            assertEquals(2, names.toSet().size)
            assertTrue("report.txt" in names)
        }
    }

    @Test
    fun secureShredderWipesUnlinksAndRemovesScannedRecord() = runBlocking {
        val fileOps = FileOps(context)
        val trashUseCase = TrashUseCase(
            recycleBinManager = RecycleBinManager(context, db.recycleBinDao(), fileOps, Dispatchers.Unconfined),
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            recycleBinDao = db.recycleBinDao(),
            io = Dispatchers.Unconfined
        )
        val historyRepo = CleanupHistoryRepository(db.cleanupHistoryDao(), trashUseCase, Dispatchers.Unconfined)
        val shredder = SecureShredder(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            cleanupHistoryRepository = historyRepo,
            ioDispatcher = Dispatchers.Unconfined
        )

        val secret = tempFolder.newFile("tax_return_2025.pdf").apply {
            writeBytes(ByteArray(4096) { 0x42 })
        }
        db.scannedFileDao().upsertAll(
            listOf(
                ScannedFileEntity(
                    path = secret.absolutePath,
                    name = secret.name,
                    sizeBytes = secret.length(),
                    modifiedMs = secret.lastModified(),
                    category = MediaCategory.DOCUMENT.name,
                    mime = "application/pdf",
                    extension = "pdf",
                    durationMs = null,
                    bitrateKbps = null,
                    sampleRateHz = null,
                    title = null,
                    artist = null,
                    album = null,
                    width = null,
                    height = null,
                    quickHash = "q1",
                    fullHash = "f1",
                    pHash = null,
                    docSimHash = null,
                    uri = null,
                    lastSeenScanId = 1L
                )
            )
        )

        val res = shredder.shredFiles(
            files = listOf(
                MediaFile(
                    path = secret.absolutePath,
                    name = secret.name,
                    sizeBytes = secret.length(),
                    modifiedMs = secret.lastModified(),
                    category = MediaCategory.DOCUMENT,
                    mime = "application/pdf",
                    extension = "pdf"
                )
            ),
            passes = 2
        )

        assertEquals(1, res.shreddedCount)
        assertEquals(4096L, res.shreddedBytes)
        assertFalse(secret.exists())
        assertNull(db.scannedFileDao().get(secret.absolutePath))
        val history = db.cleanupHistoryDao().recent(5)
        assertEquals("SECURE_SHRED", history.firstOrNull()?.toolSource)
    }

    @Test
    fun detectBloatSpikesFlagsFoldersExceedingThresholdAndRatio() {
        val diff = StorageGrowthDiff(
            currentScanId = 2L,
            previousScanId = 1L,
            previousScanTimeMs = 1_000L,
            currentScanTimeMs = 2_000L,
            netBytesDelta = 750L * 1024L * 1024L,
            netFilesDelta = 15,
            topGrowingFolders = listOf(
                FolderGrowthDelta(
                    folderPath = "/storage/emulated/0/WhatsApp/Media",
                    displayName = "Media",
                    previousBytes = 400L * 1024L * 1024L,
                    currentBytes = 1_100L * 1024L * 1024L,
                    deltaBytes = 700L * 1024L * 1024L,
                    fileCountDelta = 12
                ),
                FolderGrowthDelta(
                    folderPath = "/storage/emulated/0/DCIM",
                    displayName = "DCIM",
                    previousBytes = 2_000L * 1024L * 1024L,
                    currentBytes = 2_100L * 1024L * 1024L,
                    deltaBytes = 100L * 1024L * 1024L,
                    fileCountDelta = 3
                )
            ),
            categoryDeltas = listOf(CategoryGrowthDelta("VIDEO", 1_100L, 400L, 700L))
        )

        val spikes = ComputeStorageDiffUseCase.detectBloatSpikes(
            diff = diff,
            minDeltaBytes = 500L * 1024L * 1024L,
            minGrowthRatio = 0.25f
        )
        assertEquals(1, spikes.size)
        assertEquals("Media", spikes.first().displayName)
        assertTrue(spikes.first().growthPercent >= 150)
    }

    @Test
    fun databaseV8PersistsVideoAndBurstFieldsAndSettingsRoundTrip() = runBlocking {
        val entity = ScannedFileEntity(
            path = "/storage/emulated/0/DCIM/VID_99.mp4",
            name = "VID_99.mp4",
            sizeBytes = 10_000_000L,
            modifiedMs = 1_730_000_000_000L,
            category = MediaCategory.VIDEO.name,
            mime = "video/mp4",
            extension = "mp4",
            durationMs = 20_000L,
            bitrateKbps = 2400,
            sampleRateHz = null,
            title = null,
            artist = null,
            album = null,
            width = 1920,
            height = 1080,
            quickHash = "qk",
            fullHash = "fl",
            pHash = null,
            docSimHash = null,
            uri = null,
            lastSeenScanId = 5L,
            videoFrameHash = "1234:abcd:ef01",
            burstGroupKey = "burst_dcim_99"
        )
        db.scannedFileDao().upsertAll(listOf(entity))
        val loaded = db.scannedFileDao().get(entity.path)
        assertNotNull(loaded)
        assertEquals("1234:abcd:ef01", loaded?.videoFrameHash)
        assertEquals("burst_dcim_99", loaded?.burstGroupKey)

        val custom = AppSettings(
            safetyTourCompleted = true,
            bloatAnomalyAlertsEnabled = false,
            bloatSpikeThresholdMb = 1024,
            videoSimilarityEnabled = false
        )
        val decoded = SettingsRepository.decode(SettingsRepository.encode(custom))
        assertTrue(decoded.safetyTourCompleted)
        assertFalse(decoded.bloatAnomalyAlertsEnabled)
        assertEquals(1024, decoded.bloatSpikeThresholdMb)
        assertFalse(decoded.videoSimilarityEnabled)
    }
}
