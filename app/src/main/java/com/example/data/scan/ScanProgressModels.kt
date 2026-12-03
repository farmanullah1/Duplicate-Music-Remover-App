package com.example.data.scan

import kotlinx.coroutines.flow.MutableStateFlow


enum class ScanPhase { ENUMERATING, READING_INFO, HASHING, COMPARING, SAVING, DONE }

enum class ScanProfile(
    val label: String,
    val scopeBadge: String,
    val description: String
) {
    FULL(
        label = "Standard",
        scopeBadge = "All enabled · Delta-sync",
        description = "Exact + near-duplicate checks across all enabled categories"
    ),
    QUICK(
        label = "Quick",
        scopeBadge = "Fastest · Exact SHA-256 only",
        description = "Uses delta-sync cache and checks exact file hashes only"
    ),
    MEDIA_ONLY(
        label = "Media",
        scopeBadge = "Photos, videos & audio",
        description = "Focuses on Photos, Videos & Audio exact and similar matches"
    ),
    DUPLICATES_FAST(
        label = "Exact Copies",
        scopeBadge = "All folders · Byte-identical",
        description = "Skips heavy perceptual/document similarity and checks byte-identical files"
    ),
    DEEP_AUDIT(
        label = "Deep Audit",
        scopeBadge = "Bypass cache · Full analyzers",
        description = "Forces full disk traversal plus perceptual, burst & document analysis"
    )
}

data class ScanProgress(
    val phase: ScanPhase = ScanPhase.ENUMERATING,
    val processed: Int = 0,
    val total: Int = 0,
    val currentPath: String = "",
    val groupsFound: Int = 0,
    val etaSeconds: Long? = null,
    val unreadable: Int = 0,
    val throttleLabel: String? = null
)

sealed interface ScanState {
    data object Idle : ScanState
    data class Running(val progress: ScanProgress) : ScanState
    data class Finished(
        val groups: Int,
        val reclaimableBytes: Long,
        val filesScanned: Int,
        val unreadable: Int
    ) : ScanState
    data class Failed(val message: String) : ScanState
}

object ScanStateHolder {
    val state = MutableStateFlow<ScanState>(ScanState.Idle)
}

data class ScanSummary(
    val filesScanned: Int,
    val groupsFound: Int,
    val reclaimableBytes: Long,
    val unreadableFiles: Int,
    val corruptFilesCount: Int = 0,
    val skippedUnchangedFolders: Int = 0,
    val resumedFromCheckpoint: Boolean = false
)
