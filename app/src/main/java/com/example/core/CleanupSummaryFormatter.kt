package com.example.core

/**
 * Produces honest, single-line cleanup recovery summaries that clearly distinguish
 * Recycle Bin staged items (recoverable), permanently freed items, skipped/protected
 * items, duplicate keepers preserved, and failures.
 */
object CleanupSummaryFormatter {

    data class Counts(
        val stagedToTrash: Int = 0,
        val permanentlyFreed: Int = 0,
        val skippedProtected: Int = 0,
        val skippedKeepers: Int = 0,
        val failed: Int = 0,
        val bytesProcessed: Long = 0L,
        val isDuplicateOperation: Boolean = false
    )

    fun format(
        counts: Counts,
        singleLabel: String? = null,
        firstFailure: String? = null
    ): String {
        if (counts.isDuplicateOperation) {
            return "Cleanup request already processed"
        }

        val totalProcessed = counts.stagedToTrash + counts.permanentlyFreed
        val formattedBytes = if (counts.bytesProcessed > 0L) {
            " (${Formatters.formatBytes(counts.bytesProcessed)})"
        } else {
            ""
        }

        if (totalProcessed > 0) {
            val base = when {
                counts.stagedToTrash > 0 && counts.permanentlyFreed == 0 -> {
                    if (singleLabel != null && counts.stagedToTrash == 1) {
                        "Moved $singleLabel to Recycle Bin$formattedBytes"
                    } else {
                        "Staged ${counts.stagedToTrash} item(s) to Recycle Bin$formattedBytes"
                    }
                }
                counts.permanentlyFreed > 0 && counts.stagedToTrash == 0 -> {
                    if (singleLabel != null && counts.permanentlyFreed == 1) {
                        "Permanently freed $singleLabel$formattedBytes"
                    } else {
                        "Permanently freed ${counts.permanentlyFreed} item(s)$formattedBytes"
                    }
                }
                else -> {
                    "Staged ${counts.stagedToTrash} to Recycle Bin, freed ${counts.permanentlyFreed}$formattedBytes"
                }
            }
            val notes = buildNotes(counts)
            return if (notes.isEmpty()) base else "$base · ${notes.joinToString(", ")}"
        }

        return when {
            counts.skippedProtected > 0 ->
                "Blocked: ${counts.skippedProtected} item(s) in protected folders"
            counts.skippedKeepers > 0 ->
                "Kept at least one copy in a duplicate group"
            !firstFailure.isNullOrBlank() ->
                firstFailure
            counts.failed > 0 ->
                "${counts.failed} item(s) could not be cleaned"
            else ->
                "No items were moved or deleted"
        }
    }

    private fun buildNotes(counts: Counts): List<String> = buildList {
        if (counts.skippedProtected > 0) add("${counts.skippedProtected} protected skipped")
        if (counts.skippedKeepers > 0) add("${counts.skippedKeepers} keeper(s) kept")
        if (counts.failed > 0) add("${counts.failed} failed")
    }
}
