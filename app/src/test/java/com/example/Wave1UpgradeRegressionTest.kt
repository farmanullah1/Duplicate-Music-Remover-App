package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.app.NotificationCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.PersistedSafGrant
import com.example.core.SafChildEntry
import com.example.core.SafTreeWalker
import com.example.data.cleaner.QuickFolderScanner
import com.example.data.cleaner.QuickFolderSource
import com.example.data.db.AppDatabase
import com.example.data.db.DuplicateGroupEntity
import com.example.data.db.DuplicateMemberEntity
import com.example.data.db.ScannedFileEntity
import com.example.data.db.SmartRuleEntity
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.data.rules.RuleActionType
import com.example.data.rules.RulePreviewDigest
import com.example.data.rules.RuleSourceType
import com.example.data.rules.SmartRulesRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.data.social.SocialMediaScanner
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.ScopedDeleteCoordinator
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultPinCrypto
import com.example.data.vault.VaultRepository
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.CleanupItemStatus
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import com.example.service.RulePreviewAlerts
import com.example.service.VaultBackupReminderPolicy
import com.example.ui.duplicates.DuplicatesViewModel
import com.example.ui.settings.VaultPinError
import com.example.ui.settings.VaultPinValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave1UpgradeRegressionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var fileOps: FileOps
    private lateinit var settingsRepository: SettingsRepository
    private val mainDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fileOps = FileOps(context)
        settingsRepository = SettingsRepository(context)
    }

    @After
    fun tearDown() {
        db.close()
        fileOps.trashDir.listFiles()?.forEach { it.deleteRecursively() }
        Dispatchers.resetMain()
    }

    private fun buildCleanupStack(): QuadStack {
        val recycleBin = RecycleBinManager(context, db.recycleBinDao(), fileOps, Dispatchers.IO)
        val trashUseCase = TrashUseCase(
            recycleBinManager = recycleBin,
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            recycleBinDao = db.recycleBinDao(),
            io = Dispatchers.IO,
            settingsRepository = settingsRepository
        )
        val historyRepo = CleanupHistoryRepository(
            dao = db.cleanupHistoryDao(),
            trashUseCase = trashUseCase,
            ioDispatcher = Dispatchers.IO
        )
        val statsRepo = StatsRepository(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            recycleBinDao = db.recycleBinDao(),
            scanSessionDao = db.scanSessionDao(),
            ioDispatcher = Dispatchers.IO
        )
        val safeCleanup = SafeCleanupUseCase(
            context = context,
            recycleBinManager = recycleBin,
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            settingsRepository = settingsRepository,
            cleanupHistoryRepository = historyRepo,
            statsRepository = statsRepo,
            io = Dispatchers.IO
        )
        return QuadStack(trashUseCase, historyRepo, statsRepo, safeCleanup)
    }

    private data class QuadStack(
        val trashUseCase: TrashUseCase,
        val historyRepo: CleanupHistoryRepository,
        val statsRepo: StatsRepository,
        val safeCleanup: SafeCleanupUseCase
    )

    @Test
    fun appSettings_digestAndVaultBackupHelpers_andPrivacySafeEncodeDecode() = runBlocking {
        val dayMs = 86_400_000L
        val now = 1_800_000_000_000L

        assertEquals(0, SettingsRepository.normalizeVaultBackupDays(0))
        assertEquals(14, SettingsRepository.normalizeVaultBackupDays(14))
        assertEquals(90, SettingsRepository.normalizeVaultBackupDays(90))
        assertEquals(30, SettingsRepository.normalizeVaultBackupDays(45))
        assertEquals(30, SettingsRepository.normalizeVaultBackupDays(-7))

        val defaults = AppSettings()
        assertTrue(defaults.autoCleanRequireRuleApproval)
        assertEquals(30, defaults.vaultBackupReminderDays)
        assertFalse(defaults.hasPendingRuleDigest)
        assertTrue(defaults.isVaultBackupOverdue(now))
        assertFalse(defaults.isVaultBackupBannerSnoozed(now))
        assertFalse(defaults.hasNewVaultItemsSinceBackup)

        val disabled = defaults.copy(vaultBackupReminderDays = 0)
        assertFalse(disabled.isVaultBackupOverdue(now))

        val fresh = defaults.copy(lastVaultBackupAtMs = now - 5 * dayMs)
        assertFalse(fresh.isVaultBackupOverdue(now))
        val overdue = defaults.copy(lastVaultBackupAtMs = now - 31 * dayMs)
        assertTrue(overdue.isVaultBackupOverdue(now))
        assertTrue(fresh.copy(lastVaultItemAddedAtMs = now - dayMs).hasNewVaultItemsSinceBackup)
        assertFalse(fresh.copy(lastVaultItemAddedAtMs = now - 10 * dayMs).hasNewVaultItemsSinceBackup)

        val snoozed = defaults.copy(vaultBackupBannerDismissedAtMs = now - 2 * dayMs)
        assertTrue(snoozed.isVaultBackupBannerSnoozed(now))
        assertFalse(snoozed.isVaultBackupBannerSnoozed(now + 6 * dayMs))

        val withDigest = defaults.copy(
            autoCleanRequireRuleApproval = false,
            vaultBackupReminderDays = 60,
            pendingRuleDigestId = 1234L,
            pendingRuleDigestAtMs = now,
            pendingRuleDigestRuleCount = 2,
            pendingRuleDigestSafeCount = 3,
            pendingRuleDigestSafeBytes = 300L,
            pendingRuleDigestPermanentCount = 1,
            pendingRuleDigestPermanentBytes = 100L,
            lastVaultBackupAtMs = now - dayMs,
            lastVaultItemAddedAtMs = now,
            vaultBackupBannerDismissedAtMs = now,
            lastVaultBackupReminderNotifiedAtMs = now
        )
        assertTrue(withDigest.hasPendingRuleDigest)
        assertEquals(4, withDigest.pendingRuleDigestTotalCount)
        assertEquals(400L, withDigest.pendingRuleDigestTotalBytes)

        val afterSafe = withDigest.clearedSafeRuleDigest(remainingPermanentRuleCount = 1)
        assertTrue(afterSafe.hasPendingRuleDigest)
        assertEquals(0, afterSafe.pendingRuleDigestSafeCount)
        assertEquals(1, afterSafe.pendingRuleDigestPermanentCount)
        assertFalse(withDigest.clearedRuleDigest().hasPendingRuleDigest)

        val encoded = SettingsRepository.encode(withDigest)
        assertFalse(encoded.contains("lastVaultBackupAtMs"))
        assertFalse(encoded.contains("lastVaultItemAddedAtMs"))
        assertFalse(encoded.contains("vaultBackupBannerDismissedAtMs"))
        assertFalse(encoded.contains("lastVaultBackupReminderNotifiedAtMs"))
        assertFalse(encoded.contains("pendingRuleDigest"))

        val decoded = SettingsRepository.decode(encoded)
        assertFalse(decoded.autoCleanRequireRuleApproval)
        assertEquals(60, decoded.vaultBackupReminderDays)
        assertEquals(0L, decoded.lastVaultBackupAtMs)
        assertEquals(0L, decoded.pendingRuleDigestId)

        settingsRepository.update { withDigest }
        val persisted = settingsRepository.flow.first()
        assertEquals(1234L, persisted.pendingRuleDigestId)
        assertEquals(3, persisted.pendingRuleDigestSafeCount)
        assertEquals(60, persisted.vaultBackupReminderDays)
        assertEquals(now - dayMs, persisted.lastVaultBackupAtMs)
    }

    @Test
    fun duplicatesViewModel_setMatchTypeFiltersAndResetClears() = runBlocking {
        val stack = buildCleanupStack()
        val f1 = ScannedFileEntity(
            path = "/storage/emulated/0/a.jpg", name = "a.jpg", sizeBytes = 100, modifiedMs = 10,
            category = MediaCategory.IMAGE.name, mime = "image/jpeg", extension = "jpg",
            durationMs = null, bitrateKbps = null, sampleRateHz = null, title = null, artist = null,
            album = null, width = 100, height = 100, quickHash = "q1", fullHash = "h1", pHash = 1L,
            uri = null, lastSeenScanId = 1
        )
        val f2 = f1.copy(path = "/storage/emulated/0/b.jpg", name = "b.jpg")
        val f3 = f1.copy(path = "/storage/emulated/0/c.jpg", name = "c.jpg", fullHash = "h2", pHash = 2L)
        val f4 = f1.copy(path = "/storage/emulated/0/d.jpg", name = "d.jpg", fullHash = "h3", pHash = 3L)
        db.scannedFileDao().upsertAll(listOf(f1, f2, f3, f4))

        val exactGroupId = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.IMAGE.name,
                matchType = MatchType.EXACT_CONTENT.name,
                score = 1.0f,
                reclaimableBytes = 100,
                scanId = 1
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(exactGroupId, f1.path, true, "keep"),
                DuplicateMemberEntity(exactGroupId, f2.path, false, "dup")
            )
        )
        val similarGroupId = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.IMAGE.name,
                matchType = MatchType.SIMILAR_IMAGE.name,
                score = 0.85f,
                reclaimableBytes = 100,
                scanId = 1
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(similarGroupId, f3.path, true, "keep"),
                DuplicateMemberEntity(similarGroupId, f4.path, false, "sim")
            )
        )

        val fileRepo = FileRepository(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            exclusionDao = db.exclusionDao(),
            ioDispatcher = Dispatchers.IO,
            defaultDispatcher = Dispatchers.Default
        )
        val vm = DuplicatesViewModel(fileRepo, stack.trashUseCase, settingsRepository)

        val initial = withTimeout(5_000L) { vm.uiState.first { it.allGroups.size == 2 } }
        assertEquals(2, initial.filteredGroups.size)

        vm.setMatchType(MatchType.EXACT_CONTENT)
        val exactOnly = withTimeout(5_000L) {
            vm.uiState.first { it.selectedMatchType == MatchType.EXACT_CONTENT && it.filteredGroups.size == 1 }
        }
        assertEquals(exactGroupId, exactOnly.filteredGroups.single().id)

        vm.resetFilters()
        val restored = withTimeout(5_000L) {
            vm.uiState.first { it.selectedMatchType == null && it.filteredGroups.size == 2 }
        }
        assertEquals(2, restored.filteredGroups.size)
    }

    @Test
    fun smartRulesRepository_digestDryRun_andApprovedSafeRules_onlyExecutesRecycleBinIdempotently() = runBlocking {
        val stack = buildCleanupStack()
        val vaultRepo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = fileOps,
            cryptoManager = VaultCryptoManager(),
            io = Dispatchers.IO
        )
        val repo = SmartRulesRepository(
            smartRuleDao = db.smartRuleDao(),
            scannedFileDao = db.scannedFileDao(),
            quickFolderScanner = QuickFolderScanner(Dispatchers.IO),
            socialMediaScanner = SocialMediaScanner(),
            settingsRepository = settingsRepository,
            trashUseCase = stack.trashUseCase,
            vaultRepository = vaultRepo,
            cleanupHistoryRepository = stack.historyRepo,
            statsRepository = stack.statsRepo,
            ioDispatcher = Dispatchers.IO,
            safeCleanupUseCase = stack.safeCleanup
        )

        val root = tempFolder.newFolder("rules_root")
        val download = File(root, "Download").apply { mkdirs() }
        val oldMs = System.currentTimeMillis() - 40L * 86_400_000L
        val safeFile = File(download, "old_safe_report.bin").apply {
            writeBytes(ByteArray(128) { 1 })
            setLastModified(oldMs)
        }
        val permFile = File(download, "old_perm_temp.bin").apply {
            writeBytes(ByteArray(256) { 2 })
            setLastModified(oldMs)
        }

        val now = System.currentTimeMillis()
        repo.saveRule(
            SmartRuleEntity(
                name = "Safe downloads",
                sourceType = RuleSourceType.DOWNLOADS.name,
                minAgeDays = 14,
                minSizeMb = 0,
                nameContains = "safe",
                actionType = RuleActionType.RECYCLE_BIN.name,
                enabled = true,
                includeInAutoClean = true,
                createdAtMs = now
            )
        )
        val permRuleId = repo.saveRule(
            SmartRuleEntity(
                name = "Permanent downloads",
                sourceType = RuleSourceType.DOWNLOADS.name,
                minAgeDays = 14,
                minSizeMb = 0,
                nameContains = "perm",
                actionType = RuleActionType.DELETE_PERMANENT.name,
                enabled = true,
                includeInAutoClean = true,
                createdAtMs = now - 1000L
            )
        )

        val digest = repo.buildAutoCleanDigest(nowMs = now, persist = true, rootOverride = root)
        assertTrue(safeFile.exists())
        assertTrue(permFile.exists())
        assertEquals(1, digest.safeRuleCount)
        assertEquals(1, digest.safeFileCount)
        assertEquals(128L, digest.safeBytes)
        assertEquals(1, digest.permanentRuleCount)
        assertEquals(1, digest.permanentFileCount)
        assertEquals(256L, digest.permanentBytes)

        val afterDigestSettings = settingsRepository.flow.first()
        assertEquals(digest.digestId, afterDigestSettings.pendingRuleDigestId)
        assertEquals(1, afterDigestSettings.pendingRuleDigestSafeCount)
        assertEquals(1, afterDigestSettings.pendingRuleDigestPermanentCount)

        val approved = repo.executeApprovedSafeRules(digest.digestId, rootOverride = root)
        assertEquals(1, approved.executedRules)
        assertEquals(1, approved.movedCount)
        assertEquals(128L, approved.bytesMoved)
        assertEquals(1, approved.remainingPermanentRuleCount)
        assertFalse("RECYCLE_BIN file should be moved to trash", safeFile.exists())
        assertTrue("DELETE_PERMANENT file must stay untouched", permFile.exists())

        val afterApproveSettings = settingsRepository.flow.first()
        assertEquals(0, afterApproveSettings.pendingRuleDigestSafeCount)
        assertEquals(1, afterApproveSettings.pendingRuleDigestPermanentCount)

        // Add another matching safe file and replay the exact same digestId — idempotency skips it.
        val lateSafeFile = File(download, "late_safe_report.bin").apply {
            writeBytes(ByteArray(64) { 3 })
            setLastModified(oldMs)
        }
        val replay = repo.executeApprovedSafeRules(digest.digestId, rootOverride = root)
        assertEquals(0, replay.executedRules)
        assertEquals(0, replay.movedCount)
        assertTrue("Replayed digestId must be a no-op via operationKey", lateSafeFile.exists())

        // Zero-match digest clears any stale persisted digest.
        repo.toggleRule(permRuleId, false)
        lateSafeFile.delete()
        val emptyDigest = repo.buildAutoCleanDigest(nowMs = now + 5_000L, persist = true, rootOverride = root)
        assertFalse(emptyDigest.hasMatches)
        assertFalse(settingsRepository.flow.first().hasPendingRuleDigest)
    }

    @Test
    fun rulePreviewAlerts_omitsApproveActionForPermanentOnly_andIncludesForSafe() {
        val app = context.applicationContext as Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = context.getSystemService(NotificationManager::class.java)
        val shadowNm = Shadows.shadowOf(nm)

        val permOnly = RulePreviewDigest(
            digestId = 100L,
            generatedAtMs = 100L,
            matchedRuleCount = 1,
            safeRuleCount = 0,
            safeFileCount = 0,
            safeBytes = 0L,
            permanentRuleCount = 1,
            permanentFileCount = 2,
            permanentBytes = 2048L
        )
        assertTrue(RulePreviewAlerts.postPreviewNotification(context, permOnly))
        val permNotif = shadowNm.getNotification(RulePreviewAlerts.NOTIFICATION_ID_PREVIEW)
        assertNotNull(permNotif)
        val permActions = permNotif.actions?.mapNotNull { it.title?.toString() }.orEmpty()
        assertEquals(1, permActions.size)
        assertFalse(permActions.any { it.contains("Approve", ignoreCase = true) })

        val mixed = permOnly.copy(
            digestId = 200L,
            matchedRuleCount = 2,
            safeRuleCount = 1,
            safeFileCount = 3,
            safeBytes = 4096L
        )
        assertTrue(RulePreviewAlerts.postPreviewNotification(context, mixed))
        val mixedNotif = shadowNm.getNotification(RulePreviewAlerts.NOTIFICATION_ID_PREVIEW)
        assertNotNull(mixedNotif)
        val mixedActions = mixedNotif.actions?.mapNotNull { it.title?.toString() }.orEmpty()
        assertEquals(2, mixedActions.size)
        assertTrue(mixedActions.any { it.contains("Approve", ignoreCase = true) })
    }

    @Test
    fun safTreeWalker_restrictedPaths_bounds_cycles_readOnly_andEmptyDirs() = runBlocking {
        assertTrue(SafTreeWalker.isRestrictedPath("/storage/emulated/0/Android/data"))
        assertTrue(SafTreeWalker.isRestrictedPath("/storage/emulated/0/Android/data/com.foo/files"))
        assertTrue(SafTreeWalker.isRestrictedPath("/storage/emulated/0/Android/obb/com.bar"))
        assertTrue(SafTreeWalker.isRestrictedPath("Android/sandbox/x"))
        assertFalse(SafTreeWalker.isRestrictedPath("/storage/emulated/0/Download"))
        assertFalse(SafTreeWalker.isRestrictedPath("/storage/emulated/0/Android/media/com.whatsapp"))

        val treeUri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")
        val docUri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload%2Fa.tmp")
        val mediaUri = Uri.parse("content://media/external/images/media/42")
        val fileUri = Uri.parse("file:///storage/emulated/0/Download/a.tmp")
        assertTrue(SafTreeWalker.isSafDocumentUri(context, treeUri))
        assertTrue(SafTreeWalker.isSafDocumentUri(context, docUri))
        assertFalse(SafTreeWalker.isSafDocumentUri(context, mediaUri))
        assertFalse(SafTreeWalker.isSafDocumentUri(context, fileUri))

        val dirMime = DocumentsContract.Document.MIME_TYPE_DIR
        val delFlag = DocumentsContract.Document.FLAG_SUPPORTS_DELETE

        // Depth cap marks truncated and withholds emptyDirectories.
        val depthGraph = mapOf(
            "root" to listOf(SafChildEntry("d1", "d1", dirMime, 0, 1, delFlag)),
            "d1" to listOf(SafChildEntry("d2", "d2", dirMime, 0, 1, delFlag)),
            "d2" to listOf(SafChildEntry("f", "f.tmp", "text/plain", 10, 1, delFlag))
        )
        val depthRes = SafTreeWalker.walkWithProvider(
            treeUri = treeUri,
            rootDocId = "root",
            rootDisplayPath = "/storage/emulated/0/Download",
            isWritePermitted = true,
            maxDepth = 1
        ) { depthGraph[it].orEmpty() }
        assertTrue(depthRes.truncated)
        assertTrue(depthRes.emptyDirectories.isEmpty())
        assertTrue(depthRes.files.isEmpty())

        // Entry cap marks truncated.
        val wideGraph = mapOf(
            "root" to (1..5).map { i -> SafChildEntry("f$i", "f$i.tmp", "text/plain", 10, 1, delFlag) }
        )
        val wideRes = SafTreeWalker.walkWithProvider(
            treeUri = treeUri,
            rootDocId = "root",
            rootDisplayPath = "/storage/emulated/0/Download",
            isWritePermitted = true,
            maxEntries = 3
        ) { wideGraph[it].orEmpty() }
        assertTrue(wideRes.truncated)
        assertEquals(3, wideRes.files.size)

        // Cycle guard terminates without duplicating nodes; read-only flags propagate; empty dirs detected.
        val complexGraph = mapOf(
            "root" to listOf(
                SafChildEntry("emptyOuter", "emptyOuter", dirMime, 0, 1, delFlag),
                SafChildEntry("nonEmpty", "nonEmpty", dirMime, 0, 1, delFlag),
                SafChildEntry("cycA", "cycA", dirMime, 0, 1, delFlag),
                SafChildEntry("fDel", "del.log", "text/plain", 5, 1, delFlag),
                SafChildEntry("fRo", "ro.log", "text/plain", 5, 1, 0)
            ),
            "emptyOuter" to listOf(SafChildEntry("emptyInner", "emptyInner", dirMime, 0, 1, delFlag)),
            "emptyInner" to emptyList(),
            "nonEmpty" to listOf(SafChildEntry("inside", "keep.txt", "text/plain", 5, 1, delFlag)),
            "cycA" to listOf(SafChildEntry("cycB", "cycB", dirMime, 0, 1, delFlag)),
            "cycB" to listOf(SafChildEntry("cycA", "cycA", dirMime, 0, 1, delFlag))
        )
        val complexRes = SafTreeWalker.walkWithProvider(
            treeUri = treeUri,
            rootDocId = "root",
            rootDisplayPath = "/storage/emulated/0/Download",
            isWritePermitted = true
        ) { complexGraph[it].orEmpty() }
        assertFalse(complexRes.truncated)
        val delNode = complexRes.files.first { it.documentId == "fDel" }
        val roNode = complexRes.files.first { it.documentId == "fRo" }
        assertTrue(delNode.canDelete)
        assertFalse(roNode.canDelete)
        val emptyIds = complexRes.emptyDirectories.map { it.documentId }.toSet()
        assertTrue("emptyOuter" in emptyIds)
        assertTrue("emptyInner" in emptyIds)
        assertFalse("nonEmpty" in emptyIds)

        // Grant without write permission forces canDelete = false even with FLAG_SUPPORTS_DELETE.
        val readOnlyGrantRes = SafTreeWalker.walkWithProvider(
            treeUri = treeUri,
            rootDocId = "root",
            rootDisplayPath = "/storage/emulated/0/Download",
            isWritePermitted = false
        ) { complexGraph[it].orEmpty() }
        assertTrue(readOnlyGrantRes.files.none { it.canDelete })

        // Relative parent segments and traversal guards.
        assertEquals(
            listOf("sub", "deep"),
            SafTreeWalker.computeRelativeParentSegments("/storage/emulated/0/Download", "/storage/emulated/0/Download/sub/deep/a.pdf")
        )
        assertEquals(
            emptyList<String>(),
            SafTreeWalker.computeRelativeParentSegments("/storage/emulated/0/Download", "/storage/emulated/0/Download/a.pdf")
        )
        assertNull(SafTreeWalker.computeRelativeParentSegments("/storage/emulated/0/Download", "/storage/emulated/0/Download/../evil.pdf"))
        assertNull(SafTreeWalker.computeRelativeParentSegments("/storage/emulated/0/Download", "/storage/emulated/0/Downloads/a.pdf"))
        assertNull(SafTreeWalker.computeRelativeParentSegments("/storage/emulated/0/Download", "/storage/emulated/0/Download/a\u0000b/x.pdf"))

        // Deepest writable grant selection.
        val grants = listOf(
            PersistedSafGrant("u1", "/storage/emulated/0", true, 1L),
            PersistedSafGrant("u2", "/storage/emulated/0/Download", true, 2L),
            PersistedSafGrant("u3", "/storage/emulated/0/Download/Work", false, 3L)
        )
        assertEquals("u2", SafTreeWalker.findDeepestWritableGrant("/storage/emulated/0/Download/Work/a.pdf", grants)?.uriString)
        assertNull(SafTreeWalker.findDeepestWritableGrant("/sdcard/Other/a.pdf", grants))

        // QuickFolderScanner SAF source classification.
        assertEquals(
            QuickFolderSource.WHATSAPP,
            QuickFolderScanner.classifySafSource("/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/a.jpg", "/storage/emulated/0/Android/media/com.whatsapp")
        )
        assertEquals(
            QuickFolderSource.SCREENSHOTS,
            QuickFolderScanner.classifySafSource("/storage/emulated/0/Pictures/Screenshots/s.png", "/storage/emulated/0/Pictures/Screenshots")
        )
        assertEquals(
            QuickFolderSource.DOWNLOADS,
            QuickFolderScanner.classifySafSource("/storage/emulated/0/Download/a.pdf", "/storage/emulated/0/Download")
        )
        assertEquals(
            QuickFolderSource.GRANTED,
            QuickFolderScanner.classifySafSource("/storage/1234-5678/Backups/a.zip", "/storage/1234-5678/Backups")
        )
    }

    @Test
    fun scopedDeleteCoordinator_andSafeCleanupUseCase_guardSafAndContentDirectoryUris() = runBlocking {
        val safFileUri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload%2Fx.tmp")
        val safDirUri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload%2Fempty")

        assertNull(ScopedDeleteCoordinator.buildDeleteIntentSender(context, listOf(safFileUri)))

        val stack = buildCleanupStack()
        val dirFile = MediaFile(
            path = safDirUri.toString(),
            name = "empty",
            sizeBytes = 0L,
            modifiedMs = 1_000L,
            category = MediaCategory.OTHER,
            mime = DocumentsContract.Document.MIME_TYPE_DIR,
            extension = "",
            uri = safDirUri.toString()
        )
        val trashSummary = stack.safeCleanup.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "TEST_SAF",
            summaryTitle = "Trash SAF dir",
            candidates = listOf(CleanupCandidate(file = dirFile, isDirectory = true)),
            operationKey = "test_saf_dir_trash"
        )
        assertEquals(0, trashSummary.succeededCount)
        assertTrue(trashSummary.outcomes.all { it.status == CleanupItemStatus.FAILED })

        val permSummary = stack.safeCleanup.execute(
            action = CleanupAction.DELETE_PERMANENT,
            toolSource = "TEST_SAF",
            summaryTitle = "Delete SAF dir",
            candidates = listOf(CleanupCandidate(file = dirFile, isDirectory = true)),
            operationKey = "test_saf_dir_perm"
        )
        assertEquals(0, permSummary.succeededCount)
    }

    @Test
    fun vaultBackupReminderPolicy_respectsCadenceEmptyVault_andBuildsSecretDiscreetNotification() {
        val dayMs = 86_400_000L
        val now = 1_800_000_000_000L

        val overdue = AppSettings(vaultBackupReminderDays = 30, lastVaultBackupAtMs = 0L)
        assertFalse(VaultBackupReminderPolicy.shouldNotify(overdue, vaultItemCount = 0, nowMs = now))
        assertFalse(VaultBackupReminderPolicy.shouldNotify(overdue.copy(vaultBackupReminderDays = 0), vaultItemCount = 3, nowMs = now))
        assertFalse(VaultBackupReminderPolicy.shouldNotify(overdue.copy(lastVaultBackupAtMs = now - 5 * dayMs), vaultItemCount = 3, nowMs = now))
        assertTrue(VaultBackupReminderPolicy.shouldNotify(overdue, vaultItemCount = 3, nowMs = now))
        assertFalse(
            VaultBackupReminderPolicy.shouldNotify(
                overdue.copy(lastVaultBackupReminderNotifiedAtMs = now - 10 * dayMs),
                vaultItemCount = 3,
                nowMs = now
            )
        )
        assertTrue(
            VaultBackupReminderPolicy.shouldNotify(
                overdue.copy(lastVaultBackupReminderNotifiedAtMs = now - 30 * dayMs),
                vaultItemCount = 3,
                nowMs = now
            )
        )

        val discreetNotif = VaultBackupReminderPolicy.buildNotification(context, isDisguised = true)
        assertEquals(NotificationCompat.VISIBILITY_SECRET, discreetNotif.visibility)
        val discreetTitle = discreetNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val discreetText = discreetNotif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertFalse("Discreet title must not mention vault", discreetTitle.contains("vault", ignoreCase = true))
        assertFalse("Discreet body must not mention vault", discreetText.contains("vault", ignoreCase = true))
        assertFalse("Discreet body must not mention pin", discreetText.contains("pin", ignoreCase = true))

        val normalNotif = VaultBackupReminderPolicy.buildNotification(context, isDisguised = false)
        assertEquals(NotificationCompat.VISIBILITY_SECRET, normalNotif.visibility)
        val normalTitle = normalNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        assertTrue(normalTitle.contains("Vault", ignoreCase = true))
    }

    @Test
    fun vaultPinValidator_andVaultPinCrypto_enforceGuidedValidationRules() {
        assertEquals(VaultPinError.REAL_SHORT, VaultPinValidator.validateCreate("123", "", true))
        assertEquals(VaultPinError.REAL_SHORT, VaultPinValidator.validateCreate("12a4", "", true))
        assertEquals(VaultPinError.DECOY_SHORT, VaultPinValidator.validateCreate("1234", "99", true))
        assertEquals(VaultPinError.DECOY_SAME_AS_REAL, VaultPinValidator.validateCreate("1234", "1234", true))
        assertEquals(VaultPinError.ACK_REQUIRED, VaultPinValidator.validateCreate("1234", "5678", false))
        assertNull(VaultPinValidator.validateCreate("1234", "", true))
        assertNull(VaultPinValidator.validateCreate("1234", "5678", true))

        assertEquals(VaultPinError.REAL_MISMATCH, VaultPinValidator.validateConfirm("1234", "", "1235", ""))
        assertEquals(VaultPinError.DECOY_MISMATCH, VaultPinValidator.validateConfirm("1234", "5678", "1234", "5679"))
        assertNull(VaultPinValidator.validateConfirm("1234", "", "1234", ""))
        assertNull(VaultPinValidator.validateConfirm("1234", "5678", "1234", "5678"))
        assertEquals("••••", VaultPinValidator.maskedSummary("1234"))

        val salt = VaultPinCrypto.generateSaltHex()
        val hash = VaultPinCrypto.hashPin("2468", salt)
        assertTrue(VaultPinCrypto.verifyPin("2468", salt, hash))
        assertFalse(VaultPinCrypto.verifyPin("1357", salt, hash))
    }
}
