package com.example

import com.example.data.db.ScanSessionEntity
import com.example.ui.components.AppStorageScanner
import com.example.ui.components.InstalledAppItem
import com.example.ui.components.StorageForecastCalculator
import com.example.ui.components.StorageHealthStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageForecastTest {

    @Test
    fun testDefaultBaselineCalculation() {
        val totalBytes = 128_000_000_000L // 128 GB
        val freeBytes = 10_000_000_000L   // 10 GB (~7.8% free -> WARNING)
        val forecast = StorageForecastCalculator.calculate(totalBytes, freeBytes, emptyList())

        assertTrue(forecast.isNetGrowing)
        assertEquals(350_000_000L, forecast.dailyRateBytes)
        assertNotNull(forecast.daysUntilFull)
        // 10 GB / 350 MB/day ~ 28 days -> WARNING
        assertEquals(StorageHealthStatus.WARNING, forecast.healthStatus)
    }

    @Test
    fun testCriticalHealthStatus() {
        val totalBytes = 64_000_000_000L
        val freeBytes = 1_000_000_000L // 1 GB (~1.5% free -> CRITICAL)
        val forecast = StorageForecastCalculator.calculate(totalBytes, freeBytes, emptyList())

        assertEquals(StorageHealthStatus.CRITICAL, forecast.healthStatus)
        assertNotNull(forecast.daysUntilFull)
        assertTrue(forecast.daysUntilFull!! < 7)
    }

    @Test
    fun testOptimalHealthStatus() {
        val totalBytes = 256_000_000_000L
        val freeBytes = 200_000_000_000L // 200 GB free -> EXCELLENT
        val forecast = StorageForecastCalculator.calculate(totalBytes, freeBytes, emptyList())

        assertEquals(StorageHealthStatus.EXCELLENT, forecast.healthStatus)
        assertNotNull(forecast.daysUntilFull)
        assertTrue(forecast.daysUntilFull!! > 120)
    }

    @Test
    fun testSessionHistoryDeltaCalculation() {
        val now = System.currentTimeMillis()
        val s1 = ScanSessionEntity(
            id = 1,
            startedAt = now - (3 * 86_400_000L),
            finishedAt = now - (3 * 86_400_000L) + 5000,
            filesScanned = 1000,
            groupsFound = 10,
            reclaimableBytes = 200_000_000L,
            unreadableFiles = 0,
            freedBytes = 0
        )
        val s2 = ScanSessionEntity(
            id = 2,
            startedAt = now,
            finishedAt = now + 5000,
            filesScanned = 1200, // +200 files over 3 days
            groupsFound = 12,
            reclaimableBytes = 250_000_000L,
            unreadableFiles = 0,
            freedBytes = 0
        )

        val totalBytes = 128_000_000_000L
        val freeBytes = 40_000_000_000L
        val forecast = StorageForecastCalculator.calculate(totalBytes, freeBytes, listOf(s1, s2))

        assertTrue(forecast.dailyRateBytes > 0)
        assertTrue(forecast.isNetGrowing)
        assertNotNull(forecast.daysUntilFull)
    }

    @Test
    fun testInstalledAppItemModel() {
        val app = InstalledAppItem(
            packageName = "com.example.musicplayer",
            appName = "Music Player",
            sizeBytes = 45_000_000L,
            isSystemApp = false
        )
        assertEquals("Music Player", app.appName)
        assertEquals(45_000_000L, app.sizeBytes)
        assertEquals(false, app.isSystemApp)
    }
}
