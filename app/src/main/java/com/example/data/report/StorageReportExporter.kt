package com.example.data.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.core.Formatters
import com.example.data.db.CategoryTotal
import com.example.data.db.CleanupHistoryDao
import com.example.data.db.CleanupHistoryEntity
import com.example.data.repository.StatsRepository
import com.example.data.settings.SettingsRepository
import com.example.domain.usecase.ComputeHealthScoreUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageReportSnapshot(
    val generatedAtMs: Long,
    val totalStorageBytes: Long,
    val freeStorageBytes: Long,
    val healthScore: Int,
    val reclaimableBytes: Long,
    val totalFreedBytes: Long,
    val cleanupStreakWeeks: Int,
    val categoryTotals: Map<String, CategoryTotal>,
    val historyEntries: List<CleanupHistoryEntity>
)

class StorageReportExporter(
    private val statsRepository: StatsRepository,
    private val cleanupHistoryDao: CleanupHistoryDao,
    private val settingsRepository: SettingsRepository
) {
    suspend fun buildSnapshot(): StorageReportSnapshot = withContext(Dispatchers.IO) {
        val stats = statsRepository.snapshot()
        val settings = settingsRepository.flow.first()
        val history = cleanupHistoryDao.recent(150)
        val health = ComputeHealthScoreUseCase().compute(stats, emptyList()).score
        StorageReportSnapshot(
            generatedAtMs = System.currentTimeMillis(),
            totalStorageBytes = stats.totalBytes,
            freeStorageBytes = stats.freeBytes,
            healthScore = health,
            reclaimableBytes = stats.reclaimableBytes,
            totalFreedBytes = stats.totalFreedBytes,
            cleanupStreakWeeks = settings.cleanupStreakWeeks,
            categoryTotals = stats.categoryTotals.mapKeys { it.key.name },
            historyEntries = history
        )
    }

    fun buildCsv(snapshot: StorageReportSnapshot): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()

        sb.appendLine("Section,Metric,Count,Bytes,Formatted,Timestamp,Status")
        val usedBytes = (snapshot.totalStorageBytes - snapshot.freeStorageBytes).coerceAtLeast(0L)
        sb.appendLine(
            csvRow(
                "Summary",
                "Total Storage",
                "",
                snapshot.totalStorageBytes.toString(),
                Formatters.formatBytes(snapshot.totalStorageBytes),
                df.format(Date(snapshot.generatedAtMs)),
                "OK"
            )
        )
        sb.appendLine(
            csvRow(
                "Summary",
                "Used Storage",
                "",
                usedBytes.toString(),
                Formatters.formatBytes(usedBytes),
                "",
                ""
            )
        )
        sb.appendLine(
            csvRow(
                "Summary",
                "Free Storage",
                "",
                snapshot.freeStorageBytes.toString(),
                Formatters.formatBytes(snapshot.freeStorageBytes),
                "",
                ""
            )
        )
        sb.appendLine(
            csvRow(
                "Summary",
                "Storage Health Score",
                snapshot.healthScore.toString(),
                "",
                "${snapshot.healthScore}/100",
                "",
                ""
            )
        )
        sb.appendLine(
            csvRow(
                "Summary",
                "Reclaimable Duplicates",
                "",
                snapshot.reclaimableBytes.toString(),
                Formatters.formatBytes(snapshot.reclaimableBytes),
                "",
                ""
            )
        )
        sb.appendLine(
            csvRow(
                "Summary",
                "Cumulative Bytes Freed",
                snapshot.cleanupStreakWeeks.toString(),
                snapshot.totalFreedBytes.toString(),
                Formatters.formatBytes(snapshot.totalFreedBytes),
                "",
                "${snapshot.cleanupStreakWeeks}w streak"
            )
        )

        snapshot.categoryTotals.values
            .sortedByDescending { it.bytes }
            .forEach { cat ->
                sb.appendLine(
                    csvRow(
                        "Category",
                        cat.category,
                        cat.count.toString(),
                        cat.bytes.toString(),
                        Formatters.formatBytes(cat.bytes),
                        "",
                        "Indexed"
                    )
                )
            }

        snapshot.historyEntries.forEach { entry ->
            sb.appendLine(
                csvRow(
                    "CleanupRun",
                    "${entry.toolSource}: ${entry.summaryTitle}",
                    entry.itemCount.toString(),
                    entry.bytesFreed.toString(),
                    Formatters.formatBytes(entry.bytesFreed),
                    df.format(Date(entry.timestampMs)),
                    if (entry.rolledBack) "Rolled Back" else "Applied"
                )
            )
        }
        return sb.toString()
    }

    suspend fun writeCsvToUri(
        context: Context,
        uri: Uri,
        snapshot: StorageReportSnapshot
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val csv = buildCsv(snapshot)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open destination file for CSV export")
            Unit
        }
    }

    suspend fun writePdfToUri(
        context: Context,
        uri: Uri,
        snapshot: StorageReportSnapshot
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                writePdfToStream(out, snapshot)
            } ?: error("Unable to open destination file for PDF export")
            Unit
        }
    }

    suspend fun createShareFile(
        context: Context,
        isPdf: Boolean,
        snapshot: StorageReportSnapshot
    ): File = withContext(Dispatchers.IO) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(snapshot.generatedAtMs))
        val ext = if (isPdf) "pdf" else "csv"
        val outFile = File(reportsDir, "safai_storage_report_$stamp.$ext")
        if (isPdf) {
            outFile.outputStream().use { out -> writePdfToStream(out, snapshot) }
        } else {
            outFile.writeText(buildCsv(snapshot), Charsets.UTF_8)
        }
        outFile
    }

    private fun writePdfToStream(out: OutputStream, snapshot: StorageReportSnapshot) {
        val nativeSuccess = runCatching {
            writeNativePdfToStream(out, snapshot)
        }.isSuccess
        if (!nativeSuccess) {
            writeFallbackPdfToStream(out, snapshot)
        }
    }

    private fun writeNativePdfToStream(out: OutputStream, snapshot: StorageReportSnapshot) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(209, 250, 229)
            textSize = 11f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 118, 110)
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 10.5f
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 9.5f
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 118, 110)
        }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(241, 245, 249)
        }
        val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
        }
        val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 184, 166)
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1f
        }

        val dateFmt = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault())
        try {
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas: Canvas = page.canvas

            // Header banner
            canvas.drawRoundRect(margin, 32f, pageWidth - margin, 108f, 12f, 12f, headerBgPaint)
            canvas.drawText("Safai Storage & Cleanup Report", margin + 18f, 64f, titlePaint)
            canvas.drawText(
                "Generated ${dateFmt.format(Date(snapshot.generatedAtMs))} · Streak ${snapshot.cleanupStreakWeeks}w",
                margin + 18f,
                88f,
                subtitlePaint
            )

            var y = 132f

            // Overview metric cards (2x2 grid)
            canvas.drawText("STORAGE HEALTH OVERVIEW", margin, y, sectionPaint)
            y += 12f
            val cardW = (contentWidth - 12f) / 2f
            val metrics = listOf(
                "Health Score" to "${snapshot.healthScore} / 100",
                "Free / Total" to "${Formatters.formatBytes(snapshot.freeStorageBytes)} / ${Formatters.formatBytes(snapshot.totalStorageBytes)}",
                "Total Cleaned" to Formatters.formatBytes(snapshot.totalFreedBytes),
                "Reclaimable Ready" to Formatters.formatBytes(snapshot.reclaimableBytes)
            )
            metrics.forEachIndexed { idx, (label, value) ->
                val col = idx % 2
                val row = idx / 2
                val cx = margin + col * (cardW + 12f)
                val cy = y + row * 56f
                canvas.drawRoundRect(cx, cy, cx + cardW, cy + 48f, 8f, 8f, cardPaint)
                canvas.drawText(label, cx + 12f, cy + 18f, mutedPaint)
                canvas.drawText(value, cx + 12f, cy + 36f, monoPaint)
            }
            y += 128f

            // Category breakdown bars
            canvas.drawText("CATEGORY BREAKDOWN", margin, y, sectionPaint)
            y += 16f
            val sortedCats = snapshot.categoryTotals.values.sortedByDescending { it.bytes }
            val maxCatBytes = sortedCats.maxOfOrNull { it.bytes }?.coerceAtLeast(1L) ?: 1L
            if (sortedCats.isEmpty()) {
                canvas.drawText("No indexed file categories yet. Run a storage scan first.", margin, y, mutedPaint)
                y += 20f
            } else {
                for (cat in sortedCats) {
                    if (y > pageHeight - 90f) {
                        doc.finishPage(page)
                        pageNum++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                        canvas = page.canvas
                        y = 48f
                    }
                    canvas.drawText("${cat.category} (${cat.count} files)", margin, y, bodyPaint)
                    val sizeLabel = Formatters.formatBytes(cat.bytes)
                    canvas.drawText(sizeLabel, pageWidth - margin - monoPaint.measureText(sizeLabel), y, monoPaint)
                    y += 6f
                    val frac = (cat.bytes.toFloat() / maxCatBytes.toFloat()).coerceIn(0.03f, 1f)
                    canvas.drawRoundRect(margin, y, pageWidth - margin, y + 7f, 3.5f, 3.5f, barBgPaint)
                    canvas.drawRoundRect(margin, y, margin + contentWidth * frac, y + 7f, 3.5f, 3.5f, barFillPaint)
                    y += 20f
                }
            }

            y += 10f
            if (y > pageHeight - 100f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 48f
            }

            // Cleanup activity history
            canvas.drawText("RECENT CLEANUP RUNS (${snapshot.historyEntries.size})", margin, y, sectionPaint)
            y += 14f
            canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
            y += 14f

            if (snapshot.historyEntries.isEmpty()) {
                canvas.drawText("No cleanup runs recorded yet.", margin, y, mutedPaint)
            } else {
                val rowFmt = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
                for (entry in snapshot.historyEntries.take(80)) {
                    if (y > pageHeight - 48f) {
                        doc.finishPage(page)
                        pageNum++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                        canvas = page.canvas
                        y = 48f
                        canvas.drawText("RECENT CLEANUP RUNS (cont.)", margin, y, sectionPaint)
                        y += 18f
                    }
                    val title = entry.summaryTitle.take(44)
                    val statusTag = if (entry.rolledBack) " [Rolled Back]" else ""
                    canvas.drawText("$title$statusTag", margin, y, bodyPaint)
                    val rightStr = "${Formatters.formatBytes(entry.bytesFreed)} - ${rowFmt.format(Date(entry.timestampMs))}"
                    canvas.drawText(rightStr, pageWidth - margin - mutedPaint.measureText(rightStr), y, mutedPaint)
                    y += 15f
                    canvas.drawLine(margin, y - 4f, pageWidth - margin, y - 4f, dividerPaint)
                    y += 6f
                }
            }

            doc.finishPage(page)
            doc.writeTo(out)
            out.flush()
        } finally {
            runCatching { doc.close() }
        }
    }

    private fun writeFallbackPdfToStream(out: OutputStream, snapshot: StorageReportSnapshot) {
        val lines = buildList {
            add("Safai Storage & Cleanup Report")
            add("Health Score: ${snapshot.healthScore}/100")
            add("Free: ${Formatters.formatBytes(snapshot.freeStorageBytes)} / Total: ${Formatters.formatBytes(snapshot.totalStorageBytes)}")
            add("Total Freed: ${Formatters.formatBytes(snapshot.totalFreedBytes)}")
            add("Reclaimable: ${Formatters.formatBytes(snapshot.reclaimableBytes)}")
            snapshot.categoryTotals.values.sortedByDescending { it.bytes }.forEach { cat ->
                add("${cat.category}: ${cat.count} files (${Formatters.formatBytes(cat.bytes)})")
            }
            snapshot.historyEntries.take(25).forEach { e ->
                add("${e.toolSource}: ${e.summaryTitle} (${Formatters.formatBytes(e.bytesFreed)})")
            }
        }
        val textOps = buildString {
            append("BT\n/F1 11 Tf\n48 790 Td\n15 TL\n")
            for (line in lines) {
                val safe = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                append("($safe) Tj T*\n")
            }
            append("ET\n")
        }
        val obj1 = "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"
        val obj2 = "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n"
        val obj3 = "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n"
        val obj4 = "4 0 obj\n<< /Length ${textOps.toByteArray(Charsets.US_ASCII).size} >>\nstream\n$textOps\nendstream\nendobj\n"
        val obj5 = "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"

        val header = "%PDF-1.4\n"
        val sb = StringBuilder(header)
        val offsets = mutableListOf<Int>()
        for (obj in listOf(obj1, obj2, obj3, obj4, obj5)) {
            offsets += sb.length
            sb.append(obj)
        }
        val xrefPos = sb.length
        sb.append("xref\n0 6\n0000000000 65535 f \n")
        for (off in offsets) {
            sb.append(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        sb.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    private fun csvRow(vararg fields: String): String =
        fields.joinToString(",") { value ->
            val escaped = value.replace("\"", "\"\"")
            "\"$escaped\""
        }
}
