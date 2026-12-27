package com.example

import com.example.data.settings.AppSettings
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import com.example.ui.junk.JunkSelectionPreset
import com.example.ui.junk.computeJunkSelectionBreakdown
import com.example.ui.junk.selectKindsForPreset
import com.example.ui.settings.PrivacyCheckId
import com.example.ui.settings.evaluatePrivacyHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Wave15UpgradesTest {

    @Test
    fun junkSelectionPresetsAndBreakdownRespectSafetyAndCanDelete() {
        val categories = listOf(
            JunkCategoryResult(
                kind = JunkKind.TEMP_LOG,
                items = listOf(
                    JunkItem(path = "/tmp/a.log", sizeBytes = 100L, modifiedMs = 1L, kind = JunkKind.TEMP_LOG, canDelete = true)
                ),
                totalBytes = 100L,
                preselected = true
            ),
            JunkCategoryResult(
                kind = JunkKind.APK_INSTALLER,
                items = listOf(
                    JunkItem(path = "/dl/old.apk", sizeBytes = 500L, modifiedMs = 1L, kind = JunkKind.APK_INSTALLER, canDelete = true),
                    JunkItem(path = "/dl/ro.apk", sizeBytes = 900L, modifiedMs = 1L, kind = JunkKind.APK_INSTALLER, canDelete = false)
                ),
                totalBytes = 1400L,
                preselected = false
            ),
            JunkCategoryResult(
                kind = JunkKind.SCREENSHOTS,
                items = listOf(
                    JunkItem(path = "/ro/s.png", sizeBytes = 300L, modifiedMs = 1L, kind = JunkKind.SCREENSHOTS, canDelete = false)
                ),
                totalBytes = 300L,
                preselected = true
            ),
            JunkCategoryResult(
                kind = JunkKind.THUMBNAILS,
                items = listOf(
                    JunkItem(path = "/t/1.jpg", sizeBytes = 200L, modifiedMs = 1L, kind = JunkKind.THUMBNAILS, canDelete = true)
                ),
                totalBytes = 200L,
                preselected = true
            )
        )

        val ultraSafe = selectKindsForPreset(categories, JunkSelectionPreset.ULTRA_SAFE)
        assertEquals(setOf(JunkKind.TEMP_LOG, JunkKind.THUMBNAILS), ultraSafe)

        val standard = selectKindsForPreset(categories, JunkSelectionPreset.STANDARD)
        assertEquals(setOf(JunkKind.TEMP_LOG, JunkKind.THUMBNAILS), standard)

        val all = selectKindsForPreset(categories, JunkSelectionPreset.ALL)
        assertEquals(setOf(JunkKind.TEMP_LOG, JunkKind.APK_INSTALLER, JunkKind.THUMBNAILS), all)

        assertTrue(selectKindsForPreset(categories, JunkSelectionPreset.NONE).isEmpty())

        val breakdown = computeJunkSelectionBreakdown(categories, all)
        assertEquals(500L, breakdown.recycleBinBytes)
        assertEquals(1, breakdown.recycleBinCount)
        assertEquals(300L, breakdown.permanentBytes)
        assertEquals(2, breakdown.permanentCount)
        assertEquals(800L, breakdown.totalBytes)
    }

    @Test
    fun privacyHealthChecklistScoresSettingsAccurately() {
        val defaultReport = evaluatePrivacyHealth(AppSettings())
        assertEquals(5, defaultReport.totalCount)
        assertEquals(4, defaultReport.passedCount)
        assertEquals(80, defaultReport.scorePercent)
        assertFalse(defaultReport.items.first { it.id == PrivacyCheckId.PROTECTED_FOLDERS }.passed)

        val hardened = evaluatePrivacyHealth(
            AppSettings(
                cloudAiEnabled = false,
                trashRetentionDays = 30,
                vaultAutoLockSeconds = 60,
                protectedFolders = setOf("/storage/emulated/0/Documents"),
                confirmBatchDeletes = true
            )
        )
        assertEquals(100, hardened.scorePercent)
        assertEquals(5, hardened.passedCount)

        val risky = evaluatePrivacyHealth(
            AppSettings(
                cloudAiEnabled = true,
                trashRetentionDays = 7,
                vaultAutoLockSeconds = 0,
                protectedFolders = emptySet(),
                confirmBatchDeletes = false
            )
        )
        assertEquals(0, risky.scorePercent)
        assertEquals(0, risky.passedCount)
    }

    @Test
    fun localizedStringsPreserveFormatPlaceholders() {
        val en = parseStringsXml(resolveResFile("src/main/res/values/strings.xml"))
        val hi = parseStringsXml(resolveResFile("src/main/res/values-hi/strings.xml"))
        val es = parseStringsXml(resolveResFile("src/main/res/values-es/strings.xml"))

        val placeholderRegex = Regex("""%\d+\$[sd]|%%""")
        val mismatchedHi = mutableListOf<String>()
        val mismatchedEs = mutableListOf<String>()

        hi.forEach { (key, value) ->
            val enValue = en[key] ?: return@forEach
            val enTokens = placeholderRegex.findAll(enValue).map { it.value }.sorted().toList()
            val hiTokens = placeholderRegex.findAll(value).map { it.value }.sorted().toList()
            if (enTokens != hiTokens) mismatchedHi.add("$key: EN=$enTokens HI=$hiTokens")
        }

        es.forEach { (key, value) ->
            val enValue = en[key] ?: return@forEach
            val enTokens = placeholderRegex.findAll(enValue).map { it.value }.sorted().toList()
            val esTokens = placeholderRegex.findAll(value).map { it.value }.sorted().toList()
            if (enTokens != esTokens) mismatchedEs.add("$key: EN=$enTokens ES=$esTokens")
        }

        assertTrue("Hindi placeholder mismatches: $mismatchedHi", mismatchedHi.isEmpty())
        assertTrue("Spanish placeholder mismatches: $mismatchedEs", mismatchedEs.isEmpty())
    }

    private fun resolveResFile(relativeToApp: String): File {
        val direct = File(relativeToApp)
        if (direct.exists()) return direct
        return File("app/$relativeToApp")
    }

    private fun parseStringsXml(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = mutableMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i)
            val name = el.attributes?.getNamedItem("name")?.nodeValue ?: continue
            map[name] = el.textContent ?: ""
        }
        return map
    }
}
