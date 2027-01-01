package com.example.data.report

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.core.Formatters
import com.example.data.db.CleanupHistoryEntity
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class MonthlyToolShare(
    val toolLabel: String,
    val bytesFreed: Long,
    val share: Float
)

data class MonthlyReportCardStats(
    val yearMonth: YearMonth,
    val monthTitle: String,
    val bytesFreed: Long,
    val runCount: Int,
    val activeDays: Int,
    val healthScore: Int,
    val streakWeeks: Int,
    val bestStreakWeeks: Int,
    val lifetimeFreedBytes: Long,
    val topTools: List<MonthlyToolShare>
)

object MonthlyReportCardRenderer {
    const val CARD_WIDTH = 1080
    const val CARD_HEIGHT = 1350

    fun aggregate(
        entries: List<CleanupHistoryEntity>,
        yearMonth: YearMonth,
        healthScore: Int = 86,
        streakWeeks: Int = 1,
        bestStreakWeeks: Int = streakWeeks,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): MonthlyReportCardStats {
        val activeEntries = entries.filter { !it.rolledBack }
        val monthEntries = activeEntries.filter { e ->
            YearMonth.from(Instant.ofEpochMilli(e.timestampMs).atZone(zoneId).toLocalDate()) == yearMonth
        }
        val activeDays = monthEntries
            .map { Instant.ofEpochMilli(it.timestampMs).atZone(zoneId).toLocalDate().dayOfMonth }
            .toSet().size
        val monthBytes = monthEntries.sumOf { it.bytesFreed.coerceAtLeast(0L) }
        val lifetimeBytes = activeEntries.sumOf { it.bytesFreed.coerceAtLeast(0L) }

        val toolTotals = monthEntries
            .groupBy { formatToolLabel(it.toolSource) }
            .mapValues { (_, list) -> list.sumOf { it.bytesFreed.coerceAtLeast(0L) } }
            .entries
            .sortedByDescending { it.value }
            .take(4)

        val denom = monthBytes.coerceAtLeast(1L).toFloat()
        val topTools = toolTotals.map { (label, bytes) ->
            MonthlyToolShare(
                toolLabel = label,
                bytesFreed = bytes,
                share = (bytes.toFloat() / denom).coerceIn(0f, 1f)
            )
        }
        val monthTitle = "${yearMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${yearMonth.year}"
        return MonthlyReportCardStats(
            yearMonth = yearMonth,
            monthTitle = monthTitle,
            bytesFreed = monthBytes,
            runCount = monthEntries.size,
            activeDays = activeDays,
            healthScore = healthScore.coerceIn(0, 100),
            streakWeeks = streakWeeks.coerceAtLeast(0),
            bestStreakWeeks = maxOf(bestStreakWeeks, streakWeeks).coerceAtLeast(0),
            lifetimeFreedBytes = lifetimeBytes,
            topTools = topTools
        )
    }

