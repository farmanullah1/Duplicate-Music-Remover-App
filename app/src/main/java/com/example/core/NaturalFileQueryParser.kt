package com.example.core

import com.example.domain.model.MediaCategory

/**
 * Structured representation of an offline natural-language file query.
 * Supports patterns like:
 * - "videos > 50mb"
 * - "pdf older than 30d"
 * - "images < 2mb"
 * - "screenshots this week"
 * - "apk", "zip", "large audio"
 */
data class ParsedFileQuery(
    val rawQuery: String,
    val textTokens: List<String> = emptyList(),
    val categories: Set<MediaCategory> = emptySet(),
    val extensions: Set<String> = emptySet(),
    val pathKeywords: Set<String> = emptySet(),
    val minBytes: Long? = null,
    val maxBytes: Long? = null,
    val minAgeDays: Int? = null,
    val maxAgeDays: Int? = null
) {
    val hasStructuredFilters: Boolean
        get() = categories.isNotEmpty() ||
            extensions.isNotEmpty() ||
            pathKeywords.isNotEmpty() ||
            minBytes != null ||
            maxBytes != null ||
            minAgeDays != null ||
            maxAgeDays != null

    val isEmpty: Boolean
        get() = textTokens.isEmpty() && !hasStructuredFilters

    fun chipLabels(): List<String> = buildList {
        categories.forEach { cat ->
            add(
                when (cat) {
                    MediaCategory.VIDEO -> "Video"
                    MediaCategory.IMAGE -> "Images"
                    MediaCategory.AUDIO -> "Audio"
                    MediaCategory.DOCUMENT -> "Docs"
                    MediaCategory.APK -> "APK"
                    MediaCategory.ARCHIVE -> "Archives"
                    MediaCategory.OTHER -> "Other"
                }
            )
        }
        extensions.forEach { ext -> add(".${ext.uppercase()}") }
        pathKeywords.forEach { kw -> add(kw.replaceFirstChar { it.uppercase() }) }
        minBytes?.let { add("> ${Formatters.formatBytes(it)}") }
        maxBytes?.let { add("< ${Formatters.formatBytes(it)}") }
        minAgeDays?.let { add("Older than ${it}d") }
        maxAgeDays?.let {
            if (it == 0) add("Today")
            else if (it == 7) add("This week")
            else if (it == 30) add("This month")
            else add("Last ${it}d")
        }
    }

    fun matches(
        name: String,
        path: String,
        sizeBytes: Long,
        modifiedMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        categoryHint: MediaCategory? = null
    ): Boolean {
        if (isEmpty) return true
        val lowerName = name.lowercase()
        val lowerPath = path.lowercase()
        val ext = lowerName.substringAfterLast('.', "").takeIf { lowerName.contains('.') }.orEmpty()

        if (minBytes != null && sizeBytes < minBytes) return false
        if (maxBytes != null && sizeBytes > maxBytes) return false

        if (minAgeDays != null) {
            if (modifiedMs <= 0L) return false
            val ageMs = (nowMs - modifiedMs).coerceAtLeast(0L)
            if (ageMs < minAgeDays.toLong() * MS_PER_DAY) return false
        }
        if (maxAgeDays != null) {
            if (modifiedMs <= 0L) return false
            val ageMs = (nowMs - modifiedMs).coerceAtLeast(0L)
            val limitDays = if (maxAgeDays == 0) 1L else maxAgeDays.toLong()
            if (ageMs > limitDays * MS_PER_DAY) return false
        }

        if (categories.isNotEmpty()) {
            val resolvedCat = categoryHint ?: NaturalFileQueryParser.inferCategoryFromExtension(ext)
            if (resolvedCat !in categories) return false
        }

        if (extensions.isNotEmpty() && ext !in extensions) return false

        if (pathKeywords.isNotEmpty()) {
            val hit = pathKeywords.any { kw -> lowerPath.contains(kw) || lowerName.contains(kw) }
            if (!hit) return false
        }

        if (textTokens.isNotEmpty()) {
            val allMatch = textTokens.all { tok -> lowerName.contains(tok) || lowerPath.contains(tok) }
            if (!allMatch) return false
        }

        return true
    }

    private companion object {
        const val MS_PER_DAY = 86_400_000L
    }
}

