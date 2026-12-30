package com.example.ui.search

import androidx.annotation.StringRes
import com.example.R
import com.example.data.db.CleanupHistoryEntity
import com.example.data.db.DuplicateGroupEntity
import com.example.data.db.ScannedFileEntity
import com.example.data.db.ScreenshotOcrEntity
import com.example.data.db.SmartRuleEntity
import com.example.ui.nav.Route

enum class SpotlightFilter(@StringRes val labelRes: Int) {
    ALL(R.string.w23_spotlight_filter_all),
    TOOLS(R.string.w23_spotlight_filter_tools),
    FILES(R.string.w23_spotlight_filter_files),
    DUPLICATES(R.string.w23_spotlight_filter_dups),
    SCREENSHOTS(R.string.w23_spotlight_filter_ocr),
    HISTORY(R.string.w23_spotlight_filter_history),
    RULES(R.string.w23_spotlight_filter_rules)
}

data class SpotlightToolEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val route: Route
)

data class SpotlightResults(
    val query: String = "",
    val tools: List<SpotlightToolEntry> = emptyList(),
    val files: List<ScannedFileEntity> = emptyList(),
    val duplicates: List<DuplicateGroupEntity> = emptyList(),
    val screenshots: List<ScreenshotOcrEntity> = emptyList(),
    val history: List<CleanupHistoryEntity> = emptyList(),
    val rules: List<SmartRuleEntity> = emptyList()
) {
    val isEmpty: Boolean
        get() = tools.isEmpty() && files.isEmpty() && duplicates.isEmpty() &&
            screenshots.isEmpty() && history.isEmpty() && rules.isEmpty()
}

object SpotlightCatalog {
    val tools: List<SpotlightToolEntry> = listOf(
        SpotlightToolEntry("duplicates", "Duplicate Finder", "Exact, similar photos, audio & docs", "dup copy clone hash repeat", Route.Duplicates),
        SpotlightToolEntry("screenshot_hub", "Screenshot Hub", "Receipts, OTPs, docs & OCR search", "screenshot ocr receipt otp bill capture", Route.ScreenshotHub),
        SpotlightToolEntry("media_analyzer", "Media Analyzer", "High-bitrate videos & voice notes", "bitrate video heavy voice note audio whatsapp", Route.MediaAnalyzer),
        SpotlightToolEntry("compressor", "Media Compressor", "Shrink photos & transcode videos", "compress shrink resize hevc mb email whatsapp", Route.Compressor),
        SpotlightToolEntry("photo_audit", "Photo Audit", "Blurry shots, bursts & dark photos", "blur dark burst photo camera quality", Route.PhotoAudit),
        SpotlightToolEntry("junk", "Junk & Large Files", "Temp caches, empty folders & big files", "junk cache temp clean empty large big", Route.Junk),
        SpotlightToolEntry("social_cleaner", "Social Media Cleaner", "WhatsApp, Telegram & forwards", "whatsapp telegram social status sticker forward", Route.SocialCleaner),
        SpotlightToolEntry("quick_folders", "Quick Folders", "Downloads, Screenshots & Recordings", "downloads recordings documents old folder", Route.QuickFolders),
        SpotlightToolEntry("apk_inspector", "APK & Cache Inspector", "Installers & app cache watch", "apk installer app cache footprint storage stats", Route.ApkInspector),
        SpotlightToolEntry("corrupt_media", "Corrupt Media", "Detect broken photos, audio & video", "corrupt broken damaged unreadable", Route.CorruptMedia),
        SpotlightToolEntry("folder_organizer", "Folder Organizer", "Auto-sort loose files safely", "organize sort tidy move", Route.FolderOrganizer),
        SpotlightToolEntry("exif_cleaner", "EXIF Privacy Cleaner", "Strip GPS & camera metadata", "exif gps location metadata privacy strip", Route.ExifCleaner),
        SpotlightToolEntry("private_vault", "Private Vault", "AES-256-GCM encrypted safe", "vault private lock encrypt secret pin biometric", Route.PrivateVault),
        SpotlightToolEntry("recycle_bin", "Recycle Bin", "Restore trash or shred securely", "trash recycle bin restore undo shred delete", Route.RecycleBin),
        SpotlightToolEntry("cleanup_history", "Cleanup History", "Report card, heatmap & undo rollback", "history log report card pdf csv heatmap streak undo", Route.CleanupHistory),
        SpotlightToolEntry("smart_rules", "Smart Clean Rules", "Automated rules & charging guard", "rules auto schedule charging weekly digest", Route.SmartRules),
        SpotlightToolEntry("sound_studio", "Sound Studio", "Offline ringtone & loop synthesizer", "music audio ringtone sound synth studio wav", Route.AiMusicStudio),
        SpotlightToolEntry("storage", "Storage Analytics", "Treemap, breakdown & file explorer", "storage treemap donut forecast explorer", Route.Storage),
        SpotlightToolEntry("settings", "Settings", "Theme, language, goals & diagnostics", "settings theme language hindi spanish dark light palette goal", Route.Settings)
    )

    fun matchTools(query: String, limit: Int = 8): List<SpotlightToolEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return tools.take(limit)
        return tools
            .mapNotNull { entry ->
                val titleLower = entry.title.lowercase()
                val score = when {
                    titleLower.startsWith(q) -> 3
                    titleLower.contains(q) -> 2
                    entry.subtitle.lowercase().contains(q) || entry.keywords.lowercase().contains(q) -> 1
                    else -> 0
                }
                if (score > 0) entry to score else null
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun matchDuplicates(
        query: String,
        groups: List<DuplicateGroupEntity>,
        limit: Int = 6
    ): List<DuplicateGroupEntity> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return groups.filter { g ->
            g.category.lowercase().contains(q) ||
                g.matchType.lowercase().contains(q) ||
                "dup".contains(q) ||
                "duplicate".contains(q)
        }.take(limit)
    }

    fun matchHistory(
        query: String,
        entries: List<CleanupHistoryEntity>,
        limit: Int = 6
    ): List<CleanupHistoryEntity> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return entries.filter { h ->
            h.summaryTitle.lowercase().contains(q) ||
                h.toolSource.lowercase().contains(q) ||
                h.sampleNames.lowercase().contains(q)
        }.take(limit)
    }

    fun matchRules(
        query: String,
        rules: List<SmartRuleEntity>,
        limit: Int = 6
    ): List<SmartRuleEntity> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return rules.filter { r ->
            r.name.lowercase().contains(q) ||
                r.sourceType.lowercase().contains(q) ||
                r.nameContains.lowercase().contains(q)
        }.take(limit)
    }

    fun extractSnippet(fullText: String, query: String, maxChars: Int = 90): String {
        val clean = fullText.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return ""
        val q = query.trim()
        if (q.isEmpty()) return clean.take(maxChars)
        val idx = clean.indexOf(q, ignoreCase = true)
        if (idx < 0) return clean.take(maxChars)
        val start = (idx - 24).coerceAtLeast(0)
        val end = (idx + q.length + 52).coerceAtMost(clean.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < clean.length) "…" else ""
        return "$prefix${clean.substring(start, end)}$suffix"
    }
}