    fun renderBitmap(
        stats: MonthlyReportCardStats,
        darkCard: Boolean = true,
        accentColor: Int = Color.parseColor("#F1CA62"),
        reclaimedLabel: String = "RECLAIMED THIS MONTH",
        topToolLabel: String = "TOP TOOLS",
        footerLabel: String = "100% On-Device · Safai",
        template: com.example.data.settings.ReportCardTemplate = if (darkCard) {
            com.example.data.settings.ReportCardTemplate.HONEY_DARK
        } else {
            com.example.data.settings.ReportCardTemplate.EDITORIAL_CREAM
        },
        displayName: String = "",
        showStreaks: Boolean = true,
        showTopTools: Boolean = true
    ): Bitmap {
        val bmp = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val (bgTop, bgBottom, cardBg, textPrimary, textMuted) = when (template) {
            com.example.data.settings.ReportCardTemplate.MIDNIGHT_SLATE -> listOf(
                Color.parseColor("#0F172A"), Color.parseColor("#020617"),
                Color.parseColor("#1E293B"), Color.parseColor("#F8FAFC"), Color.parseColor("#94A3B8")
            )
            com.example.data.settings.ReportCardTemplate.MINIMAL_OUTLINE -> listOf(
                Color.parseColor("#FFFFFF"), Color.parseColor("#F8FAFC"),
                Color.parseColor("#FFFFFF"), Color.parseColor("#0F172A"), Color.parseColor("#475569")
            )
            com.example.data.settings.ReportCardTemplate.EDITORIAL_CREAM -> listOf(
                Color.parseColor("#FFFDF7"), Color.parseColor("#F7F0DE"),
                Color.parseColor("#FFFFFF"), Color.parseColor("#1E1708"), Color.parseColor("#685F52")
            )
            com.example.data.settings.ReportCardTemplate.HONEY_DARK -> listOf(
                Color.parseColor("#18130B"), Color.parseColor("#0D0A06"),
                Color.parseColor("#241D12"), Color.parseColor("#FFF9EA"), Color.parseColor("#C4B7A4")
            )
        }
        val effectiveDark = template.darkCard
        val cardBorder = when {
            template == com.example.data.settings.ReportCardTemplate.MINIMAL_OUTLINE -> Color.argb(120, 15, 23, 42)
            effectiveDark -> Color.argb(65, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            else -> Color.argb(80, 138, 99, 0)
        }
        val trackColor = if (effectiveDark) Color.argb(55, 255, 255, 255) else Color.argb(30, 30, 23, 8)
        val accentSolid = if (effectiveDark) accentColor else Color.parseColor("#8A6300")

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, CARD_HEIGHT.toFloat(), bgTop, bgBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

        // Subtle ambient corner glow
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (darkCard) 34 else 40, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        }
        canvas.drawCircle(CARD_WIDTH * 0.85f, CARD_HEIGHT * 0.14f, 340f, glowPaint)

        val pad = 72f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentSolid
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val headerText = if (displayName.isNotBlank()) "SAFAI · ${displayName.trim().uppercase()}" else "SAFAI"
        canvas.drawText(headerText, pad, 118f, titlePaint)

        val monthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 36f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(stats.monthTitle, CARD_WIDTH - pad, 118f, monthPaint)

        // Main Hero Panel
        val heroRect = RectF(pad, 178f, CARD_WIDTH - pad, 620f)
        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBg }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = cardBorder
        }
        canvas.drawRoundRect(heroRect, 48f, 48f, panelPaint)
        canvas.drawRoundRect(heroRect, 48f, 48f, borderPaint)

        val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText(reclaimedLabel, pad + 54f, 266f, kickerPaint)

        val bigMetricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 116f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(Formatters.formatBytes(stats.bytesFreed), pad + 54f, 412f, bigMetricPaint)

        val subMetricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentSolid
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("${stats.runCount} runs · ${stats.activeDays} active days", pad + 54f, 486f, subMetricPaint)

        val lifePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 28f
        }
        canvas.drawText("Lifetime reclaimed: ${Formatters.formatBytes(stats.lifetimeFreedBytes)}", pad + 54f, 558f, lifePaint)

        // Health gauge arc inside hero right side
        val arcCx = CARD_WIDTH - pad - 170f
        val arcCy = 415f
        val arcR = 112f
        val arcRect = RectF(arcCx - arcR, arcCy - arcR, arcCx + arcR, arcCy + arcR)
        val arcTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 26f
            strokeCap = Paint.Cap.ROUND
            color = trackColor
        }
        val arcFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 26f
            strokeCap = Paint.Cap.ROUND
            color = accentSolid
        }
        canvas.drawArc(arcRect, 135f, 270f, false, arcTrack)
        canvas.drawArc(arcRect, 135f, 270f * (stats.healthScore / 100f), false, arcFill)

        val scoreTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 64f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(stats.healthScore.toString(), arcCx, arcCy + 18f, scoreTextPaint)
        val scoreSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("HEALTH", arcCx, arcCy + 56f, scoreSubPaint)

        // Streak & Best row
        if (showStreaks) {
            val chipTop = 668f
            val chipGap = 28f
            val chipW = (CARD_WIDTH - pad * 2 - chipGap) / 2f
            drawStatBox(canvas, RectF(pad, chipTop, pad + chipW, chipTop + 148f), "CURRENT STREAK", "${stats.streakWeeks} wk", cardBg, cardBorder, textMuted, accentSolid)
            drawStatBox(canvas, RectF(pad + chipW + chipGap, chipTop, CARD_WIDTH - pad, chipTop + 148f), "BEST STREAK", "${stats.bestStreakWeeks} wk", cardBg, cardBorder, textMuted, textPrimary)
        }

        // Top Tools panel
        if (showTopTools) {
            val toolsTop = if (showStreaks) 864f else 680f
            val toolsRect = RectF(pad, toolsTop, CARD_WIDTH - pad, toolsTop + 348f)
            canvas.drawRoundRect(toolsRect, 40f, 40f, panelPaint)
            canvas.drawRoundRect(toolsRect, 40f, 40f, borderPaint)
            canvas.drawText(topToolLabel, pad + 48f, toolsTop + 64f, kickerPaint)

            val barTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }
            val barFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentSolid }
            val rowLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textPrimary
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rowValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textMuted
                textSize = 26f
                textAlign = Paint.Align.RIGHT
            }

            if (stats.topTools.isEmpty()) {
                canvas.drawText("Run Smart Clean to populate monthly tool insights.", pad + 48f, toolsTop + 156f, lifePaint)
            } else {
                var y = toolsTop + 122f
                stats.topTools.forEach { tool ->
                    canvas.drawText(tool.toolLabel, pad + 48f, y, rowLabelPaint)
                    canvas.drawText("${Formatters.formatBytes(tool.bytesFreed)} · ${(tool.share * 100).toInt()}%", CARD_WIDTH - pad - 48f, y, rowValuePaint)
                    val bx1 = pad + 48f
                    val bx2 = CARD_WIDTH - pad - 48f
                    val bTop = y + 14f
                    canvas.drawRoundRect(RectF(bx1, bTop, bx2, bTop + 16f), 8f, 8f, barTrack)
                    val fillW = (bx2 - bx1) * tool.share.coerceIn(0.04f, 1f)
                    canvas.drawRoundRect(RectF(bx1, bTop, bx1 + fillW, bTop + 16f), 8f, 8f, barFill)
                    y += 66f
                }
            }
        }

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(footerLabel, CARD_WIDTH / 2f, 1286f, footerPaint)
        return bmp
    }

    private fun drawStatBox(
        canvas: Canvas,
        rect: RectF,
        label: String,
        value: String,
        bgColor: Int,
        borderColor: Int,
        labelColor: Int,
        valueColor: Int
    ) {
        canvas.drawRoundRect(rect, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor })
        canvas.drawRoundRect(rect, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = borderColor
        })
        canvas.drawText(label, rect.left + 38f, rect.top + 56f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.06f
        })
        canvas.drawText(value, rect.left + 38f, rect.top + 114f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = valueColor
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
    }

    fun writeCachePng(context: Context, bitmap: Bitmap, fileName: String): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return file
    }

    fun saveToGallery(context: Context, bitmap: Bitmap, fileName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Safai")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                } ?: return false
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Safai").apply { mkdirs() }
                val file = File(dir, fileName)
                FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 95, out) }
                true
            }
        }.getOrDefault(false)
    }

    private fun formatToolLabel(source: String): String = when (source) {
        "SMART_CLEAN" -> "Smart Clean"
        "AUTO_CLEAN" -> "Auto Clean"
        "DUPLICATES" -> "Duplicates"
        "PHOTO_AUDIT", "BURST_CLEAN" -> "Photo Audit"
        "MEDIA_COMPRESSOR" -> "Compressor"
        "JUNK_CLEANER" -> "Junk Cleaner"
        "DOWNLOADS_ORGANIZER" -> "Downloads"
        "QUICK_FOLDERS" -> "Quick Folders"
        "SECURE_SHRED" -> "Secure Shred"
        else -> source.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}
