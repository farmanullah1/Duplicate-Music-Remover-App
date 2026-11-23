package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.compress.MediaCompressor
import com.example.data.compress.VideoCompressionPreset
import com.example.data.trash.RecycleBinManager
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class MediaCompressorVideoPresetTest {

    @Test
    fun videoPresetsHaveExpectedResolutionAndCodecSettings() {
        assertEquals(1080, VideoCompressionPreset.HEVC_1080P.maxHeight)
        assertTrue(VideoCompressionPreset.HEVC_1080P.preferHevc)

        assertEquals(720, VideoCompressionPreset.HEVC_720P.maxHeight)
        assertTrue(VideoCompressionPreset.HEVC_720P.preferHevc)
        assertTrue(
            VideoCompressionPreset.HEVC_720P.estimatedSavingsFraction >
                VideoCompressionPreset.HEVC_1080P.estimatedSavingsFraction
        )

        assertEquals(720, VideoCompressionPreset.H264_BALANCED.maxHeight)
        assertFalse(VideoCompressionPreset.H264_BALANCED.preferHevc)
    }

    @Test
    fun findCompressibleFilesFiltersVideosAboveMinimumThresholdAndSortsBySavings() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            ctx,
            com.example.data.db.AppDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val recycleBinManager = RecycleBinManager(
                ctx = ctx,
                dao = db.recycleBinDao(),
                fileOps = com.example.data.trash.FileOps(ctx),
                io = kotlinx.coroutines.Dispatchers.Unconfined
            )
            val compressor = MediaCompressor(ctx, recycleBinManager)
            val smallVideo = MediaFile(
                path = "/storage/small.mp4",
                name = "small.mp4",
                sizeBytes = 10_000_000L, // below 15MB threshold
                modifiedMs = 1L,
                category = MediaCategory.VIDEO,
                mime = "video/mp4",
                extension = "mp4"
            )
            val largeVideo = MediaFile(
                path = "/storage/large_4k.mp4",
                name = "large_4k.mp4",
                sizeBytes = 120_000_000L,
                modifiedMs = 1L,
                category = MediaCategory.VIDEO,
                mime = "video/mp4",
                extension = "mp4"
            )
            val largePhoto = MediaFile(
                path = "/storage/big.jpg",
                name = "big.jpg",
                sizeBytes = 6_000_000L,
                modifiedMs = 1L,
                category = MediaCategory.IMAGE,
                mime = "image/jpeg",
                extension = "jpg"
            )

            val result = compressor.findCompressibleFiles(listOf(smallVideo, largePhoto, largeVideo))
            assertEquals(2, result.size)
            assertEquals("/storage/large_4k.mp4", result[0].file.path)
            assertEquals("/storage/big.jpg", result[1].file.path)
        } finally {
            db.close()
        }
    }
}