object NaturalFileQueryParser {

    private val SIZE_COMPARE_REGEX = Regex(
        """(>=|<=|>|<|over|above|under|below)\s*(\d+(?:\.\d+)?)\s*(b|kb|mb|gb)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SIZE_PLUS_REGEX = Regex(
        """\b(\d+(?:\.\d+)?)\s*(kb|mb|gb)\s*\+""",
        RegexOption.IGNORE_CASE
    )
    private val OLDER_THAN_REGEX = Regex(
        """(?:older\s+than|older|before)\s+(\d+)\s*(d|day|days|w|week|weeks|m|mo|month|months|y|year|years)\b""",
        RegexOption.IGNORE_CASE
    )
    private val NEWER_THAN_REGEX = Regex(
        """(?:newer\s+than|last|past|within)\s+(\d+)\s*(d|day|days|w|week|weeks|m|mo|month|months|y|year|years)\b""",
        RegexOption.IGNORE_CASE
    )
    private val PHRASE_PATTERNS = listOf(
        Regex("""\bthis\s+week\b""", RegexOption.IGNORE_CASE) to 7,
        Regex("""\bthis\s+month\b""", RegexOption.IGNORE_CASE) to 30,
        Regex("""\bthis\s+year\b""", RegexOption.IGNORE_CASE) to 365,
        Regex("""\btoday\b""", RegexOption.IGNORE_CASE) to 0,
        Regex("""\brecent\b""", RegexOption.IGNORE_CASE) to 7
    )

    private val VIDEO_EXTS = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "wmv", "m4v")
    private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "raw", "dng")
    private val AUDIO_EXTS = setOf("mp3", "wav", "flac", "aac", "m4a", "ogg", "opus", "wma", "amr")
    private val DOC_EXTS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "rtf")
    private val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2")
    private val KNOWN_EXTENSIONS = VIDEO_EXTS + IMAGE_EXTS + AUDIO_EXTS + DOC_EXTS + ARCHIVE_EXTS + setOf("apk", "apks", "xapk")

    private val STOP_WORDS = setOf("files", "file", "show", "find", "me", "the", "with", "in", "and", "of", "than")

    fun inferCategoryFromExtension(ext: String): MediaCategory = when (ext.lowercase()) {
        in VIDEO_EXTS -> MediaCategory.VIDEO
        in IMAGE_EXTS -> MediaCategory.IMAGE
        in AUDIO_EXTS -> MediaCategory.AUDIO
        in DOC_EXTS -> MediaCategory.DOCUMENT
        "apk", "apks", "xapk" -> MediaCategory.APK
        in ARCHIVE_EXTS -> MediaCategory.ARCHIVE
        else -> MediaCategory.OTHER
    }

    fun parse(rawQuery: String): ParsedFileQuery {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return ParsedFileQuery(rawQuery = "")

        var working = trimmed
        var minBytes: Long? = null
        var maxBytes: Long? = null
        var minAgeDays: Int? = null
        var maxAgeDays: Int? = null
        val categories = linkedSetOf<MediaCategory>()
        val extensions = linkedSetOf<String>()
        val pathKeywords = linkedSetOf<String>()

        SIZE_COMPARE_REGEX.findAll(working).toList().forEach { m ->
            val op = m.groupValues[1].lowercase()
            val value = m.groupValues[2].toDoubleOrNull() ?: return@forEach
            val bytes = toBytes(value, m.groupValues[3])
            when (op) {
                ">", ">=", "over", "above" -> minBytes = maxOf(minBytes ?: 0L, bytes)
                "<", "<=", "under", "below" -> maxBytes = if (maxBytes == null) bytes else minOf(maxBytes!!, bytes)
            }
            working = working.replace(m.value, " ")
        }

        SIZE_PLUS_REGEX.findAll(working).toList().forEach { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return@forEach
            val bytes = toBytes(value, m.groupValues[2])
            minBytes = maxOf(minBytes ?: 0L, bytes)
            working = working.replace(m.value, " ")
        }

        OLDER_THAN_REGEX.findAll(working).toList().forEach { m ->
            val count = m.groupValues[1].toIntOrNull() ?: return@forEach
            val days = toDays(count, m.groupValues[2])
            minAgeDays = maxOf(minAgeDays ?: 0, days)
            working = working.replace(m.value, " ")
        }

        NEWER_THAN_REGEX.findAll(working).toList().forEach { m ->
            val count = m.groupValues[1].toIntOrNull() ?: return@forEach
            val days = toDays(count, m.groupValues[2])
            maxAgeDays = if (maxAgeDays == null) days else minOf(maxAgeDays!!, days)
            working = working.replace(m.value, " ")
        }

        PHRASE_PATTERNS.forEach { (regex, days) ->
            if (regex.containsMatchIn(working)) {
                maxAgeDays = if (maxAgeDays == null) days else minOf(maxAgeDays!!, days)
                working = working.replace(regex, " ")
            }
        }

        val textTokens = mutableListOf<String>()
        working.split(Regex("""[\s,;]+"""))
            .map { it.trim().trimStart('.').lowercase() }
            .filter { it.isNotBlank() }
            .forEach { tok ->
                when (tok) {
                    "video", "videos", "movie", "movies", "clip", "clips" -> categories += MediaCategory.VIDEO
                    "image", "images", "photo", "photos", "pic", "pics", "picture", "pictures" -> categories += MediaCategory.IMAGE
                    "audio", "music", "song", "songs", "track", "tracks", "recording", "recordings" -> categories += MediaCategory.AUDIO
                    "doc", "docs", "document", "documents" -> categories += MediaCategory.DOCUMENT
                    "archive", "archives" -> categories += MediaCategory.ARCHIVE
                    "apk", "apks", "installer", "installers" -> categories += MediaCategory.APK
                    "screenshot", "screenshots" -> pathKeywords += "screenshot"
                    "download", "downloads" -> pathKeywords += "download"
                    "whatsapp" -> pathKeywords += "whatsapp"
                    "telegram" -> pathKeywords += "telegram"
                    "large", "big", "huge" -> minBytes = maxOf(minBytes ?: 0L, 50L * 1_000_000L)
                    "tiny", "small" -> maxBytes = if (maxBytes == null) 1_000_000L else minOf(maxBytes!!, 1_000_000L)
                    "old", "stale" -> minAgeDays = maxOf(minAgeDays ?: 0, 90)
                    in KNOWN_EXTENSIONS -> extensions += tok
                    in STOP_WORDS -> Unit
                    else -> textTokens += tok
                }
            }

        return ParsedFileQuery(
            rawQuery = trimmed,
            textTokens = textTokens,
            categories = categories,
            extensions = extensions,
            pathKeywords = pathKeywords,
            minBytes = minBytes,
            maxBytes = maxBytes,
            minAgeDays = minAgeDays,
            maxAgeDays = maxAgeDays
        )
    }

    private fun toBytes(value: Double, unit: String): Long {
        val multiplier = when (unit.lowercase()) {
            "b" -> 1.0
            "kb" -> 1_000.0
            "mb" -> 1_000_000.0
            "gb" -> 1_000_000_000.0
            else -> 1.0
        }
        return (value * multiplier).toLong().coerceAtLeast(0L)
    }

    private fun toDays(count: Int, unit: String): Int {
        val mult = when (unit.lowercase()) {
            "d", "day", "days" -> 1
            "w", "week", "weeks" -> 7
            "m", "mo", "month", "months" -> 30
            "y", "year", "years" -> 365
            else -> 1
        }
        return (count * mult).coerceIn(0, 36_500)
    }
}
