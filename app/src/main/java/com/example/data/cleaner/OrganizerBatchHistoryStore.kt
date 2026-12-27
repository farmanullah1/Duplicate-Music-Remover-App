package com.example.data.cleaner

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class OrganizerBatchRecord(
    val id: String,
    val timestampMs: Long,
    val targetLabel: String,
    val targetPath: String,
    val ruleName: String,
    val result: OrganizerExecutionResult
) {
    val movedCount: Int get() = result.appliedMoves.size
}

/**
 * Atomic JSON store keeping recent Safe Folder Organizer batches on disk so users can undo
 * multiple batches even after closing and reopening the app (zero Room schema migrations).
 */
class OrganizerBatchHistoryStore(private val storageFile: File) {

    fun loadBatches(): List<OrganizerBatchRecord> = runCatching {
        if (!storageFile.exists() || !storageFile.isFile) return emptyList()
        decodeList(storageFile.readText())
    }.getOrDefault(emptyList())

    fun saveBatch(record: OrganizerBatchRecord): List<OrganizerBatchRecord> {
        val current = loadBatches().filterNot { it.id == record.id }
        val updated = (listOf(record) + current).take(MAX_BATCHES)
        writeAtomic(encodeList(updated))
        return updated
    }

    fun removeBatch(batchId: String): List<OrganizerBatchRecord> {
        val updated = loadBatches().filterNot { it.id == batchId }
        writeAtomic(encodeList(updated))
        return updated
    }

    private fun writeAtomic(json: String) {
        runCatching {
            storageFile.parentFile?.mkdirs()
            val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(storageFile)) {
                storageFile.writeText(json)
                tmp.delete()
            }
        }
    }

    companion object {
        const val FILE_NAME = "folder_organizer_history.json"
        const val MAX_BATCHES = 20

        fun encodeList(records: List<OrganizerBatchRecord>): String {
            val arr = JSONArray()
            for (rec in records.take(MAX_BATCHES)) {
                val movesArr = JSONArray()
                rec.result.appliedMoves.forEach { move ->
                    movesArr.put(
                        JSONObject()
                            .put("src", move.sourcePath)
                            .put("dst", move.destinationPath)
                    )
                }
                val dirsArr = JSONArray()
                rec.result.createdDirs.forEach { dirsArr.put(it) }

                arr.put(
                    JSONObject()
                        .put("id", rec.id)
                        .put("ts", rec.timestampMs)
                        .put("targetLabel", rec.targetLabel)
                        .put("targetPath", rec.targetPath)
                        .put("ruleName", rec.ruleName)
                        .put("failedCount", rec.result.failedCount)
                        .put("moves", movesArr)
                        .put("dirs", dirsArr)
                )
            }
            return arr.toString()
        }

        fun decodeList(raw: String?): List<OrganizerBatchRecord> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<OrganizerBatchRecord>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val movesArr = o.optJSONArray("moves") ?: JSONArray()
                    val moves = buildList {
                        for (j in 0 until movesArr.length()) {
                            val mo = movesArr.optJSONObject(j) ?: continue
                            val src = mo.optString("src")
                            val dst = mo.optString("dst")
                            if (src.isNotBlank() && dst.isNotBlank()) {
                                add(OrganizerAppliedMove(sourcePath = src, destinationPath = dst))
                            }
                        }
                    }
                    if (moves.isEmpty()) continue
                    val dirsArr = o.optJSONArray("dirs") ?: JSONArray()
                    val dirs = buildList {
                        for (j in 0 until dirsArr.length()) {
                            val d = dirsArr.optString(j)
                            if (d.isNotBlank()) add(d)
                        }
                    }
                    out.add(
                        OrganizerBatchRecord(
                            id = id,
                            timestampMs = o.optLong("ts", 0L),
                            targetLabel = o.optString("targetLabel", "Folder"),
                            targetPath = o.optString("targetPath", ""),
                            ruleName = o.optString("ruleName", OrganizeRule.BY_TYPE.name),
                            result = OrganizerExecutionResult(
                                appliedMoves = moves,
                                createdDirs = dirs,
                                failedCount = o.optInt("failedCount", 0)
                            )
                        )
                    )
                }
                out
            }.getOrDefault(emptyList())
        }
    }
}
