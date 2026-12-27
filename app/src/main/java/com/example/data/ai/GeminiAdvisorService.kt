package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import java.io.File
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.data.settings.SettingsRepository
import com.example.domain.model.MediaFile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.ConnectException
import java.net.UnknownHostException

enum class AdvisorTargetTool {
    SMART_CLEAN,
    DUPLICATES,
    JUNK,
    QUICK_FOLDERS,
    APK_INSPECTOR,
    SOCIAL_CLEANER,
    COMPRESSOR
}

data class AiCleanupAction(
    val title: String,
    val reason: String,
    val targetTool: AdvisorTargetTool,
    val priority: String,
    val estimatedSavingsLabel: String
)

data class AiCleanupAdvice(
    val headline: String,
    val summary: String,
    val actions: List<AiCleanupAction>
)

data class ClutterSummarySnapshot(
    val freeBytes: Long,
    val totalBytes: Long,
    val duplicateGroups: Int,
    val duplicateReclaimableBytes: Long,
    val junkBytes: Long,
    val recycleBinBytes: Long,
    val quickFoldersBytes: Long,
    val apkLeftoverBytes: Long,
    val healthScore: Int,
    val sampleLargeNames: List<String>
)

data class SuggestedAudioTag(
    val path: String,
    val cleanTitle: String,
    val cleanArtist: String,
    val cleanAlbum: String,
    val genre: String,
    val note: String
)

data class BurstKeeperRecommendation(
    val bestPath: String,
    val confidenceLabel: String,
    val rationale: String
)

data class AiSynthPreset(
    val title: String,
    val genre: String,
    val bpm: Int,
    val chordMood: String,
    val promptDescription: String
)

class CloudAiConsentRequiredException(
    message: String = "Cloud AI requires explicit opt-in. Review and allow Cloud AI in the consent dialog or Settings → Privacy Center."
) : IllegalStateException(message)

