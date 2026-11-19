package com.example

import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.domain.usecase.ComputeHealthScoreUseCase
import com.example.domain.usecase.HealthGrade
import com.example.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputeHealthScoreUseCaseTest {

    private val useCase = ComputeHealthScoreUseCase()

    @Test
    fun optimalHealthyDeviceProducesTopScoreAndNoTopIssue() {
        val now = System.currentTimeMillis()
        val stats = HomeStats(
            totalBytes = 100_000_000_000L,
            freeBytes = 75_000_000_000L,
            categoryTotals = emptyMap(),
            openGroups = 0,
            reclaimableBytes = 0L,
            trashCount = 0,
            trashBytes = 0L,
            lastScanAt = now,
            totalFreedBytes = 1_500_000_000L
        )
        val history = listOf(
            ScanSessionEntity(
                id = 1L,
                startedAt = now,
                finishedAt = now + 5000L,
                filesScanned = 1200,
                groupsFound = 0,
                reclaimableBytes = 0L,
                unreadableFiles = 0
            )
        )

        val result = useCase.compute(stats, history)
        assertEquals(100, result.score)
        assertEquals(HealthGrade.OPTIMAL, result.grade)
        assertNull(result.topIssueRoute)
        assertEquals(4, result.factors.size)
    }

    @Test
    fun heavyDuplicatesAndLowSpaceDegradeScoreAndRecommendRoute() {
        val now = System.currentTimeMillis()
        val stats = HomeStats(
            totalBytes = 100_000_000_000L,
            freeBytes = 4_000_000_000L, // 96% used -> CRITICAL (-45)
            categoryTotals = emptyMap(),
            openGroups = 12,
            reclaimableBytes = 8_000_000_000L, // 8% reclaimable (-18)
            trashCount = 15,
            trashBytes = 500_000_000L, // -6
            lastScanAt = now,
            totalFreedBytes = 0L
        )

        val result = useCase.compute(stats, emptyList())
        assertTrue(result.score < 48)
        assertEquals(HealthGrade.LOW_SPACE, result.grade)
        assertEquals(Route.Storage, result.topIssueRoute)
        assertTrue(result.factors.any { it.id == "duplicates" && it.penaltyPoints >= 18 })
    }

    @Test
    fun duplicatesDominateWhenStorageHeadroomIsFine() {
        val now = System.currentTimeMillis()
        val stats = HomeStats(
            totalBytes = 100_000_000_000L,
            freeBytes = 70_000_000_000L,
            categoryTotals = emptyMap(),
            openGroups = 8,
            reclaimableBytes = 18_000_000_000L,
            trashCount = 0,
            trashBytes = 0L,
            lastScanAt = now,
            totalFreedBytes = 0L
        )

        val result = useCase.compute(stats, emptyList())
        assertEquals(Route.Duplicates, result.topIssueRoute)
        assertTrue(result.topIssueLabel?.contains("Duplicates") == true)
    }
}
