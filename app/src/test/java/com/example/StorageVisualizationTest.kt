package com.example

import com.example.data.db.CategoryTotal
import com.example.domain.model.MediaCategory
import com.example.ui.components.buildStorageSlices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageVisualizationTest {

    @Test
    fun testBuildStorageSlicesIncludesAllMajorFileTypes() {
        val totalBytes = 128_000_000_000L // 128 GB
        val freeBytes = 32_000_000_000L   // 32 GB Free
        val categoryTotals = mapOf(
            MediaCategory.AUDIO to CategoryTotal("AUDIO", 500, 10_000_000_000L),
            MediaCategory.IMAGE to CategoryTotal("IMAGE", 2500, 25_000_000_000L),
            MediaCategory.VIDEO to CategoryTotal("VIDEO", 80, 40_000_000_000L),
            MediaCategory.DOCUMENT to CategoryTotal("DOCUMENT", 350, 5_000_000_000L),
            MediaCategory.APK to CategoryTotal("APK", 12, 2_000_000_000L)
        )

        val slices = buildStorageSlices(totalBytes, freeBytes, categoryTotals)

        val musicSlice = slices.firstOrNull { it.label == "Music" }
        assertNotNull(musicSlice)
        assertEquals(MediaCategory.AUDIO, musicSlice?.category)
        assertEquals(10_000_000_000L, musicSlice?.bytes)
        assertEquals(500, musicSlice?.count)
        assertEquals(10f / 128f, musicSlice!!.fractionOfTotal, 0.001f)

        val photoSlice = slices.firstOrNull { it.label == "Photos" }
        assertNotNull(photoSlice)
        assertEquals(MediaCategory.IMAGE, photoSlice?.category)
        assertEquals(25_000_000_000L, photoSlice?.bytes)

        val videoSlice = slices.firstOrNull { it.label == "Videos" }
        assertNotNull(videoSlice)
        assertEquals(MediaCategory.VIDEO, videoSlice?.category)
        assertEquals(40_000_000_000L, videoSlice?.bytes)

        val docSlice = slices.firstOrNull { it.label == "Documents" }
        assertNotNull(docSlice)
        assertEquals(MediaCategory.DOCUMENT, docSlice?.category)
        assertEquals(5_000_000_000L, docSlice?.bytes)

        val systemSlice = slices.firstOrNull { it.label == "Apps & System" }
        assertNotNull(systemSlice)
        // 96 GB used total - (10 + 25 + 40 + 5 + 2) = 14 GB system/apps
        assertEquals(14_000_000_000L, systemSlice?.bytes)
    }

    @Test
    fun testZeroStorageEdgeCaseDoesNotDivideByZero() {
        val slices = buildStorageSlices(0L, 0L, emptyMap())
        assertTrue(slices.isNotEmpty())
        for (slice in slices) {
            assertTrue(slice.fractionOfTotal in 0f..1f)
            assertTrue(slice.fractionOfUsed in 0f..1f)
        }
    }
}
