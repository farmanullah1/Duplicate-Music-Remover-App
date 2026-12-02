package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.core.DiagnosticsLogger
import com.example.core.DiagnosticsSubsystem
import com.example.core.Formatters
import com.example.data.settings.SettingsRepository
import com.example.domain.model.MediaFile
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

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

class CloudAiConsentRequiredException(
    message: String = "Cloud AI requires explicit opt-in. Review and allow Cloud AI in the consent dialog or Settings → Privacy Center."
) : IllegalStateException(message)

class GeminiAdvisorService(
    private val diagnostics: DiagnosticsLogger? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val consentChecker: (suspend () -> Boolean)? = null
) {
    companion object {
        private const val TAG = "GeminiAdvisorService"
        private const val MODEL_NAME = "gemini-3.8-flash"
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

    private val adviceModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = adviceSchema
            }
        )
    }

    private val taggingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = tagsSchema
            }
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

    private val burstModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = burstSchema
            }
        )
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
            val response = withTimeout(45_000L) {
                adviceModel.generateContent(prompt)
            }
            val raw = response.text?.takeIf { it.isNotBlank() }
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
            Result.failure(IllegalStateException("AI advisor timed out after 45 seconds. Check connection and retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI cleanup analysis failed", e)
            diagnostics?.logError(DiagnosticsSubsystem.SCAN, "AI cleanup advisor failed", e)
            Result.failure(e)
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
            val response = withTimeout(45_000L) {
                taggingModel.generateContent(prompt)
            }
            val raw = response.text?.takeIf { it.isNotBlank() }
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
            Result.failure(IllegalStateException("AI tag enrichment timed out after 45 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI batch tag enrichment failed", e)
            diagnostics?.logError(DiagnosticsSubsystem.SCAN, "AI tag enrichment failed", e)
            Result.failure(e)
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
                decodeDownscaledBitmap(mf.path, maxEdge = 768)?.let { bmp -> mf to bmp }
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

            val response = withTimeout(60_000L) {
                burstModel.generateContent(multimodalPrompt)
            }
            val raw = response.text?.takeIf { it.isNotBlank() }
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
            Result.failure(IllegalStateException("AI burst photo evaluation timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI burst evaluation failed", e)
            diagnostics?.logError(DiagnosticsSubsystem.SCAN, "AI burst photo evaluation failed", e)
            Result.failure(e)
        } finally {
            decoded.forEach { if (!it.second.isRecycled) it.second.recycle() }
        }
    }

    private fun decodeDownscaledBitmap(path: String, maxEdge: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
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
            val raw = BitmapFactory.decodeFile(path, opts) ?: return@runCatching null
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
