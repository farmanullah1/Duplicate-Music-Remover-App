package com.example.data.settings

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Curated color tag presets for pinned favorite folders.
 */
enum class FolderColorTag(val label: String, val hex: Long) {
    TEAL("Teal", 0xFF0D9488),
    INDIGO("Indigo", 0xFF4F46E5),
    AMBER("Amber", 0xFFD97706),
    ROSE("Rose", 0xFFE11D48),
    EMERALD("Emerald", 0xFF059669),
    SLATE("Slate", 0xFF64748B);

    companion object {
        fun fromHex(hex: Long): FolderColorTag =
            entries.firstOrNull { it.hex == hex } ?: TEAL
    }
}

/**
 * User-pinned favorite folder with custom display label and color tag.
 * Stored as JSON in DataStore so Room schema stays at v9 with zero migrations.
 */
data class PinnedFolder(
    val path: String,
    val label: String,
    val colorHex: Long = FolderColorTag.TEAL.hex
) {
    companion object {
        const val MAX_PINNED_FOLDERS = 24

        fun encodeList(items: List<PinnedFolder>): String = JSONArray().apply {
            items.distinctBy { it.path }.take(MAX_PINNED_FOLDERS).forEach { folder ->
                put(
                    JSONObject().apply {
                        put("path", folder.path)
                        put("label", folder.label.trim().ifBlank { folder.path.substringAfterLast('/').ifBlank { "Folder" } })
                        put("colorHex", folder.colorHex)
                    }
                )
            }
        }.toString()

        fun decodeList(raw: String?): List<PinnedFolder> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val path = o.optString("path").trim()
                        if (path.isBlank()) continue
                        val fallbackLabel = path.substringAfterLast('/').ifBlank { path }
                        val label = o.optString("label").trim().ifBlank { fallbackLabel }.take(40)
                        val colorHex = if (o.has("colorHex")) o.optLong("colorHex", FolderColorTag.TEAL.hex) else FolderColorTag.TEAL.hex
                        add(PinnedFolder(path = path, label = label, colorHex = colorHex))
                    }
                }.distinctBy { it.path }.take(MAX_PINNED_FOLDERS)
            }.getOrDefault(emptyList())
        }
    }
}

/**
 * Saved custom named scan configuration that can be launched with one tap from Home.
 */
data class ScanPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val scanAudio: Boolean = true,
    val scanImages: Boolean = true,
    val scanVideos: Boolean = true,
    val scanDocuments: Boolean = true,
    val scanArchivesApks: Boolean = true,
    val minFileSizeKb: Int = 10,
    val skipHiddenFolders: Boolean = true,
    val lowPowerMode: Boolean = false
) {
    fun scopeSummary(): String {
        val parts = buildList {
            if (scanImages) add("Photos")
            if (scanVideos) add("Videos")
            if (scanAudio) add("Audio")
            if (scanDocuments) add("Docs")
            if (scanArchivesApks) add("APKs")
        }
        val categoriesLabel = if (parts.size == 5) "All media" else parts.ifEmpty { listOf("None") }.joinToString(", ")
        val powerSuffix = if (lowPowerMode) " · Eco" else ""
        return "$categoriesLabel · ≥${minFileSizeKb}KB$powerSuffix"
    }

    fun applyTo(settings: AppSettings): AppSettings = settings.copy(
        scanAudio = scanAudio,
        scanImages = scanImages,
        scanVideos = scanVideos,
        scanDocuments = scanDocuments,
        scanArchivesApks = scanArchivesApks,
        minFileSizeKb = minFileSizeKb.coerceIn(0, 102_400),
        skipHiddenFolders = skipHiddenFolders,
        lowPowerMode = lowPowerMode
    )

    companion object {
        const val MAX_PRESETS = 12

        fun encodeList(items: List<ScanPreset>): String = JSONArray().apply {
            items.distinctBy { it.id }.take(MAX_PRESETS).forEach { p ->
                put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name.trim().take(32))
                        put("scanAudio", p.scanAudio)
                        put("scanImages", p.scanImages)
                        put("scanVideos", p.scanVideos)
                        put("scanDocuments", p.scanDocuments)
                        put("scanArchivesApks", p.scanArchivesApks)
                        put("minFileSizeKb", p.minFileSizeKb.coerceIn(0, 102_400))
                        put("skipHiddenFolders", p.skipHiddenFolders)
                        put("lowPowerMode", p.lowPowerMode)
                    }
                )
            }
        }.toString()

        fun decodeList(raw: String?): List<ScanPreset> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val name = o.optString("name").trim().take(32)
                        if (name.isBlank()) continue
                        val id = o.optString("id").trim().ifBlank { "preset_$i" }
                        add(
                            ScanPreset(
                                id = id,
                                name = name,
                                scanAudio = o.optBoolean("scanAudio", true),
                                scanImages = o.optBoolean("scanImages", true),
                                scanVideos = o.optBoolean("scanVideos", true),
                                scanDocuments = o.optBoolean("scanDocuments", true),
                                scanArchivesApks = o.optBoolean("scanArchivesApks", true),
                                minFileSizeKb = o.optInt("minFileSizeKb", 10).coerceIn(0, 102_400),
                                skipHiddenFolders = o.optBoolean("skipHiddenFolders", true),
                                lowPowerMode = o.optBoolean("lowPowerMode", false)
                            )
                        )
                    }
                }.distinctBy { it.id }.take(MAX_PRESETS)
            }.getOrDefault(emptyList())
        }
    }
}

