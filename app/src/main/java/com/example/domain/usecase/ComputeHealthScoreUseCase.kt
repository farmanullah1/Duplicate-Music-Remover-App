package com.example.domain.usecase

import com.example.core.Formatters
import com.example.data.db.ScanSessionEntity
import com.example.data.repository.HomeStats
import com.example.ui.nav.Route

enum class HealthFactorSeverity { GOOD, INFO, WARN, CRITICAL }

data class HealthFactor(
    val id: String,
    val title: String,
    val detail: String,
    val penaltyPoints: Int,
    val severity: HealthFactorSeverity,
    val targetRoute: Route? = null
)

enum class HealthGrade(val label: String) {
    OPTIMAL("Optimal"),
    HEALTHY("Healthy"),
    NEEDS_CLEAN("Needs Clean"),
    LOW_SPACE("Low Space")
}

data class HealthBreakdown(
    val score: Int,
    val grade: HealthGrade,
    val usedPercent: Int,
    val freeBytes: Long,
    val totalBytes: Long,
    val reclaimableBytes: Long,
    val factors: List<HealthFactor>,
    val topIssueLabel: String?,
    val topIssueRoute: Route?
)

class ComputeHealthScoreUseCase {

    fun compute(
        stats: HomeStats?,
        history: List<ScanSessionEntity> = emptyList()
    ): HealthBreakdown {
        val total = (stats?.totalBytes ?: 1L).coerceAtLeast(1L)
        val free = (stats?.freeBytes ?: 0L).coerceAtLeast(0L)
        val used = (total - free).coerceAtLeast(0L)
        val usedPercent = ((used.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
        val reclaimable = (stats?.reclaimableBytes ?: 0L).coerceAtLeast(0L)
        val openGroups = stats?.openGroups ?: 0
        val trashBytes = (stats?.trashBytes ?: 0L).coerceAtLeast(0L)
        val trashCount = stats?.trashCount ?: 0
        val latestJunk = history.firstOrNull()?.junkBytes ?: 0L
        val lastScanAt = stats?.lastScanAt

        val factors = mutableListOf<HealthFactor>()

        // 1. Free Space Headroom
        val freePenalty = when {
            usedPercent >= 95 -> 45
            usedPercent >= 88 -> 32
            usedPercent >= 78 -> 18
            usedPercent >= 65 -> 8
            else -> 0
        }
        val freeSeverity = when {
            freePenalty >= 32 -> HealthFactorSeverity.CRITICAL
            freePenalty > 0 -> HealthFactorSeverity.WARN
            else -> HealthFactorSeverity.GOOD
        }
        factors += HealthFactor(
            id = "free_space",
            title = "Free Space Headroom",
            detail = "${100 - usedPercent}% free (${Formatters.formatBytes(free)})",
            penaltyPoints = freePenalty,
            severity = freeSeverity,
            targetRoute = if (freePenalty > 0) Route.Storage else null
        )

        // 2. Duplicate Bloat
        val dupRatio = (reclaimable.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        val dupPenalty = when {
            reclaimable <= 0L -> 0
            dupRatio >= 0.15f -> 28
            dupRatio >= 0.05f -> 18
            openGroups >= 5 -> 12
            else -> 6
        }
        factors += HealthFactor(
            id = "duplicates",
            title = "Duplicate Files",
            detail = if (openGroups > 0) {
                "$openGroups set(s) · ${Formatters.formatBytes(reclaimable)} reclaimable"
            } else {
                "No unresolved duplicate sets"
            },
            penaltyPoints = dupPenalty,
            severity = when {
                dupPenalty >= 18 -> HealthFactorSeverity.CRITICAL
                dupPenalty > 0 -> HealthFactorSeverity.WARN
                else -> HealthFactorSeverity.GOOD
            },
            targetRoute = if (openGroups > 0) Route.Duplicates else null
        )

        // 3. Recycle Bin Staging
        val trashPenalty = when {
            trashBytes >= 1_500_000_000L -> 12
            trashBytes >= 300_000_000L -> 6
            else -> 0
        }
        factors += HealthFactor(
            id = "recycle_bin",
            title = "Recycle Bin Staging",
            detail = if (trashCount > 0) {
                "$trashCount item(s) · ${Formatters.formatBytes(trashBytes)} waiting"
            } else {
                "Recycle Bin is clear"
            },
            penaltyPoints = trashPenalty,
            severity = if (trashPenalty > 0) HealthFactorSeverity.WARN else HealthFactorSeverity.GOOD,
            targetRoute = if (trashCount > 0) Route.RecycleBin else null
        )

        // 4. Scan Freshness / Quick Junk
        val now = System.currentTimeMillis()
        val daysSinceScan = if (lastScanAt != null && lastScanAt > 0L) {
            ((now - lastScanAt) / (1000L * 60 * 60 * 24)).toInt()
        } else 999

        val freshnessPenalty = when {
            lastScanAt == null -> 15
            daysSinceScan >= 14 -> 10
            latestJunk >= 250_000_000L -> 8
            else -> 0
        }
        val freshnessDetail = when {
            lastScanAt == null -> "No scan recorded yet"
            daysSinceScan == 0 -> "Scanned today"
            daysSinceScan == 1 -> "Scanned yesterday"
            else -> "Last scan $daysSinceScan days ago"
        }
        factors += HealthFactor(
            id = "freshness",
            title = "Scan Freshness & Junk",
            detail = freshnessDetail,
            penaltyPoints = freshnessPenalty,
            severity = when {
                lastScanAt == null -> HealthFactorSeverity.INFO
                freshnessPenalty > 0 -> HealthFactorSeverity.WARN
                else -> HealthFactorSeverity.GOOD
            },
            targetRoute = if (latestJunk > 0L) Route.Junk else Route.QuickFolders
        )

        val totalPenalty = factors.sumOf { it.penaltyPoints }
        val score = (100 - totalPenalty).coerceIn(10, 100)
        val grade = when {
            score >= 85 -> HealthGrade.OPTIMAL
            score >= 68 -> HealthGrade.HEALTHY
            score >= 48 -> HealthGrade.NEEDS_CLEAN
            else -> HealthGrade.LOW_SPACE
        }

        val worst = factors.filter { it.penaltyPoints > 0 && it.targetRoute != null }
            .maxByOrNull { it.penaltyPoints }
        val topIssueLabel = when (worst?.id) {
            "duplicates" -> "Clean ${Formatters.formatBytes(reclaimable)} Duplicates"
            "recycle_bin" -> "Review Recycle Bin (${Formatters.formatBytes(trashBytes)})"
            "free_space" -> "Analyze Heavy Folders"
            "freshness" -> if (latestJunk > 0L) "Clear Junk Clutter" else "Inspect Quick Folders"
            else -> null
        }

        return HealthBreakdown(
            score = score,
            grade = grade,
            usedPercent = usedPercent,
            freeBytes = free,
            totalBytes = total,
            reclaimableBytes = reclaimable,
            factors = factors,
            topIssueLabel = topIssueLabel,
            topIssueRoute = worst?.targetRoute
        )
    }
}
