package com.example.data.storage

import com.example.data.db.ScanSessionEntity
import com.example.domain.model.MediaCategory
import com.example.domain.usecase.StorageGrowthDiff
import kotlin.math.abs
import kotlin.math.roundToLong

enum class StorageHealthStatus {
    CRITICAL,   // < 7 days or < 5% free
    WARNING,    // < 30 days or < 15% free
    GOOD,       // 30 - 120 days
    EXCELLENT   // > 120 days or net shrinking/flat
}

enum class ForecastConfidence {
    ESTIMATE_SINGLE_SCAN,
    MEASURED_SHORT_SPAN,
    MEASURED_HIGH
}

data class CategoryTrendPoint(
    val category: String,
    val currentBytes: Long,
    val deltaBytes: Long,
    val shareOfMax: Float
)

data class StorageForecastResult(
    val dailyRateBytes: Long,
    val isNetGrowing: Boolean,
    val daysUntilFull: Long?,
    val projectedFullDateMs: Long?,
    val freePercent: Float,
    val healthStatus: StorageHealthStatus,
    val confidence: ForecastConfidence,
    val projected30DayUsageBytes: Long,
    val categoryTrends: List<CategoryTrendPoint>,
    val measurementSpanDays: Double
)

/**
 * Pure offline storage growth forecast & category trend engine.
 * Prefers real byte deltas from [StorageGrowthDiff] between snapshots; falls back to
 * [ScanSessionEntity] deltas or a transparent single-scan estimate when history is sparse.
 */
object StorageForecastEngine {
    private const val DAY_MS = 86_400_000.0
    private const val DEFAULT_MOBILE_GROWTH_BYTES_PER_DAY = 350_000_000L
    private const val MAX_REASONABLE_DAILY_BYTES = 10_000_000_000L
    private const val MAX_FORECAST_HORIZON_DAYS = 1825L // 5 years cap

    fun calculate(
        totalBytes: Long,
        freeBytes: Long,
        sessions: List<ScanSessionEntity>,
        storageDiff: StorageGrowthDiff? = null,
        categoryTotals: Map<MediaCategory, Long> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): StorageForecastResult {
        val safeTotal = totalBytes.coerceAtLeast(1L)
        val safeFree = freeBytes.coerceIn(0L, safeTotal)
        val freePct = safeFree.toFloat() / safeTotal.toFloat()
        val usedBytes = (safeTotal - safeFree).coerceAtLeast(0L)

        val completedSessions = sessions
            .filter { it.finishedAt != null && it.finishedAt > 0L }
            .sortedBy { it.startedAt }

        val dailyRate: Long
        val spanDays: Double
        val confidence: ForecastConfidence

        if (storageDiff != null && storageDiff.currentScanTimeMs > storageDiff.previousScanTimeMs) {
            spanDays = ((storageDiff.currentScanTimeMs - storageDiff.previousScanTimeMs) / DAY_MS)
                .coerceAtLeast(0.25)
            dailyRate = (storageDiff.netBytesDelta / spanDays)
                .roundToLong()
                .coerceIn(-MAX_REASONABLE_DAILY_BYTES, MAX_REASONABLE_DAILY_BYTES)
            confidence = if (spanDays >= 7.0) {
                ForecastConfidence.MEASURED_HIGH
            } else {
                ForecastConfidence.MEASURED_SHORT_SPAN
            }
        } else if (completedSessions.size >= 2) {
            val first = completedSessions.first()
            val last = completedSessions.last()
            spanDays = ((last.startedAt - first.startedAt) / DAY_MS).coerceAtLeast(0.25)
            val freed = completedSessions.sumOf { it.freedBytes }
            val netBytes = ((last.filesScanned - first.filesScanned) * 2_500_000L) - freed
            dailyRate = (netBytes / spanDays)
                .roundToLong()
                .coerceIn(-MAX_REASONABLE_DAILY_BYTES, MAX_REASONABLE_DAILY_BYTES)
            confidence = if (spanDays >= 7.0) {
                ForecastConfidence.MEASURED_HIGH
            } else {
                ForecastConfidence.MEASURED_SHORT_SPAN
            }
        } else {
            spanDays = 0.0
            dailyRate = DEFAULT_MOBILE_GROWTH_BYTES_PER_DAY
            confidence = ForecastConfidence.ESTIMATE_SINGLE_SCAN
        }

        val isGrowing = dailyRate > 0L
        val rawDaysUntilFull = if (isGrowing && safeFree > 0L) {
            (safeFree / dailyRate).coerceAtLeast(1L)
        } else null
        val daysUntilFull = rawDaysUntilFull?.takeIf { it <= MAX_FORECAST_HORIZON_DAYS }
        val projectedFullDateMs = daysUntilFull?.let { days ->
            nowMs + (days * 86_400_000L)
        }

        val health = when {
            freePct < 0.05f || (daysUntilFull != null && daysUntilFull < 7L) -> StorageHealthStatus.CRITICAL
            freePct < 0.15f || (daysUntilFull != null && daysUntilFull < 30L) -> StorageHealthStatus.WARNING
            daysUntilFull != null && daysUntilFull < 120L -> StorageHealthStatus.GOOD
            else -> StorageHealthStatus.EXCELLENT
        }

        val projected30Days = (usedBytes + (dailyRate * 30L)).coerceIn(0L, safeTotal)

        val categoryTrends = buildCategoryTrends(storageDiff, categoryTotals)

        return StorageForecastResult(
            dailyRateBytes = dailyRate,
            isNetGrowing = isGrowing,
            daysUntilFull = daysUntilFull,
            projectedFullDateMs = projectedFullDateMs,
            freePercent = freePct,
            healthStatus = health,
            confidence = confidence,
            projected30DayUsageBytes = projected30Days,
            categoryTrends = categoryTrends,
            measurementSpanDays = spanDays
        )
    }

    private fun buildCategoryTrends(
        storageDiff: StorageGrowthDiff?,
        categoryTotals: Map<MediaCategory, Long>
    ): List<CategoryTrendPoint> {
        if (storageDiff != null && storageDiff.categoryDeltas.isNotEmpty()) {
            val top = storageDiff.categoryDeltas
                .sortedByDescending { abs(it.deltaBytes) }
                .take(4)
            val maxAbs = top.maxOfOrNull { abs(it.deltaBytes) }?.coerceAtLeast(1L) ?: 1L
            return top.map { delta ->
                CategoryTrendPoint(
                    category = delta.category,
                    currentBytes = delta.currentBytes,
                    deltaBytes = delta.deltaBytes,
                    shareOfMax = (abs(delta.deltaBytes).toFloat() / maxAbs.toFloat()).coerceIn(0.08f, 1f)
                )
            }
        }
        val topFallback = categoryTotals.entries
            .filter { it.value > 0L }
            .sortedByDescending { it.value }
            .take(4)
        val maxVal = topFallback.maxOfOrNull { it.value }?.coerceAtLeast(1L) ?: 1L
        return topFallback.map { (cat, bytes) ->
            CategoryTrendPoint(
                category = cat.name,
                currentBytes = bytes,
                deltaBytes = 0L,
                shareOfMax = (bytes.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f)
            )
        }
    }
}