/**
 * Per-screen default sort and view mode preferences remembered across app restarts.
 */
data class ScreenSortMemory(
    val storageSort: String = "SIZE",
    val duplicatesSort: String = "WASTED_SIZE",
    val duplicatesGroupByFolder: Boolean = false,
    val junkSort: String = "SIZE",
    val photoAuditGridMode: Boolean = true
) {
    companion object {
        fun encode(memory: ScreenSortMemory): String = JSONObject().apply {
            put("storageSort", memory.storageSort)
            put("duplicatesSort", memory.duplicatesSort)
            put("duplicatesGroupByFolder", memory.duplicatesGroupByFolder)
            put("junkSort", memory.junkSort)
            put("photoAuditGridMode", memory.photoAuditGridMode)
        }.toString()

        fun decode(raw: String?): ScreenSortMemory {
            val d = ScreenSortMemory()
            if (raw.isNullOrBlank()) return d
            return runCatching {
                val o = JSONObject(raw)
                d.copy(
                    storageSort = o.optString("storageSort", d.storageSort).ifBlank { d.storageSort },
                    duplicatesSort = o.optString("duplicatesSort", d.duplicatesSort).ifBlank { d.duplicatesSort },
                    duplicatesGroupByFolder = o.optBoolean("duplicatesGroupByFolder", d.duplicatesGroupByFolder),
                    junkSort = o.optString("junkSort", d.junkSort).ifBlank { d.junkSort },
                    photoAuditGridMode = o.optBoolean("photoAuditGridMode", d.photoAuditGridMode)
                )
            }.getOrDefault(d)
        }
    }
}

/**
 * Reusable named media compression preset persisted as DataStore JSON (zero Room migration).
 */
data class CompressionPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val imageQuality: Int = 75,
    val videoPresetName: String = "HEVC_720P",
    val isBuiltIn: Boolean = false
) {
    fun summary(): String {
        val videoShort = when (videoPresetName) {
            "HEVC_1080P" -> "1080p"
            "HEVC_720P" -> "720p"
            "H264_720P" -> "H.264"
            "H264_480P" -> "480p"
            else -> videoPresetName.replace('_', ' ')
        }
        return "WebP ${imageQuality.coerceIn(30, 95)}% · $videoShort"
    }

    companion object {
        const val MAX_CUSTOM_PRESETS = 12

        val BUILT_IN_PRESETS: List<CompressionPreset> = listOf(
            CompressionPreset(
                id = "builtin_balanced",
                name = "Balanced",
                imageQuality = 75,
                videoPresetName = "HEVC_720P",
                isBuiltIn = true
            ),
            CompressionPreset(
                id = "builtin_social_hd",
                name = "Social HD",
                imageQuality = 85,
                videoPresetName = "HEVC_1080P",
                isBuiltIn = true
            ),
            CompressionPreset(
                id = "builtin_max_archive",
                name = "Max Savings",
                imageQuality = 60,
                videoPresetName = "H264_480P",
                isBuiltIn = true
            )
        )

        fun encodeList(items: List<CompressionPreset>): String = JSONArray().apply {
            items.filter { !it.isBuiltIn }.distinctBy { it.id }.take(MAX_CUSTOM_PRESETS).forEach { p ->
                put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name.trim().take(28))
                        put("imageQuality", p.imageQuality.coerceIn(30, 95))
                        put("videoPresetName", p.videoPresetName)
                    }
                )
            }
        }.toString()

        fun decodeList(raw: String?): List<CompressionPreset> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val name = o.optString("name").trim().take(28)
                        if (name.isBlank()) continue
                        val id = o.optString("id").trim().ifBlank { "cmp_preset_$i" }
                        add(
                            CompressionPreset(
                                id = id,
                                name = name,
                                imageQuality = o.optInt("imageQuality", 75).coerceIn(30, 95),
                                videoPresetName = o.optString("videoPresetName", "HEVC_720P").ifBlank { "HEVC_720P" },
                                isBuiltIn = false
                            )
                        )
                    }
                }.distinctBy { it.id }.take(MAX_CUSTOM_PRESETS)
            }.getOrDefault(emptyList())
        }
    }
}

