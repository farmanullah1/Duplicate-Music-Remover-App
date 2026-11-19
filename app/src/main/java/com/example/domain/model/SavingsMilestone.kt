package com.example.domain.model

enum class SavingsMilestone(
    val id: String,
    val title: String,
    val subtitle: String,
    val thresholdBytes: Long
) {
    FIRST_SPARK(
        id = "spark_100mb",
        title = "First Spark",
        subtitle = "Cleared your first 100 MB of clutter",
        thresholdBytes = 100L * 1024L * 1024L
    ),
    CLUTTER_BUSTER(
        id = "buster_500mb",
        title = "Clutter Buster",
        subtitle = "Half a gigabyte reclaimed safely",
        thresholdBytes = 500L * 1024L * 1024L
    ),
    SPACE_SAVER(
        id = "saver_1gb",
        title = "Space Saver",
        subtitle = "1 GB of breathing room restored",
        thresholdBytes = 1024L * 1024L * 1024L
    ),
    STORAGE_PRO(
        id = "pro_5gb",
        title = "Storage Pro",
        subtitle = "5 GB cleaned without losing originals",
        thresholdBytes = 5L * 1024L * 1024L * 1024L
    ),
    VAULT_MASTER(
        id = "master_15gb",
        title = "Storage Architect",
        subtitle = "15 GB reclaimed across media & caches",
        thresholdBytes = 15L * 1024L * 1024L * 1024L
    ),
    ZEN_MASTER(
        id = "zen_50gb",
        title = "Zen Organizer",
        subtitle = "50 GB lifetime storage mastery",
        thresholdBytes = 50L * 1024L * 1024L * 1024L
    )
}

data class MilestoneProgress(
    val unlocked: List<SavingsMilestone>,
    val current: SavingsMilestone?,
    val next: SavingsMilestone?,
    val progressFraction: Float,
    val remainingToNextBytes: Long
)

object SavingsMilestones {

    fun evaluate(totalFreedBytes: Long): MilestoneProgress {
        val sorted = SavingsMilestone.entries.sortedBy { it.thresholdBytes }
        val unlocked = sorted.filter { totalFreedBytes >= it.thresholdBytes }
        val current = unlocked.lastOrNull()
        val next = sorted.firstOrNull { totalFreedBytes < it.thresholdBytes }

        val fraction = if (next == null) {
            1f
        } else {
            val prevThreshold = current?.thresholdBytes ?: 0L
            val span = (next.thresholdBytes - prevThreshold).coerceAtLeast(1L)
            ((totalFreedBytes - prevThreshold).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = if (next == null) 0L else (next.thresholdBytes - totalFreedBytes).coerceAtLeast(0L)

        return MilestoneProgress(
            unlocked = unlocked,
            current = current,
            next = next,
            progressFraction = fraction,
            remainingToNextBytes = remaining
        )
    }

    fun newlyUnlocked(totalFreedBytes: Long, alreadyCelebratedIds: Set<String>): List<SavingsMilestone> =
        SavingsMilestone.entries.filter {
            totalFreedBytes >= it.thresholdBytes && it.id !in alreadyCelebratedIds
        }
}
