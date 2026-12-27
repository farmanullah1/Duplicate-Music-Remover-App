package com.example

import com.example.data.cleaner.OrganizeRule
import com.example.data.cleaner.SafeFolderOrganizer
import com.example.data.db.CleanupHistoryEntity
import com.example.data.db.RecycleBinEntity
import com.example.data.quality.CorruptIssueType
import com.example.data.quality.CorruptMediaDetector
import com.example.domain.model.MediaCategory
import com.example.ui.history.CleanupHistoryAnalytics
import com.example.ui.history.HistoryToolFilter
import com.example.ui.recyclebin.RecycleBinSort
import com.example.ui.recyclebin.computeRecycleDaysLeft
import com.example.ui.recyclebin.filterAndSortRecycleItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Wave13UpgradesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun recycleBinSearchSortAndExpiryFilteringWorkAccurately() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        val items = listOf(
            RecycleBinEntity(1L, "/dcim/vacation.jpg", "/trash/1", "vacation.jpg", 2_000L, MediaCategory.IMAGE.name, "image/jpeg", now - 28L * day), // 2d left
            RecycleBinEntity(2L, "/music/song.mp3", "/trash/2", "song.mp3", 9_000L, MediaCategory.AUDIO.name, "audio/mpeg", now - 5L * day), // 25d left
            RecycleBinEntity(3L, "/dl/alpha.pdf", "/trash/3", "alpha.pdf", 5_000L, MediaCategory.DOCUMENT.name, "application/pdf", now - 29L * day) // 1d left
        )

        assertEquals(2, computeRecycleDaysLeft(now - 28L * day, 30, now))
        assertEquals(0, computeRecycleDaysLeft(now - 40L * day, 30, now))

        val expiring = filterAndSortRecycleItems(items, 30, null, "", RecycleBinSort.EXPIRING_SOON, expiringOnly = true, nowMs = now)
        assertEquals(listOf(3L, 1L), expiring.map { it.id })

        val byLargest = filterAndSortRecycleItems(items, 30, null, "", RecycleBinSort.LARGEST, expiringOnly = false, nowMs = now)
        assertEquals(listOf(2L, 3L, 1L), byLargest.map { it.id })

        val searched = filterAndSortRecycleItems(items, 30, null, "music", RecycleBinSort.NAME, expiringOnly = false, nowMs = now)
        assertEquals(listOf(2L), searched.map { it.id })
    }

    @Test
    fun cleanupHistoryAnalyticsBuildsWeeklyBucketsAndToolBreakdown() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        val entries = listOf(
            CleanupHistoryEntity(
                id = 1L,
                timestampMs = now - 1L * day,
                toolSource = "SMART_CLEAN",
                summaryTitle = "Smart 1",
                itemCount = 3,
                bytesFreed = 1_000_000L,
                trashIdsCsv = "1",
                sampleNames = "a.jpg",
                rolledBack = false,
                movedToTrashBytes = 1_000_000L,
                actionType = "MOVE_TO_TRASH"
            ),
            CleanupHistoryEntity(
                id = 2L,
                timestampMs = now - 10L * day,
                toolSource = "DUPLICATES",
                summaryTitle = "Dup 1",
                itemCount = 2,
                bytesFreed = 3_000_000L,
                trashIdsCsv = "2",
                sampleNames = "b.mp3",
                rolledBack = false,
                movedToTrashBytes = 3_000_000L,
                actionType = "MOVE_TO_TRASH"
            ),
            CleanupHistoryEntity(
                id = 3L,
                timestampMs = now - 2L * day,
                toolSource = "SMART_CLEAN",
                summaryTitle = "Rolled",
                itemCount = 1,
                bytesFreed = 9_000_000L,
                trashIdsCsv = "3",
                sampleNames = "c.mp4",
                rolledBack = true,
                movedToTrashBytes = 9_000_000L,
                actionType = "MOVE_TO_TRASH"
            )
        )

        val buckets = CleanupHistoryAnalytics.buildWeeklyTimeline(entries, weeksCount = 6, nowMs = now)
        assertEquals(6, buckets.size)
        assertEquals(1_000_000L, buckets.last().bytesFreed) // this week excludes rolled back
        assertEquals(3_000_000L, buckets[4].bytesFreed) // -1w

        val breakdown = CleanupHistoryAnalytics.buildToolBreakdown(entries)
        assertEquals(2, breakdown.size)
        assertEquals("DUPLICATES", breakdown[0].toolSource)
        assertEquals(0.75f, breakdown[0].share, 0.001f)

        val filtered = CleanupHistoryAnalytics.filterEntries(entries, HistoryToolFilter.ALL, "b.mp3")
        assertEquals(listOf(2L), filtered.map { it.id })
    }

    @Test
    fun corruptMediaDetectorFlagsZeroByteBadHeaderAndStubWhilePreservingValidFiles() {
        val zeroJpg = tempFolder.newFile("empty.jpg")
        val badPdf = tempFolder.newFile("broken.pdf").apply { writeText("NOT A PDF HEADER") }
        val stub = tempFolder.newFile("video.mp4.part").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val validPdf = tempFolder.newFile("ok.pdf").apply { writeBytes("%PDF-1.7\ncontent".toByteArray()) }
        val nomedia = tempFolder.newFile(".nomedia")

        assertEquals(CorruptIssueType.ZERO_BYTE, CorruptMediaDetector.inspectFile(zeroJpg, checkBitmapBounds = false)?.issueType)
        assertEquals(CorruptIssueType.BAD_HEADER, CorruptMediaDetector.inspectFile(badPdf, checkBitmapBounds = false)?.issueType)
        assertEquals(CorruptIssueType.TRUNCATED_STUB, CorruptMediaDetector.inspectFile(stub, checkBitmapBounds = false)?.issueType)
        assertNull(CorruptMediaDetector.inspectFile(validPdf, checkBitmapBounds = false))
        assertNull(CorruptMediaDetector.inspectFile(nomedia, checkBitmapBounds = false))
    }

    @Test
    fun safeFolderOrganizerPlansExecutesResolvesCollisionsAndUndoesCleanly() {
        val root = tempFolder.newFolder("downloads")
        val photo = File(root, "sunset.jpg").apply { writeText("img1") }
        val doc = File(root, "report.pdf").apply { writeText("pdf1") }
        val hidden = File(root, ".secret").apply { writeText("hidden") }
        // Pre-create colliding file inside Photos/
        val existingPhotosDir = File(root, "Photos").apply { mkdirs() }
        val existingCollision = File(existingPhotosDir, "sunset.jpg").apply { writeText("existing") }

        val plan = SafeFolderOrganizer.buildDryRunPlan(root, OrganizeRule.BY_TYPE)
        assertEquals(2, plan.size)
        val photoMove = plan.first { it.fileName == "sunset.jpg" }
        assertTrue(photoMove.destinationPath.endsWith("sunset_1.jpg"))

        val result = SafeFolderOrganizer.executePlan(plan)
        assertEquals(2, result.appliedMoves.size)
        assertEquals(0, result.failedCount)
        assertFalse(photo.exists())
        assertFalse(doc.exists())
        assertTrue(hidden.exists()) // untouched
        assertTrue(existingCollision.exists()) // never overwritten
        assertTrue(File(result.appliedMoves.first { it.destinationPath.endsWith("sunset_1.jpg") }.destinationPath).exists())

        val restored = SafeFolderOrganizer.undoBatch(result)
        assertEquals(2, restored)
        assertTrue(photo.exists())
        assertTrue(doc.exists())
        assertTrue(existingPhotosDir.exists()) // pre-existing dir preserved
        assertNotNull(existingCollision.takeIf { it.exists() })
        assertFalse(File(root, "Documents").exists()) // newly created empty dir cleaned up
    }
}
