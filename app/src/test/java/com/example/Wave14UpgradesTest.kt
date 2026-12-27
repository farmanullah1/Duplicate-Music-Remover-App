package com.example

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.ui.graphics.Color
import com.example.data.cleaner.OrganizeRule
import com.example.data.cleaner.OrganizerAppliedMove
import com.example.data.cleaner.OrganizerBatchHistoryStore
import com.example.data.cleaner.OrganizerBatchRecord
import com.example.data.cleaner.OrganizerExecutionResult
import com.example.data.inspector.ApkAndDownloadInspector
import com.example.data.inspector.ApkRiskLevel
import com.example.data.privacy.ExifAuditInfo
import com.example.data.social.SocialApp
import com.example.data.social.SocialCategory
import com.example.data.social.SocialMediaItem
import com.example.ui.privacy.ExifFilterMode
import com.example.ui.privacy.buildExifExposureReport
import com.example.ui.privacy.filterExifItems
import com.example.ui.social.SocialAgeFilter
import com.example.ui.social.SocialAgeGroup
import com.example.ui.social.classifySocialAgeGroup
import com.example.ui.social.filterSocialItemsByAge
import com.example.ui.tools.ToolsHubCategory
import com.example.ui.tools.ToolsHubItem
import com.example.ui.tools.filterToolsHubItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Wave14UpgradesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun apkRiskClassifierAndSignatureHashWorkAccurately() {
        val perms = listOf(
            "android.permission.INTERNET",
            "android.permission.READ_SMS",
            "android.permission.RECORD_AUDIO",
            "android.permission.SYSTEM_ALERT_WINDOW"
        )
        assertEquals(3, ApkAndDownloadInspector.countSensitivePermissions(perms))
        assertEquals(
            ApkRiskLevel.HIGH,
            ApkAndDownloadInspector.classifyApkRisk(sensitivePermissionCount = 3, isSignatureMismatch = false)
        )
        assertEquals(
            ApkRiskLevel.HIGH,
            ApkAndDownloadInspector.classifyApkRisk(sensitivePermissionCount = 0, isSignatureMismatch = true)
        )
        assertEquals(
            ApkRiskLevel.MEDIUM,
            ApkAndDownloadInspector.classifyApkRisk(sensitivePermissionCount = 1, isSignatureMismatch = false)
        )
        assertEquals(
            ApkRiskLevel.LOW,
            ApkAndDownloadInspector.classifyApkRisk(sensitivePermissionCount = 0, isSignatureMismatch = false)
        )

        val hash = ApkAndDownloadInspector.computeShortSha256("safai-cert".toByteArray())
        assertEquals(9, hash.length)
        assertEquals(':', hash[4])
    }

    @Test
    fun exifExposureReportAndFiltersWorkAccurately() {
        val items = listOf(
            ExifAuditInfo("/a.jpg", "a.jpg", hasGps = true, hasCameraInfo = true, hasTimestamp = true, sensitiveTagCount = 5, summaryLabels = listOf("GPS")),
            ExifAuditInfo("/b.jpg", "b.jpg", hasGps = false, hasCameraInfo = true, hasTimestamp = false, sensitiveTagCount = 2, summaryLabels = listOf("Camera")),
            ExifAuditInfo("/c.jpg", "c.jpg", hasGps = false, hasCameraInfo = false, hasTimestamp = false, sensitiveTagCount = 0, summaryLabels = emptyList())
        )
        val report = buildExifExposureReport(items)
        assertEquals(2, report.exposedPhotoCount)
        assertEquals(1, report.gpsCount)
        assertEquals(2, report.cameraCount)
        assertEquals(1, report.timestampCount)
        assertEquals(7, report.totalSensitiveTags)

        assertEquals(listOf("/a.jpg"), filterExifItems(items, ExifFilterMode.GPS_ONLY).map { it.path })
        assertEquals(listOf("/a.jpg", "/b.jpg"), filterExifItems(items, ExifFilterMode.CAMERA_INFO).map { it.path })
        assertEquals(listOf("/a.jpg"), filterExifItems(items, ExifFilterMode.TIMESTAMPS).map { it.path })
    }

    @Test
    fun socialAgeGroupingAndFilteringWorkAccurately() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        assertEquals(SocialAgeGroup.TODAY, classifySocialAgeGroup(now - 3_600_000L, now))
        assertEquals(SocialAgeGroup.THIS_WEEK, classifySocialAgeGroup(now - 3L * day, now))
        assertEquals(SocialAgeGroup.THIS_MONTH, classifySocialAgeGroup(now - 15L * day, now))
        assertEquals(SocialAgeGroup.OLDER, classifySocialAgeGroup(now - 45L * day, now))

        val items = listOf(
            SocialMediaItem(file = File("/a.opus"), app = SocialApp.WHATSAPP, category = SocialCategory.VOICE_NOTES, sizeBytes = 100L, modifiedMs = now - 1L * day),
            SocialMediaItem(file = File("/b.opus"), app = SocialApp.WHATSAPP, category = SocialCategory.VOICE_NOTES, sizeBytes = 200L, modifiedMs = now - 35L * day),
            SocialMediaItem(file = File("/c.opus"), app = SocialApp.TELEGRAM, category = SocialCategory.VOICE_NOTES, sizeBytes = 300L, modifiedMs = now - 120L * day)
        )
        assertEquals(3, filterSocialItemsByAge(items, SocialAgeFilter.ALL, now).size)
        assertEquals(2, filterSocialItemsByAge(items, SocialAgeFilter.OLDER_30D, now).size)
        assertEquals(listOf("/c.opus"), filterSocialItemsByAge(items, SocialAgeFilter.OLDER_90D, now).map { it.file.path })
    }

    @Test
    fun organizerBatchHistoryStorePersistsAndSurvivesMalformedJson() {
        val file = File(tempFolder.root, OrganizerBatchHistoryStore.FILE_NAME)
        val store = OrganizerBatchHistoryStore(file)
        assertTrue(store.loadBatches().isEmpty())

        val rec1 = OrganizerBatchRecord(
            id = "b1",
            timestampMs = 1_700_000_000_000L,
            targetLabel = "Downloads",
            targetPath = "/dl",
            ruleName = OrganizeRule.BY_TYPE.name,
            result = OrganizerExecutionResult(
                appliedMoves = listOf(OrganizerAppliedMove("/dl/a.jpg", "/dl/Photos/a.jpg")),
                createdDirs = listOf("/dl/Photos"),
                failedCount = 0
            )
        )
        val rec2 = rec1.copy(id = "b2", targetLabel = "Screenshots", timestampMs = 1_700_000_100_000L)

        store.saveBatch(rec1)
        store.saveBatch(rec2)
        val loaded = OrganizerBatchHistoryStore(file).loadBatches()
        assertEquals(listOf("b2", "b1"), loaded.map { it.id })

        store.removeBatch("b2")
        assertEquals(listOf("b1"), store.loadBatches().map { it.id })

        assertTrue(OrganizerBatchHistoryStore.decodeList("{broken-json").isEmpty())
    }

    @Test
    fun toolsHubFilterMatchesSearchAndCategory() {
        val items = listOf(
            ToolsHubItem("vault", "t1", "Private Vault", "Encrypt files", "3 items", ToolsHubCategory.PRIVACY, Icons.Rounded.Lock, Color.Cyan) {},
            ToolsHubItem("studio", "t2", "Sound Studio", "Ringtones", "Offline", ToolsHubCategory.MEDIA, Icons.Rounded.MusicNote, Color.Magenta) {}
        )
        assertEquals(listOf("vault"), filterToolsHubItems(items, "", ToolsHubCategory.PRIVACY).map { it.id })
        assertEquals(listOf("studio"), filterToolsHubItems(items, "ringtone", ToolsHubCategory.ALL).map { it.id })
        assertTrue(filterToolsHubItems(items, "ringtone", ToolsHubCategory.PRIVACY).isEmpty())
    }
}
