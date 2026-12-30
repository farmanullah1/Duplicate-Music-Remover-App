package com.example.ui.screenshots

import androidx.annotation.StringRes
import com.example.R
import com.example.data.db.ScannedFileEntity
import com.example.data.db.ScreenshotOcrEntity
import java.util.Locale

enum class ScreenshotBucket(@StringRes val labelRes: Int) {
    ALL(R.string.w23_shot_hub_bucket_all),
    RECEIPT(R.string.w23_shot_hub_bucket_receipt),
    OTP_CODE(R.string.w23_shot_hub_bucket_otp),
    DOCUMENT(R.string.w23_shot_hub_bucket_doc),
    SOCIAL(R.string.w23_shot_hub_bucket_social),
    OLDER_30D(R.string.w23_shot_hub_bucket_old),
    OTHER(R.string.w23_shot_hub_bucket_other)
}

data class ScreenshotHubItem(
    val file: ScannedFileEntity,
    val ocr: ScreenshotOcrEntity?,
    val bucket: ScreenshotBucket,
    val tags: List<String>
) {
    val isIndexed: Boolean get() = ocr != null
}

object ScreenshotClassifier {
    private const val DAY_MS = 86_400_000L
    private const val OLD_THRESHOLD_DAYS = 30L

    private val receiptKeywords = listOf(
        "receipt", "invoice", "total", "subtotal", "tax", "gst", "vat",
        "paid", "payment", "transaction", "upi", "order #", "bill", "amount", "rs.", "₹", "$", "€"
    )
    private val otpKeywords = listOf(
        "otp", "verification code", "one-time", "one time password", "security code",
        "2fa", "auth code", "login code", "do not share", "expires in"
    )
    private val docKeywords = listOf(
        "passport", "aadhaar", "pan card", "license", "licence", "ticket", "boarding pass",
        "certificate", "statement", "policy", "agreement", "form", "booking", "pnr"
    )
    private val socialKeywords = listOf(
        "whatsapp", "instagram", "twitter", "tiktok", "telegram", "reddit",
        "youtube", "facebook", "retweet", "followers", "likes", "reply", "comments", "dm "
    )
    private val otpDigitRegex = Regex("\\b\\d{4,8}\\b")

    fun isScreenshotPath(path: String, name: String): Boolean {
        val p = path.lowercase(Locale.US)
        val n = name.lowercase(Locale.US)
        return p.contains("/screenshot") || p.contains("screenshots") ||
            n.startsWith("screenshot") || n.startsWith("screen_shot") ||
            n.contains("screen_cap") || n.contains("screencap")
    }

    fun classify(
        file: ScannedFileEntity,
        ocr: ScreenshotOcrEntity?,
        nowMs: Long = System.currentTimeMillis()
    ): ScreenshotBucket {
        val text = (ocr?.extractedText.orEmpty() + " " + ocr?.detectedTagsCsv.orEmpty() + " " + file.name)
            .lowercase(Locale.US)

        if (ocr != null) {
            if (otpKeywords.any { it in text } || (text.contains("code") && otpDigitRegex.containsMatchIn(text))) {
                return ScreenshotBucket.OTP_CODE
            }
            if (receiptKeywords.any { it in text }) {
                return ScreenshotBucket.RECEIPT
            }
            if (docKeywords.any { it in text }) {
                return ScreenshotBucket.DOCUMENT
            }
            if (socialKeywords.any { it in text }) {
                return ScreenshotBucket.SOCIAL
            }
        }
        val ageDays = ((nowMs - file.modifiedMs).coerceAtLeast(0L)) / DAY_MS
        return if (ageDays >= OLD_THRESHOLD_DAYS) ScreenshotBucket.OLDER_30D else ScreenshotBucket.OTHER
    }

    fun buildItems(
        images: List<ScannedFileEntity>,
        ocrEntries: List<ScreenshotOcrEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<ScreenshotHubItem> {
        val ocrByPath = ocrEntries.associateBy { it.path }
        val shots = images.filter { isScreenshotPath(it.path, it.name) || it.path in ocrByPath }
        return shots
            .sortedByDescending { it.modifiedMs }
            .map { file ->
                val ocr = ocrByPath[file.path]
                val tags = ocr?.detectedTagsCsv
                    ?.split(',')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                ScreenshotHubItem(
                    file = file,
                    ocr = ocr,
                    bucket = classify(file, ocr, nowMs),
                    tags = tags
                )
            }
    }

    fun filterItems(
        items: List<ScreenshotHubItem>,
        bucket: ScreenshotBucket,
        query: String
    ): List<ScreenshotHubItem> {
        val q = query.trim().lowercase(Locale.US)
        return items.filter { item ->
            val bucketOk = bucket == ScreenshotBucket.ALL || item.bucket == bucket
            val queryOk = q.isEmpty() ||
                item.file.name.lowercase(Locale.US).contains(q) ||
                item.ocr?.extractedText?.lowercase(Locale.US)?.contains(q) == true ||
                item.tags.any { it.lowercase(Locale.US).contains(q) }
            bucketOk && queryOk
        }
    }
}
