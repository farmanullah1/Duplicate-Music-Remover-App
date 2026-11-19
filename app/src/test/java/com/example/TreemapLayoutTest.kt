package com.example

import androidx.compose.ui.geometry.Rect
import com.example.data.storage.StorageNode
import com.example.ui.components.TreemapSquarifier
import com.example.ui.components.getStorageNodeColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TreemapLayoutTest {

    @Test
    fun testEmptyInputHandling() {
        val bounds = Rect(0f, 0f, 400f, 600f)
        val result = TreemapSquarifier.layout(emptyList(), bounds)
        assertTrue(result.isEmpty())

        val zeroBounds = Rect(0f, 0f, 0f, 0f)
        val dummy = StorageNode(path = "/DCIM", name = "DCIM", bytes = 1000L, fileCount = 10, isDir = true, modifiedMs = 0L, fractionOfParent = 1f)
        val zeroResult = TreemapSquarifier.layout(listOf(dummy), zeroBounds)
        assertTrue(zeroResult.isEmpty())
    }

    @Test
    fun testSquarifiedLayoutBounds() {
        val n1 = StorageNode(path = "/Videos", name = "Videos", bytes = 5000L, fileCount = 5, isDir = true, modifiedMs = 0L, fractionOfParent = 0.5f)
        val n2 = StorageNode(path = "/Music", name = "Music", bytes = 3000L, fileCount = 3, isDir = true, modifiedMs = 0L, fractionOfParent = 0.3f)
        val n3 = StorageNode(path = "/DCIM", name = "Photos", bytes = 2000L, fileCount = 2, isDir = true, modifiedMs = 0L, fractionOfParent = 0.2f)

        val bounds = Rect(0f, 0f, 500f, 500f)
        val items = TreemapSquarifier.layout(listOf(n1, n2, n3), bounds)

        assertEquals(3, items.size)

        for (item in items) {
            // Must stay within bounding box
            assertTrue(item.bounds.left >= bounds.left - 0.1f)
            assertTrue(item.bounds.top >= bounds.top - 0.1f)
            assertTrue(item.bounds.right <= bounds.right + 0.1f)
            assertTrue(item.bounds.bottom <= bounds.bottom + 0.1f)
            assertTrue(item.bounds.width > 0f)
            assertTrue(item.bounds.height > 0f)
        }

        // The largest node (n1 with 5000 bytes) should have larger area than n3 (2000 bytes)
        val area1 = items[0].bounds.width * items[0].bounds.height
        val area3 = items[2].bounds.width * items[2].bounds.height
        assertTrue("Largest item area ($area1) should be greater than smallest ($area3)", area1 > area3)
    }

    @Test
    fun testCategoryColorMapping() {
        val photo = StorageNode(path = "/photo.jpg", name = "photo.jpg", bytes = 100L, fileCount = 1, isDir = false, modifiedMs = 0L, fractionOfParent = 1f)
        val video = StorageNode(path = "/movie.mp4", name = "movie.mp4", bytes = 100L, fileCount = 1, isDir = false, modifiedMs = 0L, fractionOfParent = 1f)
        val audio = StorageNode(path = "/song.mp3", name = "song.mp3", bytes = 100L, fileCount = 1, isDir = false, modifiedMs = 0L, fractionOfParent = 1f)

        assertNotNull(getStorageNodeColor(photo))
        assertNotNull(getStorageNodeColor(video))
        assertNotNull(getStorageNodeColor(audio))
    }
}
