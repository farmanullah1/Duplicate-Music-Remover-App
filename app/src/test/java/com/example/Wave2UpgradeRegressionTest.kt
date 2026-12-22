package com.example

import android.app.Application
import android.provider.Settings
import com.example.data.inspector.AppCacheWatcher
import com.example.data.inspector.InstalledAppItem
import com.example.data.scan.DiffLineKind
import com.example.data.scan.DocumentDiffEngine
import com.example.data.scan.DocumentSimilarity
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.VideoCompareAdvisor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave2UpgradeRegressionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun documentDiff_identicalTexts_reports100PercentAndZeroChanges() {
        val sample = "Line one\nLine two\nLine three\n"
        val res = DocumentDiffEngine.diffTexts(sample, sample)
        assertTrue(res.hasReadableText)
        assertFalse(res.hasDifferences)
        assertEquals(100, res.similarityPercent)
        assertEquals(0, res.addedCount)
        assertEquals(0, res.removedCount)
        assertEquals(3, res.unchangedCount)
        assertFalse(res.truncated)
    }

    @Test
    fun documentDiff_modifiedLines_tracksCountsAndLineNumbers() {
        val docA = "alpha\nbeta\ngamma"
        val docB = "alpha\nbeta updated\ngamma\ndelta"
        val res = DocumentDiffEngine.diffTexts(docA, docB)

        assertTrue(res.hasReadableText)
        assertTrue(res.hasDifferences)
        assertEquals(2, res.unchangedCount)
        assertEquals(1, res.removedCount)
        assertEquals(2, res.addedCount)
        assertTrue(res.similarityPercent in 40..80)

        val removed = res.lines.first { it.kind == DiffLineKind.REMOVED }
        assertEquals(2, removed.lineNumberA)
        assertNull(removed.lineNumberB)
        assertEquals("beta", removed.text)

        val addedDelta = res.lines.last { it.kind == DiffLineKind.ADDED }
        assertNull(addedDelta.lineNumberA)
        assertEquals(4, addedDelta.lineNumberB)
        assertEquals("delta", addedDelta.text)
    }

    @Test
    fun documentDiff_emptyInputs_returns100PercentEmptyResult() {
        val res = DocumentDiffEngine.diffTexts("", "\n\n")
        assertTrue(res.hasReadableText)
        assertFalse(res.hasDifferences)
        assertEquals(100, res.similarityPercent)
        assertTrue(res.lines.isEmpty())
    }

    @Test
    fun documentDiff_exceedsMaxLines_setsTruncatedFlag() {
        val longA = (1..30).joinToString("\n") { "Row A $it" }
        val longB = (1..30).joinToString("\n") { "Row B $it" }
        val res = DocumentDiffEngine.diffTexts(longA, longB, maxLines = 15)
        assertTrue(res.truncated)
        assertEquals(15, res.removedCount)
        assertEquals(15, res.addedCount)
    }

    @Test
    fun documentDiff_compareFiles_handlesTextUnsupportedBinaryAndPdf() = runTest {
        val fileA = tempFolder.newFile("notes_a.txt").apply {
            writeText("Header\nShared line\nOld draft line")
        }
        val fileB = tempFolder.newFile("notes_b.md").apply {
            writeText("Header\nShared line\nNew draft line\nExtra note")
        }
        val mediaA = docMediaFile(fileA, "txt")
        val mediaB = docMediaFile(fileB, "md")

        val textResult = DocumentDiffEngine.compareFiles(null, mediaA, mediaB)
        assertTrue(textResult.hasReadableText)
        assertFalse(textResult.isPdfExtracted)
        assertEquals(2, textResult.unchangedCount)
        assertEquals(1, textResult.removedCount)
        assertEquals(2, textResult.addedCount)

        val zipA = tempFolder.newFile("archive_a.zip").apply { writeText("PK\u0003\u0004") }
        val zipB = tempFolder.newFile("archive_b.zip").apply { writeText("PK\u0003\u0004") }
        val zipResult = DocumentDiffEngine.compareFiles(null, docMediaFile(zipA, "zip"), docMediaFile(zipB, "zip"))
        assertFalse(zipResult.hasReadableText)

        val binFile = tempFolder.newFile("fake.txt").apply {
            writeBytes(ByteArray(128) { idx -> if (idx % 3 == 0) 0 else 65 })
        }
        val binResult = DocumentDiffEngine.compareFiles(null, docMediaFile(binFile, "txt"), mediaB)
        assertFalse(binResult.hasReadableText)

        val pdfA = tempFolder.newFile("a.pdf").apply {
            writeBytes("%PDF-1.4\n(Hello Safai invoice draft one.)\n(Total due is fifty dollars.)".toByteArray())
        }
        val pdfB = tempFolder.newFile("b.pdf").apply {
            writeBytes("%PDF-1.4\n(Hello Safai invoice draft one.)\n(Total due is sixty dollars.)".toByteArray())
        }
        val pdfResult = DocumentDiffEngine.compareFiles(null, docMediaFile(pdfA, "pdf"), docMediaFile(pdfB, "pdf"))
        assertTrue(pdfResult.hasReadableText)
        assertTrue(pdfResult.isPdfExtracted)
        assertTrue(pdfResult.hasDifferences)
    }

    @Test
    fun documentSimilarity_readReadableText_respectsExtensionMissingAndByteCap() {
        val file = tempFolder.newFile("sample.log").apply {
            writeText("0123456789".repeat(20))
        }
        val capped = DocumentSimilarity.readReadableText(file.absolutePath, "log", maxBytes = 50)
        assertNotNull(capped)
        assertEquals(50, capped!!.length)

        assertNull(DocumentSimilarity.readReadableText(file.absolutePath, "exe"))
        assertNull(DocumentSimilarity.readReadableText(File(tempFolder.root, "missing.txt").absolutePath, "txt"))
    }

    @Test
    fun videoCompareAdvisor_ranksResolutionBitrateSizeAndTies() {
        val v1080 = videoMediaFile("a.mp4", 1920, 1080, 4000, 40_000_000L)
        val v720 = videoMediaFile("b.mp4", 1280, 720, 6000, 18_000_000L)
        val resAdvice = VideoCompareAdvisor.analyze(v1080, v720)
        assertEquals(0, resAdvice.bestQualityIndex)
        assertEquals(1, resAdvice.smallerFileIndex)
        assertEquals(22_000_000L, resAdvice.savedBytesIfKeepingSmaller)

        val vSameResLowBr = videoMediaFile("c.mp4", 1920, 1080, 3000, 20_000_000L)
        val vSameResHighBr = videoMediaFile("d.mp4", 1920, 1080, 8000, 50_000_000L)
        val brAdvice = VideoCompareAdvisor.analyze(vSameResLowBr, vSameResHighBr)
        assertEquals(1, brAdvice.bestQualityIndex)
        assertEquals(0, brAdvice.smallerFileIndex)

        val vTie = videoMediaFile("e.mp4", 0, 0, 0, 10_000L)
        val tieAdvice = VideoCompareAdvisor.analyze(vTie, vTie)
        assertNull(tieAdvice.bestQualityIndex)
        assertNull(tieAdvice.smallerFileIndex)
        assertEquals(0L, tieAdvice.savedBytesIfKeepingSmaller)

        assertEquals("1920×1080 (1080p)", VideoCompareAdvisor.formatResolutionLabel(1920, 1080))
        assertEquals("MP4", VideoCompareAdvisor.formatCodecShort("video/mp4", "mp4"))
        assertEquals("MKV · X-MATROSKA", VideoCompareAdvisor.formatCodecShort("video/x-matroska", "mkv"))
    }

    @Test
    fun appCacheWatcher_evaluateFiltersOversizedAndSortsDescending() {
        val mb = 1024L * 1024L
        val apps = listOf(
            InstalledAppItem("com.small.sys", "Tiny System", 50 * mb, true, 48 * mb, 0, 2 * mb, true),
            InstalledAppItem("com.big.sys", "System Browser", 500 * mb, true, 200 * mb, 100 * mb, 200 * mb, true),
            InstalledAppItem("com.video.app", "Video Hub", 900 * mb, false, 300 * mb, 250 * mb, 350 * mb, true),
            InstalledAppItem("com.notes.app", "Notes", 80 * mb, false, 40 * mb, 20 * mb, 20 * mb, true),
            InstalledAppItem("com.no.stats", "No Stats", 100 * mb, false, 100 * mb, 0, 500 * mb, false)
        )

        val report100 = AppCacheWatcher.evaluate(apps, thresholdMb = 100)
        assertEquals(4, report100.evaluatedApps.size) // com.small.sys excluded
        assertEquals(listOf("com.video.app", "com.big.sys"), report100.oversizedApps.map { it.packageName })
        assertEquals(550 * mb, report100.totalOversizedCacheBytes)
        assertEquals(570 * mb, report100.totalCacheBytes)

        val report250 = AppCacheWatcher.evaluate(apps, thresholdMb = 250)
        assertEquals(listOf("com.video.app"), report250.oversizedApps.map { it.packageName })
        assertEquals(350 * mb, report250.totalOversizedCacheBytes)

        val report500 = AppCacheWatcher.evaluate(apps, thresholdMb = 500)
        assertTrue(report500.oversizedApps.isEmpty())
        assertEquals(0L, report500.totalOversizedCacheBytes)

        val emptyReport = AppCacheWatcher.evaluate(emptyList(), thresholdMb = 100)
        assertTrue(emptyReport.evaluatedApps.isEmpty())
        assertTrue(emptyReport.oversizedApps.isEmpty())
    }

    @Test
    fun appCacheWatcher_appInfoIntentAndManifestCompliance() {
        val intent = AppCacheWatcher.appInfoIntent("com.example.demo", addNewTask = true)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        assertEquals("package:com.example.demo", intent.dataString)

        val manifest = File("src/main/AndroidManifest.xml").takeIf { it.exists() }
            ?: File("app/src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml should exist", manifest.exists())
        val xml = manifest.readText()
        assertFalse("QUERY_ALL_PACKAGES must not be declared", xml.contains("QUERY_ALL_PACKAGES"))
        assertTrue("Optional PACKAGE_USAGE_STATS should remain declared", xml.contains("PACKAGE_USAGE_STATS"))

        // Verify hasUsageAccess accurately reflects both denied and granted AppOps states
        val ctx = RuntimeEnvironment.getApplication()
        val appOps = ctx.getSystemService(android.content.Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        val shadowOps = org.robolectric.Shadows.shadowOf(appOps)
        shadowOps.setMode(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            ctx.packageName,
            android.app.AppOpsManager.MODE_IGNORED
        )
        assertFalse(AppCacheWatcher.hasUsageAccess(ctx))
        shadowOps.setMode(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            ctx.packageName,
            android.app.AppOpsManager.MODE_ALLOWED
        )
        assertTrue(AppCacheWatcher.hasUsageAccess(ctx))
    }

    private fun docMediaFile(file: File, ext: String) = MediaFile(
        path = file.absolutePath,
        name = file.name,
        sizeBytes = file.length(),
        modifiedMs = file.lastModified(),
        category = MediaCategory.DOCUMENT,
        mime = if (ext == "pdf") "application/pdf" else "text/plain",
        extension = ext
    )

    private fun videoMediaFile(name: String, w: Int, h: Int, bitrate: Int, size: Long) = MediaFile(
        path = "/storage/emulated/0/Movies/$name",
        name = name,
        sizeBytes = size,
        modifiedMs = 1_700_000_000_000L,
        category = MediaCategory.VIDEO,
        mime = "video/mp4",
        extension = "mp4",
        durationMs = 30_000L,
        bitrateKbps = bitrate,
        width = w,
        height = h
    )
}
