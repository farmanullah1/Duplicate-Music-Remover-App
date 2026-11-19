package com.example

import com.example.data.repository.HomeStats
import com.example.ui.components.computeStorageHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageHealthTest {

    private fun makeStats(
        totalBytes: Long,
        freeBytes: Long,
        reclaimableBytes: Long
    ) = HomeStats(
        totalBytes = totalBytes,
        freeBytes = freeBytes,
        categoryTotals = emptyMap(),
        openGroups = 0,
        reclaimableBytes = reclaimableBytes,
        trashCount = 0,
        trashBytes = 0L,
        lastScanAt = null,
        totalFreedBytes = 0L
    )

    @Test
    fun optimalScoreWhenPlentyOfFreeSpaceAndNoReclaimable() {
        val stats = makeStats(
            totalBytes = 100_000L,
            freeBytes = 60_000L,
            reclaimableBytes = 0L
        )
        val health = computeStorageHealth(stats)
        assertEquals(100, health.score)
        assertEquals("Optimal", health.grade)
        assertEquals(40, health.usedPercent)
    }

    @Test
    fun duplicateOverheadLowersScoreIntoHealthyOrNeedsClean() {
        val stats = makeStats(
            totalBytes = 100_000L,
            freeBytes = 30_000L, // 70% used -> freePenalty 10
            reclaimableBytes = 20_000L // 20% dup -> dupPenalty 24 -> score 66
        )
        val health = computeStorageHealth(stats)
        assertEquals(66, health.score)
        assertEquals("Needs Clean", health.grade)
    }

    @Test
    fun criticalLowSpaceClampsAtMinimumTen() {
        val stats = makeStats(
            totalBytes = 100_000L,
            freeBytes = 2_000L, // 98% used -> freePenalty 50
            reclaimableBytes = 50_000L // dupPenalty capped at 35 -> 15
        )
        val health = computeStorageHealth(stats)
        assertTrue(health.score in 10..47)
        assertEquals("Low Space", health.grade)
    }

    @Test
    fun nullStatsProducesSafeDefaults() {
        val health = computeStorageHealth(null)
        assertTrue(health.score in 10..100)
        assertEquals(1L, health.totalBytes)
        assertEquals(0L, health.freeBytes)
    }
}
