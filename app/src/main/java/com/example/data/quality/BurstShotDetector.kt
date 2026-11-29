package com.example.data.quality

import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import kotlin.math.abs

data class BurstShotMember(
    val file: MediaFile,
    val qualityScore: Int,
    val sharpnessScore: Int,
    val isBestShot: Boolean,
    val badgeReason: String
)

data class BurstShotCluster(
    val burstGroupKey: String,
    val folderName: String,
    val bestShot: BurstShotMember,
    val candidatesToTrash: List<BurstShotMember>,
    val totalReclaimableBytes: Long
) {
    val allMembers: List<BurstShotMember> get() = listOf(bestShot) + candidatesToTrash
}

/**
 * Groups rapid-fire camera bursts (<= 4s capture window in the same folder or burst filename prefix)
 * and ranks each frame using [PhotoQualityAnalyzer] to pick the sharpest, well-exposed Best Shot.
 */
class BurstShotDetector(
    private val qualityScorer: (MediaFile) -> PhotoQualityScore? = { file ->
        PhotoQualityAnalyzer.analyzePath(file.path)
    }
) {
    /**
     * Computes deterministic burst keys (`path -> burstGroupKey`) across [images] so they can be
     * persisted during scanning or grouped on demand.
     */
    fun assignBurstKeys(
        images: List<MediaFile>,
        windowMs: Long = DEFAULT_BURST_WINDOW_MS
    ): Map<String, String> {
        val cameraImages = images.filter { it.category == MediaCategory.IMAGE }
            .filter { !it.name.startsWith("Screenshot", ignoreCase = true) }
        if (cameraImages.size < 2) return emptyMap()

        val result = HashMap<String, String>()
        val byFolder = cameraImages.groupBy { it.folder }
        for ((folder, folderFiles) in byFolder) {
            if (folderFiles.size < 2) continue
            val sorted = folderFiles.sortedWith(compareBy<MediaFile> { it.modifiedMs }.thenBy { it.name })

            var currentCluster = mutableListOf(sorted.first())
            fun flushCluster() {
                if (currentCluster.size >= 2) {
                    val key = buildBurstKey(folder, currentCluster.first().modifiedMs, currentCluster.size)
                    currentCluster.forEach { result[it.path] = key }
                }
            }

            for (idx in 1 until sorted.size) {
                val prev = sorted[idx - 1]
                val curr = sorted[idx]
                val timeDelta = abs(curr.modifiedMs - prev.modifiedMs)
                val burstPrefixMatch = hasSameBurstStem(prev.name, curr.name)
                if (timeDelta <= windowMs || burstPrefixMatch) {
                    currentCluster.add(curr)
                } else {
                    flushCluster()
                    currentCluster = mutableListOf(curr)
                }
            }
            flushCluster()
        }
        return result
    }

    fun detectClusters(
        images: List<MediaFile>,
        windowMs: Long = DEFAULT_BURST_WINDOW_MS
    ): List<BurstShotCluster> {
        val keysByPath = assignBurstKeys(images, windowMs)
        if (keysByPath.isEmpty()) return emptyList()

        val imageMap = images.associateBy { it.path }
        val clusters = ArrayList<BurstShotCluster>()

        keysByPath.entries
            .groupBy({ it.value }, { it.key })
            .forEach { (burstKey, paths) ->
                val members = paths.mapNotNull { imageMap[it] }
                if (members.size < 2) return@forEach

                val scored = members.map { file ->
                    val q = qualityScorer(file)
                    val score = q?.score ?: fallbackResolutionScore(file)
                    val sharpness = q?.sharpnessScore ?: score
                    Triple(file, score, sharpness to (q?.label ?: "Highest detail"))
                }.sortedWith(
                    compareByDescending<Triple<MediaFile, Int, Pair<Int, String>>> { it.second }
                        .thenByDescending { it.third.first }
                        .thenByDescending { (it.first.width ?: 0).toLong() * (it.first.height ?: 0).toLong() }
                        .thenByDescending { it.first.sizeBytes }
                )

                val winner = scored.first()
                val bestMember = BurstShotMember(
                    file = winner.first,
                    qualityScore = winner.second,
                    sharpnessScore = winner.third.first,
                    isBestShot = true,
                    badgeReason = "Best Shot · ${winner.third.second} (${winner.second}/100)"
                )
                val extras = scored.drop(1).map { item ->
                    BurstShotMember(
                        file = item.first,
                        qualityScore = item.second,
                        sharpnessScore = item.third.first,
                        isBestShot = false,
                        badgeReason = "${item.third.second} (${item.second}/100)"
                    )
                }
                val folderName = winner.first.folder.substringAfterLast('/').ifBlank { "Camera" }
                clusters.add(
                    BurstShotCluster(
                        burstGroupKey = burstKey,
                        folderName = folderName,
                        bestShot = bestMember,
                        candidatesToTrash = extras,
                        totalReclaimableBytes = extras.sumOf { it.file.sizeBytes }
                    )
                )
            }

        return clusters.sortedByDescending { it.totalReclaimableBytes }
    }

    private fun fallbackResolutionScore(file: MediaFile): Int {
        val mp = ((file.width ?: 0).toLong() * (file.height ?: 0).toLong()) / 1_000_000L
        val sizePart = (file.sizeBytes / 100_000L).coerceAtMost(40L).toInt()
        return (40 + mp.toInt().coerceAtMost(20) + sizePart).coerceIn(10, 95)
    }

    private fun hasSameBurstStem(nameA: String, nameB: String): Boolean {
        val burstRegex = Regex("(?i)(.*burst)[_-]?\\d+.*")
        val matchA = burstRegex.matchEntire(nameA.substringBeforeLast('.')) ?: return false
        val matchB = burstRegex.matchEntire(nameB.substringBeforeLast('.')) ?: return false
        return matchA.groupValues[1].equals(matchB.groupValues[1], ignoreCase = true)
    }

    private fun buildBurstKey(folder: String, firstModifiedMs: Long, count: Int): String =
        "burst_${folder.hashCode().toUInt().toString(16)}_${firstModifiedMs}_$count"

    companion object {
        const val DEFAULT_BURST_WINDOW_MS = 4_000L
    }
}
