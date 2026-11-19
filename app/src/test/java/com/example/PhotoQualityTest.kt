package com.example

import com.example.data.quality.PhotoQualityAnalyzer
import com.example.data.quality.PhotoQualityScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhotoQualityTest {

    @Test
    fun testNonExistentFileReturnsNull() {
        val nonExistent = File("/invalid/path/that/does/not/exist.jpg")
        val result = PhotoQualityAnalyzer.analyzeFile(nonExistent)
        assertNull(result)
    }

    @Test
    fun testPhotoQualityScoreModel() {
        val score = PhotoQualityScore(
            score = 85,
            sharpnessScore = 90,
            brightnessPercent = 55,
            isBlurry = false,
            isDark = false,
            isOverexposed = false,
            label = "Crystal Sharp"
        )

        assertEquals(85, score.score)
        assertEquals(90, score.sharpnessScore)
        assertFalse(score.isBlurry)
        assertFalse(score.isDark)
        assertEquals("Crystal Sharp", score.label)
    }

    @Test
    fun testBlurryPhotoFlagging() {
        val blurry = PhotoQualityScore(
            score = 25,
            sharpnessScore = 20,
            brightnessPercent = 50,
            isBlurry = true,
            isDark = false,
            isOverexposed = false,
            label = "Blurry / Soft Focus"
        )

        assertTrue(blurry.isBlurry)
        assertEquals("Blurry / Soft Focus", blurry.label)
    }
}