class GeminiAdvisorService(
    private val diagnostics: DiagnosticsLogger? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val consentChecker: (suspend () -> Boolean)? = null,
    private val context: Context? = null
) {
    companion object {
        private const val TAG = "GeminiAdvisorService"
        internal const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        internal const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val DEFAULT_MAX_OUTPUT_TOKENS = 4096

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )

        internal fun isTransientServerMessage(rawMessage: String?): Boolean {
            val message = rawMessage.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }

        internal fun isTransientAiFailure(e: Exception): Boolean {
            if (e is RequestTimeoutException || e is QuotaExceededException) {
                return true
            }
            if (e is ServerException) {
                return isTransientServerMessage(e.message)
            }
            return false
        }

        private fun isNetworkOfflineError(e: Throwable): Boolean {
            var cur: Throwable? = e
            while (cur != null) {
                if (cur is UnknownHostException || cur is ConnectException) return true
                val msg = cur.message.orEmpty().lowercase()
                if ("unable to resolve host" in msg || "network is unreachable" in msg || "no address associated" in msg) {
                    return true
                }
                cur = cur.cause
            }
            return false
        }
    }

    private suspend fun isCloudAiConsented(): Boolean {
        if (consentChecker != null) return consentChecker.invoke()
        val repo = settingsRepository ?: return false
        return runCatching { repo.flow.first().cloudAiEnabled }.getOrDefault(false)
    }

    private val adviceSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "headline" to Schema.string("Short crisp summary headline (max 8 words)"),
                "summary" to Schema.string("One or two concise sentences explaining storage priority safely"),
                "actions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string("Action title, e.g. 'Clear old installers'"),
                            "reason" to Schema.string("Practical safety & impact reason in one sentence"),
                            "targetTool" to Schema.enumeration(
                                listOf("SMART_CLEAN", "DUPLICATES", "JUNK", "QUICK_FOLDERS", "APK_INSPECTOR", "SOCIAL_CLEANER", "COMPRESSOR"),
                                "Best Safai tool to resolve this"
                            ),
                            "priority" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW")),
                            "estimatedSavingsLabel" to Schema.string("Human-readable estimated bytes e.g. '1.4 GB'")
                        )
                    ),
                    description = "2 to 4 prioritized recommendations"
                )
            )
        )
    }

    private val tagsSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "index" to Schema.integer("Zero-based index of the input track"),
                            "cleanTitle" to Schema.string("Clean song title without bitrate/website junk"),
                            "cleanArtist" to Schema.string("Clean artist name or Unknown Artist if uninferrable"),
                            "cleanAlbum" to Schema.string("Clean album or Singles"),
                            "genre" to Schema.string("Likely concise genre label"),
                            "note" to Schema.string("Very brief change note")
                        )
                    )
                )
            )
        )
    }

    private val burstSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "bestIndex" to Schema.integer("Zero-based index of the sharpest, best-framed photo to keep"),
                "confidence" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW")),
                "rationale" to Schema.string("One concise sentence explaining why this shot is best (eyes open, sharpness, framing, lighting)")
            )
        )
    }

    private val synthPresetSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Short evocative track title (2 to 4 words)"),
                "genre" to Schema.enumeration(
                    listOf("Lo-Fi Chill", "Cyberpunk Synthwave", "Acoustic Sunrise", "Deep Ambient", "8-Bit Chiptune", "Jazz Cafe"),
                    "Closest supported Sound Studio genre"
                ),
                "bpm" to Schema.integer("Recommended tempo in BPM between 60 and 160"),
                "chordMood" to Schema.string("Short chord progression or mood label, e.g. 'Warm minor 7th drift'"),
                "promptDescription" to Schema.string("One vivid sentence describing instruments, drums, scale, and atmosphere for synthesis")
            )
        )
    }

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = DEFAULT_MAX_OUTPUT_TOKENS
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryAdviceModel by lazy {
        createStructuredModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, adviceSchema)
    }

    private val fallbackAdviceModel by lazy {
        createStructuredModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, adviceSchema)
    }

    private val primaryTaggingModel by lazy {
        createStructuredModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, tagsSchema)
    }

    private val fallbackTaggingModel by lazy {
        createStructuredModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, tagsSchema)
    }

    private val primaryBurstModel by lazy {
        createStructuredModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, burstSchema)
    }

    private val fallbackBurstModel by lazy {
        createStructuredModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, burstSchema)
    }

    private val primarySynthPresetModel by lazy {
        createStructuredModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, synthPresetSchema)
    }

    private val fallbackSynthPresetModel by lazy {
        createStructuredModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, synthPresetSchema)
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL_NAME", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) hit transient error; falling back to $FALLBACK_MODEL_NAME", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamText(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        buffer.toString()
    }

    private suspend fun streamContent(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        buffer.toString()
    }

    private fun normalizeFailure(e: Exception, fallbackMessage: String): Exception {
        return if (isNetworkOfflineError(e)) {
            IllegalStateException("Device appears offline. You can continue using offline Smart Clean and local tools.", e)
        } else {
            Exception(e.localizedMessage ?: fallbackMessage, e)
        }
    }

    suspend fun analyzeStorageClutter(snapshot: ClutterSummarySnapshot): Result<AiCleanupAdvice> {
        if (!isCloudAiConsented()) {
            return Result.failure(CloudAiConsentRequiredException())
        }
        val prompt = buildString {
            appendLine("You are an Android storage hygiene expert for the Safai utility.")
            appendLine("Analyze this device storage snapshot and produce 2 to 4 concrete, safety-conscious recommendations.")
            appendLine("Never invent files not reflected in the numbers below:")
            appendLine("- Free storage: ${Formatters.formatBytes(snapshot.freeBytes)} of ${Formatters.formatBytes(snapshot.totalBytes)}")
            appendLine("- Health score: ${snapshot.healthScore}/100")
            appendLine("- Duplicate groups: ${snapshot.duplicateGroups} (${Formatters.formatBytes(snapshot.duplicateReclaimableBytes)} reclaimable)")
            appendLine("- Junk & caches: ${Formatters.formatBytes(snapshot.junkBytes)}")
            appendLine("- WhatsApp/Downloads/Screenshots clutter: ${Formatters.formatBytes(snapshot.quickFoldersBytes)}")
            appendLine("- APK installer leftovers: ${Formatters.formatBytes(snapshot.apkLeftoverBytes)}")
            appendLine("- Recycle Bin staged: ${Formatters.formatBytes(snapshot.recycleBinBytes)}")
            if (snapshot.sampleLargeNames.isNotEmpty()) {
                appendLine("- Sample heavy filenames: ${snapshot.sampleLargeNames.take(6).joinToString(", ")}")
            }
        }

        return try {
            val raw = streamText(primaryAdviceModel, fallbackAdviceModel, prompt)
                .takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("AI advisor returned an empty response."))
            val json = JSONObject(raw)
            val actionsJson = json.optJSONArray("actions")
            val actions = buildList {
                if (actionsJson != null) {
                    for (i in 0 until actionsJson.length()) {
                        val obj = actionsJson.optJSONObject(i) ?: continue
                        val toolStr = obj.optString("targetTool", "SMART_CLEAN")
                        val tool = runCatching { AdvisorTargetTool.valueOf(toolStr) }
                            .getOrDefault(AdvisorTargetTool.SMART_CLEAN)
                        add(
                            AiCleanupAction(
                                title = obj.optString("title", "Review clutter"),
                                reason = obj.optString("reason", ""),
                                targetTool = tool,
                                priority = obj.optString("priority", "MEDIUM"),
                                estimatedSavingsLabel = obj.optString("estimatedSavingsLabel", "Check tool")
                            )
                        )
                    }
                }
            }
            Result.success(
                AiCleanupAdvice(
                    headline = json.optString("headline", "Storage Optimization Plan"),
                    summary = json.optString("summary", "Prioritize high-confidence waste while preserving originals."),
                    actions = actions
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI cleanup analysis timed out", e)
            diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "AI cleanup advisor timed out", e.localizedMessage)
            Result.failure(IllegalStateException("AI advisor timed out. Check your connection or use offline Smart Clean."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI cleanup analysis failed", e)
            diagnostics?.logError(DiagnosticsSubsystem.SCAN, "AI cleanup advisor failed", e)
            Result.failure(normalizeFailure(e, "AI storage advice failed right now."))
        }
    }

    suspend fun suggestAudioTagsBatch(files: List<MediaFile>): Result<List<SuggestedAudioTag>> {
        if (!isCloudAiConsented()) {
            return Result.failure(CloudAiConsentRequiredException())
        }
        if (files.isEmpty()) return Result.success(emptyList())
        val batch = files.take(25)
        val prompt = buildString {
            appendLine("Normalize and clean these Android audio track metadata entries.")
            appendLine("Strip bitrate tags, website domains, leading track numbers unless meaningful, and underscore artifacts.")
            appendLine("Tracks:")
            batch.forEachIndexed { idx, file ->
                appendLine(
                    "[$idx] filename=\"${file.name}\" existingTitle=\"${file.title.orEmpty()}\" " +
                        "existingArtist=\"${file.artist.orEmpty()}\" existingAlbum=\"${file.album.orEmpty()}\" folder=\"${file.folder}\""
                )
            }
        }

        return try {
            val raw = streamText(primaryTaggingModel, fallbackTaggingModel, prompt)
                .takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("AI tagger returned an empty response."))
            val json = JSONObject(raw)
            val arr = json.optJSONArray("items")
            val suggestions = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val idx = obj.optInt("index", i)
                        val target = batch.getOrNull(idx) ?: continue
                        add(
                            SuggestedAudioTag(
                                path = target.path,
                                cleanTitle = obj.optString("cleanTitle").ifBlank { target.title ?: target.name.substringBeforeLast('.') },
                                cleanArtist = obj.optString("cleanArtist").ifBlank { target.artist ?: "Unknown Artist" },
                                cleanAlbum = obj.optString("cleanAlbum").ifBlank { target.album ?: "Singles" },
                                genre = obj.optString("genre").ifBlank { "Music" },
                                note = obj.optString("note", "Normalized metadata")
                            )
                        )
                    }
                }
            }
            Result.success(suggestions)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI batch tag enrichment timed out", e)
            diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "AI tag enrichment timed out", e.localizedMessage)
            Result.failure(IllegalStateException("AI tag enrichment timed out. Local Auto-Clean remains available offline."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI batch tag enrichment failed", e)
            diagnostics?.logError(DiagnosticsSubsystem.SCAN, "AI tag enrichment failed", e)
            Result.failure(normalizeFailure(e, "AI tag enrichment failed right now."))
        }
    }

    suspend fun pickBestBurstKeeper(files: List<MediaFile>): Result<BurstKeeperRecommendation> {
        if (!isCloudAiConsented()) {
            return Result.failure(CloudAiConsentRequiredException())
        }
        val candidates = files.take(5)
        if (candidates.size < 2) {
            return Result.failure(IllegalArgumentException("Need at least 2 photos to compare."))
        }

        val decoded = withContext(Dispatchers.IO) {
            candidates.mapNotNull { mf ->
                decodeDownscaledBitmap(mf.path, maxEdge = 768, uri = mf.uri)?.let { bmp -> mf to bmp }
            }
        }
        if (decoded.size < 2) {
            decoded.forEach { it.second.recycle() }
            return Result.failure(IllegalStateException("Could not decode at least 2 readable photos for AI evaluation."))
        }

        return try {
            val multimodalPrompt = content {
                text(
                    buildString {
                        appendLine("Compare these ${decoded.size} burst/similar candidate photos (indexed 0 to ${decoded.lastIndex} in the order attached).")
                        appendLine("Choose the single best photo to keep based on focus sharpness, lighting exposure, open eyes / facial expression, and framing.")
                        decoded.forEachIndexed { idx, (mf, _) ->
                            val dims = if ((mf.width ?: 0) > 0 && (mf.height ?: 0) > 0) "${mf.width}x${mf.height}" else "unknown res"
                            appendLine("[$idx] name=\"${mf.name}\", res=$dims, size=${Formatters.formatBytes(mf.sizeBytes)}")
                        }
                    }
                )
                decoded.forEachIndexed { idx, (_, bmp) ->
                    text("Photo [$idx]:")
                    image(bmp)
                }
            }

            val raw = streamContent(primaryBurstModel, fallbackBurstModel, multimodalPrompt)
                .takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("AI burst evaluator returned an empty response."))
            val json = JSONObject(raw)
            val bestIndex = json.optInt("bestIndex", 0).coerceIn(0, decoded.lastIndex)
            val chosen = decoded[bestIndex].first
            Result.success(
                BurstKeeperRecommendation(
                    bestPath = chosen.path,
                    confidenceLabel = json.optString("confidence", "MEDIUM").uppercase(),
                    rationale = json.optString("rationale", "Best overall sharpness, exposure, and framing.")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI burst evaluation timed out", e)
            diagnostics?.logWarning(DiagnosticsSubsystem.SCAN, "AI burst evaluator timed out", e.localizedMessage)
            Result.failure(IllegalStateException("AI burst photo evaluation timed out. Try local sharpest-shot selection."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI burst evaluation failed", e)
            diagnostics?.logError(DiagnosticsSubsystem.SCAN, "AI burst photo evaluation failed", e)
            Result.failure(normalizeFailure(e, "AI photo evaluation failed right now."))
        } finally {
            decoded.forEach { if (!it.second.isRecycled) it.second.recycle() }
        }
    }

    suspend fun suggestSynthPreset(moodPrompt: String): Result<AiSynthPreset> {
        if (!isCloudAiConsented()) {
            return Result.failure(CloudAiConsentRequiredException())
        }
        val cleanMood = moodPrompt.trim().ifBlank { "Calm atmospheric ringtone" }
        val supportedGenres = listOf(
            "Lo-Fi Chill",
            "Cyberpunk Synthwave",
            "Acoustic Sunrise",
            "Deep Ambient",
            "8-Bit Chiptune",
            "Jazz Cafe"
        )
        val prompt = buildString {
            appendLine("Design a compact synthesizer chord & mood preset for a mobile ringtone/sound studio.")
            appendLine("User mood request: \"$cleanMood\"")
            appendLine("Pick one genre strictly from: ${supportedGenres.joinToString(", ")}.")
            appendLine("Include a realistic BPM (60..160), a concise chord/mood label, and a vivid 1-sentence synthesis prompt mentioning mood, instruments, and whether drums are on or off.")
        }
        return try {
            val raw = streamText(primarySynthPresetModel, fallbackSynthPresetModel, prompt)
                .takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("AI mood suggester returned an empty response."))
            val json = JSONObject(raw)
            val chosenGenre = json.optString("genre").takeIf { it in supportedGenres } ?: supportedGenres.first()
            val bpm = json.optInt("bpm", 96).coerceIn(60, 160)
            val title = json.optString("title").trim().ifBlank { "Midnight Mood" }.take(48)
            val chordMood = json.optString("chordMood").trim().ifBlank { "Warm atmospheric chords" }.take(64)
            val promptDesc = json.optString("promptDescription").trim().ifBlank { cleanMood }.take(220)
            Result.success(
                AiSynthPreset(
                    title = title,
                    genre = chosenGenre,
                    bpm = bpm,
                    chordMood = chordMood,
                    promptDescription = promptDesc
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI mood suggestion timed out", e)
            diagnostics?.logWarning(DiagnosticsSubsystem.STORAGE, "AI mood suggestion timed out", e.localizedMessage)
            Result.failure(IllegalStateException("AI mood suggestion timed out. Offline presets remain ready."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI mood suggestion failed", e)
            diagnostics?.logError(DiagnosticsSubsystem.STORAGE, "AI mood suggestion failed", e)
            Result.failure(normalizeFailure(e, "AI mood suggestion failed right now. Offline presets remain ready."))
        }
    }

    private fun decodeDownscaledBitmap(path: String, maxEdge: Int, uri: String? = null): Bitmap? {
        return runCatching {
            val file = File(path)
            val hasDirectFile = file.exists() && file.isFile
            val contentUri = if (!hasDirectFile && context != null) {
                val raw = uri ?: path
                if (raw.startsWith("content://", ignoreCase = true)) runCatching { Uri.parse(raw) }.getOrNull() else null
            } else null
            if (!hasDirectFile && contentUri == null) return@runCatching null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (hasDirectFile) {
                BitmapFactory.decodeFile(path, bounds)
            } else {
                val safeCtx = context ?: return@runCatching null
                val safeUri = contentUri ?: return@runCatching null
                safeCtx.contentResolver.openInputStream(safeUri)?.use { s ->
                    BitmapFactory.decodeStream(s, null, bounds)
                }
            }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return@runCatching null

            var sampleSize = 1
            while ((w / sampleSize) > maxEdge * 2 || (h / sampleSize) > maxEdge * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = if (hasDirectFile) {
                BitmapFactory.decodeFile(path, opts)
            } else {
                val safeCtx = context ?: return@runCatching null
                val safeUri = contentUri ?: return@runCatching null
                safeCtx.contentResolver.openInputStream(safeUri)?.use { s ->
                    BitmapFactory.decodeStream(s, null, opts)
                }
            } ?: return@runCatching null
            val maxDim = maxOf(raw.width, raw.height)
            if (maxDim <= maxEdge) {
                raw
            } else {
                val scale = maxEdge.toFloat() / maxDim.toFloat()
                val targetW = (raw.width * scale).toInt().coerceAtLeast(1)
                val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                if (scaled !== raw) raw.recycle()
                scaled
            }
        }.getOrNull()
    }
}
