package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.Uri
import android.view.WindowManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.FolderAccessStatus
import com.example.core.PersistedSafGrant
import com.example.core.StorageAccess
import com.example.data.ai.CloudAiConsentRequiredException
import com.example.data.ai.ClutterSummarySnapshot
import com.example.data.ai.GeminiAdvisorService
import com.example.data.db.AppDatabase
import com.example.data.privacy.SecureShredder
import com.example.data.repository.StatsRepository
import com.example.data.scan.FileScanner
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultPinCrypto
import com.example.data.vault.VaultRepository
import com.example.di.DefaultAppContainer
import com.example.di.LocalAppContainer
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.ui.components.CloudAiConsentDialog
import com.example.ui.theme.SafaiTheme
import com.example.ui.vault.PrivateVaultScreen
import com.example.ui.vault.PrivateVaultViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.DataOutputStream
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Phase2SecurityPrivacyTests {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsRepo: SettingsRepository

    private class InMemoryAesVaultCryptoManager : VaultCryptoManager() {
        private val ramKey: SecretKey by lazy {
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        }

        override fun getOrCreateKey(): SecretKey = ramKey
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepo = SettingsRepository(context)
        runBlocking { settingsRepo.update { AppSettings() } }
    }

    @After
    fun tearDown() {
        runBlocking { settingsRepo.update { AppSettings() } }
        db.close()
    }

    @Test
    fun vaultArchiveImportSanitizesPathTraversalAndContainsPreviewTempFiles() = runBlocking {
        val repo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = FileOps(context),
            cryptoManager = InMemoryAesVaultCryptoManager(),
            io = Dispatchers.Unconfined
        )

        val evilArchive = File(tempFolder.root, "traversal_test.safai-vault")
        val payload = "sensitive_bytes".toByteArray()
        evilArchive.outputStream().use { raw ->
            VaultPinCrypto.openPasswordEncryptingOutputStream(raw, "StrongPass#99").use { enc ->
                val dos = DataOutputStream(enc)
                dos.writeInt(1)
                dos.writeUTF("../../../etc/passwd.png")
                dos.writeUTF("IMAGE")
                dos.writeUTF("image/png")
                dos.writeUTF("/storage/emulated/0/../../../system/secret.png")
                dos.writeLong(1_730_000_000_000L)
                dos.writeLong(payload.size.toLong())
                dos.write(payload)
                dos.flush()
            }
        }

        val imported = repo.importEncryptedArchive(Uri.fromFile(evilArchive), "StrongPass#99")
        assertTrue(imported.isSuccess)
        assertEquals(1, imported.getOrNull())

        val stored = db.vaultDao().itemsFlow().first().single()
        assertFalse(stored.displayName.contains(".."))
        assertFalse(stored.displayName.contains('/'))
        assertEquals("passwd.png", stored.displayName)
        assertFalse(stored.originalPath.contains(".."))
        assertTrue(stored.originalPath.startsWith("imported://"))

        val previewFile = repo.decryptToTempFile(stored)
        assertNotNull(previewFile)
        val previewCacheCanonical = File(context.cacheDir, "vault_preview_tmp").canonicalPath
        assertTrue(previewFile!!.canonicalPath.startsWith(previewCacheCanonical + File.separator))
        assertTrue(previewFile.exists())

        repo.purgeTempPreviews()
        assertFalse(previewFile.exists())
    }

    @Test
    fun privateVaultLockPurgesTempPreviewsAndScreenAppliesFlagSecure() {
        val repo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = FileOps(context),
            cryptoManager = InMemoryAesVaultCryptoManager(),
            io = Dispatchers.Unconfined
        )
        val previewDir = File(context.cacheDir, "vault_preview_tmp").apply { mkdirs() }
        val dummyPreview = File(previewDir, "preview_99.jpg").apply { writeText("secret") }
        assertTrue(dummyPreview.exists())

        val vm = PrivateVaultViewModel(
            vaultRepository = repo,
            statsRepository = StatsRepository(
                scannedFileDao = db.scannedFileDao(),
                duplicateDao = db.duplicateDao(),
                recycleBinDao = db.recycleBinDao(),
                scanSessionDao = db.scanSessionDao(),
                ioDispatcher = Dispatchers.Unconfined
            )
        )
        vm.unlock()
        assertTrue(vm.isUnlocked.value)

        vm.lock()
        assertFalse(vm.isUnlocked.value)
        assertFalse(vm.isDecoyMode.value)
        assertFalse(dummyPreview.exists())

        var hostActivity: Activity? = null
        val testContainer = DefaultAppContainer(context)
        composeTestRule.setContent {
            hostActivity = LocalContext.current as? Activity
            CompositionLocalProvider(LocalAppContainer provides testContainer) {
                SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                    PrivateVaultScreen(
                        onNavigateBack = {},
                        onShowSnackbar = {},
                        viewModel = vm
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val flags = hostActivity?.window?.attributes?.flags ?: 0
        assertTrue((flags and WindowManager.LayoutParams.FLAG_SECURE) != 0)
        composeTestRule.onNodeWithTag("vault_recovery_warning")
            .performScrollTo()
            .assertIsDisplayed()
        testContainer.database.close()
    }

    @Test
    fun geminiAdvisorBlocksAllCloudAiCallsUntilExplicitConsentGranted() = runBlocking {
        val advisor = GeminiAdvisorService(settingsRepository = settingsRepo)

        val clutter = ClutterSummarySnapshot(
            freeBytes = 10_000_000_000L,
            totalBytes = 64_000_000_000L,
            duplicateGroups = 2,
            duplicateReclaimableBytes = 250_000_000L,
            junkBytes = 120_000_000L,
            recycleBinBytes = 0L,
            quickFoldersBytes = 50_000_000L,
            apkLeftoverBytes = 0L,
            healthScore = 82,
            sampleLargeNames = listOf("movie_backup.mp4")
        )
        val adviceRes = advisor.analyzeStorageClutter(clutter)
        assertTrue(adviceRes.isFailure)
        assertTrue(adviceRes.exceptionOrNull() is CloudAiConsentRequiredException)

        val audioFile = MediaFile(
            path = "/storage/emulated/0/Music/track_01.mp3",
            name = "track_01.mp3",
            sizeBytes = 4_000_000L,
            modifiedMs = 1_730_000_000L,
            category = MediaCategory.AUDIO,
            extension = "mp3",
            mime = "audio/mpeg"
        )
        val tagsRes = advisor.suggestAudioTagsBatch(listOf(audioFile))
        assertTrue(tagsRes.isFailure)
        assertTrue(tagsRes.exceptionOrNull() is CloudAiConsentRequiredException)

        val imgA = audioFile.copy(path = "/storage/emulated/0/DCIM/a.jpg", name = "a.jpg", category = MediaCategory.IMAGE, extension = "jpg")
        val imgB = audioFile.copy(path = "/storage/emulated/0/DCIM/b.jpg", name = "b.jpg", category = MediaCategory.IMAGE, extension = "jpg")
        val burstRes = advisor.pickBestBurstKeeper(listOf(imgA, imgB))
        assertTrue(burstRes.isFailure)
        assertTrue(burstRes.exceptionOrNull() is CloudAiConsentRequiredException)
    }

    @Test
    fun cloudAiConsentDialogTriggersOptInCallbackOnAllow() {
        var allowed = false
        var declined = false
        composeTestRule.setContent {
            SafaiTheme(settings = AppSettings(reduceMotion = true)) {
                CloudAiConsentDialog(
                    featureTitle = "Analyze Storage with Cloud AI",
                    sharedDataSummary = "Aggregate totals only.",
                    onAllowAndContinue = { allowed = true },
                    onDismiss = { declined = true }
                )
            }
        }
        composeTestRule.onNodeWithTag("cloud_ai_consent_allow_btn").performClick()
        assertTrue(allowed)
        assertFalse(declined)
    }

    @Test
    fun fileScannerClassifiesAndroidScopedFoldersAndSafGrants() = runBlocking {
        val root = tempFolder.newFolder("mock_storage")
        val androidData = File(root, "Android/data").apply { mkdirs() }
        File(androidData, "com.example.hidden/cache.bin").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(2048))
        }
        File(root, "Android/obb").apply { mkdirs() }
        val downloads = File(root, "Download").apply { mkdirs() }
        File(downloads, "manual.pdf").writeBytes(ByteArray(1024))

        val scanner = FileScanner(context)
        val delta = scanner.enumerateDelta(
            settings = AppSettings(skipHiddenFolders = false),
            cachedStamps = emptyMap(),
            cachedFilesByFolder = emptyMap(),
            scanId = 1L,
            rootOverride = root.absolutePath,
            onTick = { _, _ -> }
        )

        // Standard direct scan skips Android/data & Android/obb cleanly and surfaces them as RESTRICTED_BY_ANDROID
        assertEquals(1, delta.stubs.size)
        assertTrue(delta.stubs.single().path.endsWith("Download/manual.pdf"))

        val statuses = delta.folderAccessEntries.associateBy { it.displayName }
        assertEquals(FolderAccessStatus.RESTRICTED_BY_ANDROID, statuses["Android/data"]?.status)
        assertEquals(FolderAccessStatus.RESTRICTED_BY_ANDROID, statuses["Android/obb"]?.status)

        val inspectedWithSaf = scanner.inspectFolderAccessStatuses(
            settings = AppSettings(),
            rootOverride = root.absolutePath,
            persistedGrants = listOf(
                PersistedSafGrant(
                    uriString = "content://com.android.externalstorage.documents/tree/primary%3AAndroid%2Fdata%2Fcom.whatsapp",
                    displayPath = "${root.absolutePath}/Android/data/com.whatsapp",
                    isWritePermitted = true,
                    persistedAtMs = 100L
                )
            )
        ).associateBy { it.path }

        assertEquals(FolderAccessStatus.SAF_GRANTED, inspectedWithSaf[androidData.absolutePath]?.status)
        assertEquals(FolderAccessStatus.SCANNED, inspectedWithSaf[downloads.absolutePath]?.status)
    }

    @Test
    fun backupRulesExcludeVaultRecycleBinDatabaseAndSettings() {
        val resPkg = context.resources
        val backupXmlId = resPkg.getIdentifier("backup_rules", "xml", context.packageName)
        val extractionXmlId = resPkg.getIdentifier("data_extraction_rules", "xml", context.packageName)
        assertTrue(backupXmlId != 0)
        assertTrue(extractionXmlId != 0)

        fun collectExcludedPaths(xmlResId: Int): Set<String> {
            val out = mutableSetOf<String>()
            val parser = resPkg.getXml(xmlResId)
            while (parser.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "exclude") {
                    parser.getAttributeValue(null, "path")?.let { out += it }
                }
                parser.next()
            }
            return out
        }

        val expected = setOf("private_vault", "recycle_bin", "safai_db", "diagnostics.log", "datastore/safai_settings.preferences_pb")
        val backupExcludes = collectExcludedPaths(backupXmlId)
        val extractionExcludes = collectExcludedPaths(extractionXmlId)
        assertTrue(backupExcludes.containsAll(expected))
        assertTrue(extractionExcludes.containsAll(expected))
    }

    @Test
    fun secureShredderWipesUnlinksAndIncludesFlashDisclaimer() = runBlocking {
        val target = tempFolder.newFile("secret_doc.pdf").apply {
            writeBytes(ByteArray(8192) { 0x5A.toByte() })
        }
        val shredder = SecureShredder(ioDispatcher = Dispatchers.Unconfined)
        val media = MediaFile(
            path = target.absolutePath,
            name = target.name,
            sizeBytes = target.length(),
            modifiedMs = target.lastModified(),
            category = MediaCategory.DOCUMENT,
            extension = "pdf",
            mime = "application/pdf"
        )
        val res = shredder.shredFiles(listOf(media), passes = 2)
        assertEquals(1, res.shreddedCount)
        assertEquals(8192L, res.shreddedBytes)
        assertTrue(res.failures.isEmpty())
        assertFalse(target.exists())
        assertTrue(res.storageNote.contains("wear-leveling", ignoreCase = true))
    }
}
