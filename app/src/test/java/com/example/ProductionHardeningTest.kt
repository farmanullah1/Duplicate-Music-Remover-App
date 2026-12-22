package com.example

import android.app.Application
import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.app.RemoteAction
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ProtectedPathMatcher
import com.example.data.cleaner.FolderZipArchiver
import com.example.data.cleaner.QuickFolderScanner
import com.example.data.compress.MediaCompressor
import com.example.data.db.AppDatabase
import com.example.data.db.DuplicateGroupEntity
import com.example.data.db.DuplicateMemberEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.db.ScannedFileEntity
import com.example.data.db.SmartRuleEntity
import com.example.data.db.VaultItemEntity
import com.example.data.privacy.SecureShredder
import com.example.data.repository.CleanupHistoryRepository
import com.example.data.repository.FileRepository
import com.example.data.repository.StatsRepository
import com.example.data.rules.RuleActionType
import com.example.data.rules.RuleSourceType
import com.example.data.rules.SmartRulesRepository
import com.example.data.scan.FileScanner
import com.example.data.scan.ScanProgress
import com.example.data.scan.ScanState
import com.example.data.settings.SettingsRepository
import com.example.data.social.SocialMediaScanner
import com.example.data.storage.StorageAnalyzer
import com.example.data.storage.StorageIndexHolder
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.ScopedDeleteCoordinator
import com.example.data.trash.ScopedDeletePrompter
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultRepository
import com.example.domain.model.MatchType
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.CleanupAction
import com.example.domain.usecase.CleanupCandidate
import com.example.domain.usecase.CleanupItemStatus
import com.example.domain.usecase.SafeCleanupUseCase
import com.example.domain.usecase.TrashUseCase
import com.example.ui.clean.CleanHubViewModel
import com.example.ui.storage.StorageTrashSummary
import com.example.ui.storage.StorageViewModel
import com.example.ui.storage.formatStorageTrashFeedback
import com.example.ui.tools.ToolsHubViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ProductionHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var fileOps: FileOps
    private lateinit var settingsRepository: SettingsRepository
    private val mainDispatcher = UnconfinedTestDispatcher()

    private class InMemoryAesCrypto : VaultCryptoManager() {
        private val key: SecretKey by lazy {
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        }

        override fun getOrCreateKey(): SecretKey = key
    }

    private class RecoverableDeleteProvider(
        private val appContext: Context,
        private val backingFiles: Map<String, File>
    ) : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val file = backingFiles[uri.lastPathSegment]
                ?: throw IllegalArgumentException("Unknown URI: $uri")
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            val pending = PendingIntent.getActivity(
                appContext,
                1001,
                Intent(Intent.ACTION_VIEW),
                PendingIntent.FLAG_IMMUTABLE
            )
            val action = RemoteAction(
                Icon.createWithData(ByteArray(1), 0, 1),
                "Delete",
                "Approve deletion",
                pending
            )
            throw RecoverableSecurityException(
                SecurityException("User consent required for $uri"),
                "Allow Safai to delete this item?",
                action
            )
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? = null

        override fun getType(uri: Uri): String = "application/octet-stream"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private class DenyDeleteProvider : ContentProvider() {
        override fun onCreate(): Boolean = true
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? = null

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private fun registerProvider(authority: String, provider: ContentProvider) {
        val info = ProviderInfo().apply {
            this.authority = authority
            this.packageName = context.packageName
            this.exported = true
        }
        provider.attachInfo(context, info)
        ShadowContentResolver.registerProviderInternal(authority, provider)
    }

    private data class Pipeline(
        val recycleBinManager: RecycleBinManager,
        val trashUseCase: TrashUseCase,
        val historyRepository: CleanupHistoryRepository,
        val safeCleanupUseCase: SafeCleanupUseCase
    )

    private fun buildPipeline(prompter: ScopedDeletePrompter? = null): Pipeline {
        val recycleBinManager = RecycleBinManager(
            ctx = context,
            dao = db.recycleBinDao(),
            fileOps = fileOps,
            io = mainDispatcher,
            scopedDeletePrompter = prompter
        )
        val trashUseCase = TrashUseCase(
            recycleBinManager = recycleBinManager,
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            recycleBinDao = db.recycleBinDao(),
            io = mainDispatcher,
            context = context,
            settingsRepository = settingsRepository,
            scopedDeletePrompter = prompter
        )
        val historyRepository = CleanupHistoryRepository(
            dao = db.cleanupHistoryDao(),
            trashUseCase = trashUseCase,
            ioDispatcher = mainDispatcher
        )
        val safeCleanupUseCase = SafeCleanupUseCase(
            context = context,
            recycleBinManager = recycleBinManager,
            fileOps = fileOps,
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            scanSessionDao = db.scanSessionDao(),
            settingsRepository = settingsRepository,
            cleanupHistoryRepository = historyRepository,
            io = mainDispatcher,
            scopedDeletePrompter = prompter
        )
        return Pipeline(recycleBinManager, trashUseCase, historyRepository, safeCleanupUseCase)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        StorageIndexHolder.cachedIndex = null
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fileOps = FileOps(context)
        fileOps.trashDir.listFiles()?.forEach { it.deleteRecursively() }
        settingsRepository = SettingsRepository(context)
    }

    @After
    fun tearDown() {
        StorageIndexHolder.cachedIndex = null
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun storageViewModel_routesThroughSafeCleanup_blocksProtected_recordsHistory_andRollsBack() = runBlocking {
        val pipeline = buildPipeline()
        val protectedDir = tempFolder.newFolder("FamilyArchive")
        val protectedFile = File(protectedDir, "birth_cert.pdf").apply { writeBytes(ByteArray(512) { 1 }) }
        val normalFile = tempFolder.newFile("old_export.bin").apply { writeBytes(ByteArray(2048) { 7 }) }

        settingsRepository.update { it.copy(protectedFolders = setOf(protectedDir.absolutePath)) }
        db.scanSessionDao().insert(
            ScanSessionEntity(
                startedAt = 1000L,
                finishedAt = 2000L,
                filesScanned = 2,
                groupsFound = 0,
                reclaimableBytes = 0L,
                unreadableFiles = 0,
                movedToTrashBytes = 0L
            )
        )

        val vm = StorageViewModel(
            storageAnalyzer = StorageAnalyzer(FileScanner(context)),
            safeCleanupUseCase = pipeline.safeCleanupUseCase,
            trashUseCase = pipeline.trashUseCase,
            ioDispatcher = mainDispatcher
        )

        vm.setNodeSelected(protectedFile.absolutePath, true)
        vm.setNodeSelected(normalFile.absolutePath, true)

        val firstDeferred = CompletableDeferred<StorageTrashSummary>()
        vm.moveSelectedToTrashDetailed(operationKey = "storage-op-1") { firstDeferred.complete(it) }
        val first = withTimeout(5_000L) { firstDeferred.await() }

        assertEquals(1, first.movedCount)
        assertEquals(1, first.blockedProtectedCount)
        assertEquals(1, first.trashIds.size)
        assertFalse(first.isDuplicateOperation)
        assertTrue("Protected file must remain untouched", protectedFile.exists())
        assertFalse("Unprotected file must be moved to Recycle Bin", normalFile.exists())

        val history = db.cleanupHistoryDao().recent()
        assertEquals(1, history.size)
        assertEquals(StorageViewModel.TOOL_SOURCE_STORAGE_EXPLORER, history.first().toolSource)
        assertEquals("storage-op-1", history.first().operationKey)
        assertEquals(2048L, history.first().movedToTrashBytes)

        val session = db.scanSessionDao().latestSnapshot()
        assertNotNull(session)
        assertEquals(2048L, session!!.movedToTrashBytes)

        // Idempotency: replaying the same operationKey must not create a second history row.
        val replayDeferred = CompletableDeferred<StorageTrashSummary>()
        vm.moveNodesToTrashDetailed(listOf(normalFile.absolutePath), operationKey = "storage-op-1") {
            replayDeferred.complete(it)
        }
        val replay = withTimeout(5_000L) { replayDeferred.await() }
        assertTrue(replay.isDuplicateOperation)
        assertEquals(1, db.cleanupHistoryDao().recent().size)

        // Rollback via CleanupHistoryRepository restores the trashed file back to disk.
        val rollback = pipeline.historyRepository.rollbackRun(history.first().id)
        assertEquals(1, rollback.restoredCount)
        assertTrue(normalFile.exists())
        assertEquals(2048L, normalFile.length())
    }

    @Test
    fun storageViewModel_directoryTrashPreservesProtectedSubfolder_andFeedbackIsHonestOnZeroMoved() = runBlocking {
        val pipeline = buildPipeline()
        val parentDir = tempFolder.newFolder("DownloadsDump")
        val keepSub = File(parentDir, "KeepSafe").apply { mkdirs() }
        val keepFile = File(keepSub, "tax.pdf").apply { writeBytes(ByteArray(300) { 3 }) }
        val cleanFile = File(parentDir, "temp.log").apply { writeBytes(ByteArray(400) { 4 }) }

        settingsRepository.update { it.copy(protectedFolders = setOf(keepSub.absolutePath)) }

        val vm = StorageViewModel(
            storageAnalyzer = StorageAnalyzer(FileScanner(context)),
            safeCleanupUseCase = pipeline.safeCleanupUseCase,
            ioDispatcher = mainDispatcher
        )

        val deferred = CompletableDeferred<StorageTrashSummary>()
        vm.moveNodesToTrashDetailed(listOf(parentDir.absolutePath), operationKey = "dir-op-1") {
            deferred.complete(it)
        }
        val summary = withTimeout(5_000L) { deferred.await() }

        assertEquals(1, summary.movedCount)
        assertEquals(1, summary.blockedProtectedCount)
        assertTrue("Protected child must survive directory trash", keepFile.exists())
        assertTrue("Parent directory containing protected child must not be deleted", parentDir.exists())
        assertFalse("Unprotected child should be trashed", cleanFile.exists())

        val blockedMsg = formatStorageTrashFeedback(
            StorageTrashSummary(movedCount = 0, trashIds = emptyList(), blockedProtectedCount = 2)
        )
        assertTrue(blockedMsg.contains("Blocked", ignoreCase = true))
        assertFalse(blockedMsg.startsWith("Moved 0"))

        val duplicateMsg = formatStorageTrashFeedback(
            StorageTrashSummary(movedCount = 0, trashIds = emptyList(), isDuplicateOperation = true)
        )
        assertTrue(duplicateMsg.contains("already processed", ignoreCase = true))
    }

    @Test
    fun protectedPathMatcher_blocksExactNestedBackslash_andIgnoresSiblingPrefix() {
        val protected = setOf("Music", "Docs\\Taxes/")

        assertTrue(ProtectedPathMatcher.isProtected("music", protected))
        assertTrue(ProtectedPathMatcher.isProtected("music/track.mp3", protected))
        assertTrue(ProtectedPathMatcher.isProtected("/storage/emulated/0/Music/rock/song.flac", protected))
        assertTrue(ProtectedPathMatcher.isProtected("/storage/emulated/0/Docs\\Taxes\\2025.pdf", protected))

        assertFalse(
            "Sibling directory sharing prefix must not be matched",
            ProtectedPathMatcher.isProtected("/storage/emulated/0/music_backup/song.mp3", protected)
        )
        assertFalse(
            "Relative sibling sharing prefix must not be matched",
            ProtectedPathMatcher.isProtected("music_backup/song.mp3", protected)
        )
        assertFalse(ProtectedPathMatcher.isProtected("/storage/emulated/0/Pictures/photo.jpg", protected))
    }

    @Test
    fun duplicateGroupLastKeeperGuard_protectsGroupedUngroupedAndSecureShredder() = runBlocking {
        val pipeline = buildPipeline()
        val keeper = tempFolder.newFile("song_a.mp3").apply { writeBytes(ByteArray(1024) { 9 }) }
        val dupe = tempFolder.newFile("song_b.mp3").apply { writeBytes(ByteArray(1024) { 9 }) }

        val groupId = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.AUDIO.name,
                matchType = MatchType.EXACT_CONTENT.name,
                score = 1.0f,
                reclaimableBytes = 1024L,
                scanId = 1L,
                resolved = false
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(groupId, keeper.absolutePath, recommendedKeep = true, reason = "Original"),
                DuplicateMemberEntity(groupId, dupe.absolutePath, recommendedKeep = false, reason = "Duplicate")
            )
        )

        fun toMedia(f: File) = MediaFile(
            path = f.absolutePath,
            name = f.name,
            sizeBytes = f.length(),
            modifiedMs = f.lastModified(),
            category = MediaCategory.AUDIO,
            mime = "audio/mpeg",
            extension = "mp3"
        )

        // 1. Grouped (groupId > 0) batch targeting every member is blocked completely.
        val groupedRes = pipeline.safeCleanupUseCase.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "TEST",
            summaryTitle = "All members",
            candidates = listOf(
                CleanupCandidate(toMedia(keeper), groupId = groupId),
                CleanupCandidate(toMedia(dupe), groupId = groupId)
            ),
            operationKey = "dup-grouped-1"
        )
        assertEquals(0, groupedRes.succeededCount)
        assertTrue(groupedRes.outcomes.all { it.status == CleanupItemStatus.SKIPPED_GROUP_GUARD })
        assertTrue(keeper.exists() && dupe.exists())

        // 2. SecureShredder targeting both members plus a protected file preserves the keeper & protected file.
        val protectedDir = tempFolder.newFolder("VaultedDocs")
        val protectedDoc = File(protectedDir, "id.txt").apply { writeText("keep") }
        settingsRepository.update { it.copy(protectedFolders = setOf(protectedDir.absolutePath)) }

        val shredder = SecureShredder(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            ioDispatcher = mainDispatcher,
            settingsRepository = settingsRepository
        )
        val shredRes = shredder.shredFiles(listOf(toMedia(keeper), toMedia(dupe), toMedia(protectedDoc)), passes = 1)
        assertEquals(1, shredRes.shreddedCount)
        assertTrue("Recommended keeper must survive SecureShredder", keeper.exists())
        assertFalse("Duplicate copy should be shredded", dupe.exists())
        assertTrue("Protected file must survive SecureShredder", protectedDoc.exists())
        assertTrue(shredRes.failures.any { it.contains("Protected folder") })
        assertTrue(shredRes.failures.any { it.contains("last copy") })

        // 3. Ungrouped (groupId == 0) SafeCleanupUseCase batch leaves recommended keeper intact.
        val keeper2 = tempFolder.newFile("pic_1.jpg").apply { writeBytes(ByteArray(512) { 2 }) }
        val dupe2 = tempFolder.newFile("pic_2.jpg").apply { writeBytes(ByteArray(512) { 2 }) }
        val groupId2 = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.IMAGE.name,
                matchType = MatchType.EXACT_CONTENT.name,
                score = 1.0f,
                reclaimableBytes = 512L,
                scanId = 1L,
                resolved = false
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(groupId2, keeper2.absolutePath, recommendedKeep = true, reason = "Keep"),
                DuplicateMemberEntity(groupId2, dupe2.absolutePath, recommendedKeep = false, reason = "Copy")
            )
        )
        val ungroupedRes = pipeline.safeCleanupUseCase.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "STORAGE_EXPLORER",
            summaryTitle = "Ungrouped",
            candidates = listOf(
                CleanupCandidate(toMedia(keeper2), groupId = 0L),
                CleanupCandidate(toMedia(dupe2), groupId = 0L)
            ),
            operationKey = "dup-ungrouped-1"
        )
        assertEquals(1, ungroupedRes.succeededCount)
        assertTrue(keeper2.exists())
        assertFalse(dupe2.exists())
        assertTrue(
            ungroupedRes.outcomes.any {
                it.path == keeper2.absolutePath && it.status == CleanupItemStatus.SKIPPED_GROUP_GUARD
            }
        )
    }

    @Test
    fun scopedStorageStageAndPrompt_discardsOnCancel_commitsOnApprove_andCoordinatorSkipsWhenDetached() = runBlocking {
        val backingBytes = ByteArray(1536) { (it % 127).toByte() }
        val backingFile = tempFolder.newFile("scoped_item.jpg").apply { writeBytes(backingBytes) }
        val authority = "com.example.test.scopeddelete"
        val provider = RecoverableDeleteProvider(context, mapOf("42" to backingFile))
        registerProvider(authority, provider)
        val uri = Uri.parse("content://$authority/media/42")

        val media = MediaFile(
            path = uri.toString(),
            name = "scoped_item.jpg",
            sizeBytes = backingBytes.size.toLong(),
            modifiedMs = System.currentTimeMillis(),
            category = MediaCategory.IMAGE,
            mime = "image/jpeg",
            extension = "jpg",
            uri = uri.toString()
        )
        db.scanSessionDao().insert(
            ScanSessionEntity(
                startedAt = 100L,
                finishedAt = 200L,
                filesScanned = 1,
                groupsFound = 0,
                reclaimableBytes = 0L,
                unreadableFiles = 0
            )
        )

        // Declined consent: staged copy must be discarded, 0 DB rows, 0 movedToTrashBytes, no silent duplicate.
        val cancelCalls = AtomicInteger(0)
        val cancelPipeline = buildPipeline { _, uris ->
            cancelCalls.incrementAndGet()
            assertEquals(listOf(uri), uris)
            false
        }
        val cancelled = cancelPipeline.safeCleanupUseCase.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "TEST",
            summaryTitle = "Cancel scoped",
            candidates = listOf(CleanupCandidate(media)),
            operationKey = "scoped-cancel-1"
        )
        assertEquals("Expected consent prompt; outcomes=${cancelled.outcomes}", 1, cancelCalls.get())
        assertEquals(0, cancelled.succeededCount)
        assertEquals(0L, cancelled.movedToTrashBytes)
        assertEquals(CleanupItemStatus.FAILED, cancelled.outcomes.single().status)
        assertEquals(0, db.recycleBinDao().all().size)
        assertEquals(0, fileOps.trashDir.listFiles()?.size ?: 0)
        assertEquals(0, db.cleanupHistoryDao().recent().size)
        assertEquals(0L, db.scanSessionDao().latestSnapshot()!!.movedToTrashBytes)

        // Approved consent: commits staged Recycle Bin row, history, and session counter.
        val approveCalls = AtomicInteger(0)
        val approvePipeline = buildPipeline { _, _ ->
            approveCalls.incrementAndGet()
            true
        }
        val approved = approvePipeline.safeCleanupUseCase.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "TEST",
            summaryTitle = "Approve scoped",
            candidates = listOf(CleanupCandidate(media)),
            operationKey = "scoped-approve-1"
        )
        assertEquals(1, approveCalls.get())
        assertEquals(1, approved.succeededCount)
        assertEquals(backingBytes.size.toLong(), approved.movedToTrashBytes)
        assertEquals(1, db.recycleBinDao().all().size)
        assertEquals(1, db.cleanupHistoryDao().recent().size)
        assertEquals(backingBytes.size.toLong(), db.scanSessionDao().latestSnapshot()!!.movedToTrashBytes)

        // Detached ScopedDeleteCoordinator returns false immediately without blocking.
        val coordinator = ScopedDeleteCoordinator(promptTimeoutMs = 30_000L)
        val dummySender = PendingIntent.getActivity(
            context,
            1002,
            Intent(Intent.ACTION_VIEW),
            PendingIntent.FLAG_IMMUTABLE
        ).intentSender
        val detachedResult = withTimeout(1_000L) {
            coordinator.requestDeleteConsent(dummySender, listOf(uri))
        }
        assertFalse(detachedResult)
    }

    @Test
    fun trashUseCase_deletePermanently_blocksProtected_andDoesNotCountUndeletedContentUri() = runBlocking {
        val pipeline = buildPipeline(prompter = null)
        val protectedDir = tempFolder.newFolder("ProtectedMusic")
        val protectedFile = File(protectedDir, "master.wav").apply { writeBytes(ByteArray(800) { 5 }) }
        settingsRepository.update { it.copy(protectedFolders = setOf(protectedDir.absolutePath)) }

        val unownedAuthority = "com.example.test.unowned"
        registerProvider(unownedAuthority, DenyDeleteProvider())
        val contentUri = "content://$unownedAuthority/audio/99"
        db.scannedFileDao().upsertAll(
            listOf(
                ScannedFileEntity(
                    path = contentUri,
                    name = "unowned.mp3",
                    sizeBytes = 4096L,
                    modifiedMs = 1L,
                    category = MediaCategory.AUDIO.name,
                    mime = "audio/mpeg",
                    extension = "mp3",
                    durationMs = null,
                    bitrateKbps = null,
                    sampleRateHz = null,
                    title = null,
                    artist = null,
                    album = null,
                    width = null,
                    height = null,
                    quickHash = null,
                    fullHash = null,
                    pHash = null,
                    uri = contentUri,
                    lastSeenScanId = 1L
                )
            )
        )

        val result = pipeline.trashUseCase.deletePermanently(
            listOf(
                MediaFile(
                    path = protectedFile.absolutePath,
                    name = protectedFile.name,
                    sizeBytes = protectedFile.length(),
                    modifiedMs = protectedFile.lastModified(),
                    category = MediaCategory.AUDIO,
                    mime = "audio/wav",
                    extension = "wav"
                ),
                MediaFile(
                    path = contentUri,
                    name = "unowned.mp3",
                    sizeBytes = 4096L,
                    modifiedMs = 1L,
                    category = MediaCategory.AUDIO,
                    mime = "audio/mpeg",
                    extension = "mp3",
                    uri = contentUri
                )
            )
        )

        assertEquals(0L, result.bytes)
        assertTrue(result.succeeded.isEmpty())
        assertEquals(2, result.failed.size)
        assertTrue(protectedFile.exists())
        assertNotNull("Undeleted content URI row must remain in scanned_files", db.scannedFileDao().get(contentUri))
    }

    @Test
    fun mediaCompressor_blocksProtectedFolders() = runBlocking {
        val pipeline = buildPipeline()
        val protectedDir = tempFolder.newFolder("RawOriginals")
        val photo = File(protectedDir, "portrait.jpg").apply { writeBytes(ByteArray(256) { 1 }) }
        settingsRepository.update { it.copy(protectedFolders = setOf(protectedDir.absolutePath)) }

        val compressor = MediaCompressor(
            context = context,
            recycleBinManager = pipeline.recycleBinManager,
            settingsRepository = settingsRepository
        )
        val res = compressor.compressImageFile(
            MediaFile(
                path = photo.absolutePath,
                name = photo.name,
                sizeBytes = photo.length(),
                modifiedMs = photo.lastModified(),
                category = MediaCategory.IMAGE,
                mime = "image/jpeg",
                extension = "jpg"
            )
        )
        assertFalse(res.success)
        assertTrue(res.errorMessage.orEmpty().contains("Protected", ignoreCase = true))
        assertTrue(photo.exists())
    }

    @Test
    fun hubViewModels_emitUpdatedSnapshotsFromRepositories() = runBlocking {
        val pipeline = buildPipeline()
        val statsRepo = StatsRepository(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            recycleBinDao = db.recycleBinDao(),
            scanSessionDao = db.scanSessionDao(),
            ioDispatcher = mainDispatcher
        )
        val scanFlow = MutableStateFlow<ScanState>(ScanState.Idle)
        val cleanVm = CleanHubViewModel(statsRepo, scanFlow)

        val cleanCollector = launch(mainDispatcher) { cleanVm.uiState.collect {} }
        assertFalse(cleanVm.uiState.value.isScanning)
        scanFlow.value = ScanState.Running(ScanProgress(processed = 3, total = 10))
        val runningState = withTimeout(3_000L) { cleanVm.uiState.first { it.isScanning } }
        assertTrue(runningState.isScanning)
        cleanCollector.cancel()

        val vaultRepo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = fileOps,
            cryptoManager = InMemoryAesCrypto(),
            io = mainDispatcher
        )
        val smartRulesRepo = SmartRulesRepository(
            smartRuleDao = db.smartRuleDao(),
            scannedFileDao = db.scannedFileDao(),
            quickFolderScanner = QuickFolderScanner(mainDispatcher),
            socialMediaScanner = SocialMediaScanner(),
            settingsRepository = settingsRepository,
            trashUseCase = pipeline.trashUseCase,
            vaultRepository = vaultRepo,
            cleanupHistoryRepository = pipeline.historyRepository,
            statsRepository = statsRepo,
            ioDispatcher = mainDispatcher,
            safeCleanupUseCase = pipeline.safeCleanupUseCase
        )
        val toolsVm = ToolsHubViewModel(statsRepo, settingsRepository, vaultRepo, smartRulesRepo)
        val toolsCollector = launch(mainDispatcher) { toolsVm.uiState.collect {} }

        db.vaultDao().insert(
            VaultItemEntity(
                displayName = "note.txt",
                originalPath = "/tmp/note.txt",
                vaultFileName = "abc.enc",
                sizeBytes = 12L,
                category = MediaCategory.DOCUMENT.name,
                mime = "text/plain",
                addedAt = 1L
            )
        )
        db.smartRuleDao().insert(
            SmartRuleEntity(
                name = "Old APKs",
                sourceType = RuleSourceType.APK_INSTALLERS.name,
                minAgeDays = 14,
                minSizeMb = 0,
                actionType = RuleActionType.RECYCLE_BIN.name,
                enabled = true,
                createdAtMs = 1L
            )
        )
        db.smartRuleDao().insert(
            SmartRuleEntity(
                name = "Disabled rule",
                sourceType = RuleSourceType.DOWNLOADS.name,
                minAgeDays = 30,
                minSizeMb = 10,
                actionType = RuleActionType.RECYCLE_BIN.name,
                enabled = false,
                createdAtMs = 2L
            )
        )

        val updatedTools = withTimeout(3_000L) {
            toolsVm.uiState.first { it.vaultCount == 1 && it.activeRulesCount == 1 }
        }
        assertEquals(1, updatedTools.vaultCount)
        assertEquals(1, updatedTools.activeRulesCount)
        toolsCollector.cancel()
    }

    @Test
    fun vaultAndReleaseConfig_enforceTraversalBoundsAndTargetedKeepRules() = runBlocking {
        val vaultDir = tempFolder.newFolder("vault_root")
        assertNull(VaultRepository.canonicalChildInside(vaultDir, "../escape.enc"))
        assertNull(VaultRepository.canonicalChildInside(vaultDir, "..\\escape.enc"))
        assertNull(VaultRepository.canonicalChildInside(vaultDir, "nested/file.enc"))
        assertNull(VaultRepository.canonicalChildInside(vaultDir, "bad\u0000name.enc"))
        assertNotNull(VaultRepository.canonicalChildInside(vaultDir, "valid_123.enc"))

        val vaultRepo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = fileOps,
            cryptoManager = InMemoryAesCrypto(),
            io = mainDispatcher
        )

        val outsideFile = File(context.filesDir, "outside_canary.txt").apply { writeText("do-not-delete") }
        val traversalId = db.vaultDao().insert(
            VaultItemEntity(
                displayName = "evil.txt",
                originalPath = "/tmp/evil.txt",
                vaultFileName = "../outside_canary.txt",
                sizeBytes = 13L,
                category = MediaCategory.DOCUMENT.name,
                mime = "text/plain",
                addedAt = 1L
            )
        )
        val traversalEntity = db.vaultDao().byId(traversalId)!!
        assertFalse(vaultRepo.shredItem(traversalEntity))
        assertTrue("Traversal shred must not delete outside files", outsideFile.exists())
        assertTrue(vaultRepo.restoreItem(traversalEntity).isFailure)
        assertNull(vaultRepo.decryptToBytes(traversalEntity))
        outsideFile.delete()

        val payload = ByteArray(2048) { (it * 3 % 251).toByte() }
        val src = tempFolder.newFile("secret.bin").apply { writeBytes(payload) }
        val imported = vaultRepo.importFromPath(src.absolutePath, deleteOriginal = false) as VaultImportResult.Success
        assertNull(vaultRepo.decryptToBytes(imported.item, maxBytes = 1024L))
        // Spoofed small metadata size must still be rejected by BoundedByteArrayOutputStream.
        assertNull(vaultRepo.decryptToBytes(imported.item.copy(sizeBytes = 16L), maxBytes = 1024L))
        assertArrayEquals(payload, vaultRepo.decryptToBytes(imported.item, maxBytes = 4096L))

        val cwd = File(System.getProperty("user.dir") ?: ".")
        val appDir = if (File(cwd, "proguard-rules.pro").exists()) cwd else File(cwd, "app")
        val keepXml = File(appDir, "src/main/res/raw/keep.xml").readText()
        assertTrue(keepXml.contains("@string/recaptcha_site_key"))
        assertTrue(keepXml.contains("@xml/backup_rules"))
        assertTrue(keepXml.contains("@xml/data_extraction_rules"))

        val proguard = File(appDir, "proguard-rules.pro").readText()
        assertTrue(proguard.contains("AppDatabase_Impl"))
        assertTrue(proguard.contains("androidx.lifecycle.ViewModel"))
        assertTrue(proguard.contains("GlanceAppWidgetReceiver"))
        assertTrue(proguard.contains("ListenableWorker"))
        assertFalse(proguard.contains("androidx.media3.**"))
        assertFalse(proguard.contains("com.google.firebase.ai.**"))
        assertFalse(proguard.contains("com.google.mlkit.vision.text.**"))

        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("""android:allowBackup="false""""))
        assertTrue(manifest.contains("""android:fullBackupContent="@xml/backup_rules""""))
        assertTrue(manifest.contains("""android:dataExtractionRules="@xml/data_extraction_rules""""))

        val releaseInstaller = File(appDir, "src/release/java/com/example/core/AppCheckDebugInstaller.kt").readText()
        assertFalse(releaseInstaller.contains("DebugAppCheckProviderFactory"))
    }

    @Test
    fun safeCleanup_deletePermanentDirectory_preservesProtectedSubfoldersAndDuplicateKeeper() = runBlocking {
        val pipeline = buildPipeline()
        val parentDir = tempFolder.newFolder("PermDeleteParent")
        val unprotected = File(parentDir, "junk.tmp").apply { writeBytes(ByteArray(256) { 1 }) }
        val protectedSub = File(parentDir, "KeepFiles").apply { mkdirs() }
        val protectedFile = File(protectedSub, "keep.txt").apply { writeBytes(ByteArray(128) { 2 }) }
        val emptyProtectedSub = File(parentDir, "EmptyKeep").apply { mkdirs() }
        val keeper = File(parentDir, "track_1.mp3").apply { writeBytes(ByteArray(512) { 3 }) }
        val dupe = File(parentDir, "track_2.mp3").apply { writeBytes(ByteArray(512) { 3 }) }

        val emptyOnlyParent = tempFolder.newFolder("EmptyOnlyParent")
        val emptyOnlyProtected = File(emptyOnlyParent, "EmptyVault").apply { mkdirs() }

        settingsRepository.update {
            it.copy(
                protectedFolders = setOf(
                    protectedSub.absolutePath,
                    emptyProtectedSub.absolutePath,
                    emptyOnlyProtected.absolutePath
                )
            )
        }

        val groupId = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.AUDIO.name,
                matchType = MatchType.EXACT_CONTENT.name,
                score = 1.0f,
                reclaimableBytes = 512L,
                scanId = 1L,
                resolved = false
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(groupId, keeper.absolutePath, recommendedKeep = true, reason = "Keep"),
                DuplicateMemberEntity(groupId, dupe.absolutePath, recommendedKeep = false, reason = "Copy")
            )
        )

        fun dirCandidate(dir: File) = CleanupCandidate(
            file = MediaFile(
                path = dir.absolutePath,
                name = dir.name,
                sizeBytes = 0L,
                modifiedMs = dir.lastModified(),
                category = MediaCategory.OTHER,
                mime = null,
                extension = ""
            ),
            isDirectory = true
        )

        val res = pipeline.safeCleanupUseCase.execute(
            action = CleanupAction.DELETE_PERMANENT,
            toolSource = "TEST",
            summaryTitle = "Permanent dir delete",
            candidates = listOf(dirCandidate(parentDir)),
            operationKey = "perm-dir-1"
        )

        assertFalse("Unprotected file should be deleted", unprotected.exists())
        assertFalse("Non-keeper duplicate should be deleted", dupe.exists())
        assertTrue("Protected file must survive permanent directory delete", protectedFile.exists())
        assertTrue("Empty protected subfolder must survive permanent directory delete", emptyProtectedSub.exists())
        assertTrue("Recommended duplicate keeper must survive permanent directory delete", keeper.exists())
        assertTrue("Parent directory with protected/keeper entries must survive", parentDir.exists())
        assertEquals(2, res.succeededCount)
        assertEquals(256L + 512L, res.permanentlyDeletedBytes)
        assertTrue(
            res.outcomes.any {
                it.path == protectedFile.absolutePath && it.status == CleanupItemStatus.SKIPPED_PROTECTED
            }
        )
        assertTrue(
            res.outcomes.any {
                it.path == keeper.absolutePath && it.status == CleanupItemStatus.SKIPPED_GROUP_GUARD
            }
        )

        // When a directory has zero file children (childFailures == 0), hasProtectedSubdir must still protect it.
        val emptyPermRes = pipeline.safeCleanupUseCase.execute(
            action = CleanupAction.DELETE_PERMANENT,
            toolSource = "TEST",
            summaryTitle = "Empty protected dir permanent delete",
            candidates = listOf(dirCandidate(emptyOnlyParent)),
            operationKey = "perm-dir-empty-1"
        )
        assertEquals(0, emptyPermRes.succeededCount)
        assertTrue(emptyOnlyParent.exists())
        assertTrue(emptyOnlyProtected.exists())

        val emptyTrashRes = pipeline.safeCleanupUseCase.execute(
            action = CleanupAction.MOVE_TO_TRASH,
            toolSource = "TEST",
            summaryTitle = "Empty protected dir trash",
            candidates = listOf(dirCandidate(emptyOnlyParent)),
            operationKey = "trash-dir-empty-1"
        )
        assertEquals(0, emptyTrashRes.succeededCount)
        assertTrue(emptyOnlyParent.exists())
        assertTrue(emptyOnlyProtected.exists())
    }

    @Test
    fun trashUseCase_trashFromGroupsAndDeletePermanently_enforceProtectedAndImplicitKeeperGuards() = runBlocking {
        val pipeline = buildPipeline()
        val protectedDir = tempFolder.newFolder("ProtectedDocs")
        val protectedFile = File(protectedDir, "lease.pdf").apply { writeBytes(ByteArray(300) { 4 }) }
        settingsRepository.update { it.copy(protectedFolders = setOf(protectedDir.absolutePath)) }

        fun toMedia(f: File) = MediaFile(
            path = f.absolutePath,
            name = f.name,
            sizeBytes = f.length(),
            modifiedMs = f.lastModified(),
            category = MediaCategory.DOCUMENT,
            mime = "application/octet-stream",
            extension = f.extension
        )

        val keeper1 = tempFolder.newFile("doc_a.bin").apply { writeBytes(ByteArray(400) { 5 }) }
        val dupe1 = tempFolder.newFile("doc_b.bin").apply { writeBytes(ByteArray(400) { 5 }) }
        val group1 = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.DOCUMENT.name,
                matchType = MatchType.EXACT_CONTENT.name,
                score = 1.0f,
                reclaimableBytes = 400L,
                scanId = 1L,
                resolved = false
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(group1, keeper1.absolutePath, recommendedKeep = true, reason = "Keep"),
                DuplicateMemberEntity(group1, dupe1.absolutePath, recommendedKeep = false, reason = "Copy")
            )
        )

        val trashRes = pipeline.trashUseCase.trashFromGroups(
            mapOf(0L to listOf(toMedia(protectedFile), toMedia(keeper1), toMedia(dupe1)))
        )
        assertEquals(1, trashRes.succeeded.size)
        assertEquals(400L, trashRes.bytes)
        assertEquals(2, trashRes.failed.size)
        assertTrue(protectedFile.exists())
        assertTrue(keeper1.exists())
        assertFalse(dupe1.exists())

        val keeper2 = tempFolder.newFile("perm_a.bin").apply { writeBytes(ByteArray(600) { 6 }) }
        val dupe2 = tempFolder.newFile("perm_b.bin").apply { writeBytes(ByteArray(600) { 6 }) }
        val group2 = db.duplicateDao().insertGroup(
            DuplicateGroupEntity(
                category = MediaCategory.DOCUMENT.name,
                matchType = MatchType.EXACT_CONTENT.name,
                score = 1.0f,
                reclaimableBytes = 600L,
                scanId = 1L,
                resolved = false
            )
        )
        db.duplicateDao().insertMembers(
            listOf(
                DuplicateMemberEntity(group2, keeper2.absolutePath, recommendedKeep = true, reason = "Keep"),
                DuplicateMemberEntity(group2, dupe2.absolutePath, recommendedKeep = false, reason = "Copy")
            )
        )

        val permRes = pipeline.trashUseCase.deletePermanently(listOf(toMedia(keeper2), toMedia(dupe2)))
        assertEquals(600L, permRes.bytes)
        assertEquals(1, permRes.failed.size)
        assertTrue(keeper2.exists())
        assertFalse(dupe2.exists())
    }

    @Test
    fun folderZipArchiver_preservesProtectedOriginals_andReportsZeroNetSavedWhenNotTrashed() = runBlocking {
        val pipeline = buildPipeline()
        val protectedDir = tempFolder.newFolder("ProtectedArchiveSrc")
        val largeFile = File(protectedDir, "repeated.txt").apply { writeText("A".repeat(16_384)) }
        val outputDir = tempFolder.newFolder("ArchiveOut")
        settingsRepository.update { it.copy(protectedFolders = setOf(protectedDir.absolutePath)) }

        val archiver = FolderZipArchiver(
            trashUseCase = pipeline.trashUseCase,
            cleanupHistoryRepository = pipeline.historyRepository,
            ioDispatcher = mainDispatcher
        )
        val res = archiver.archiveFiles(
            files = listOf(
                MediaFile(
                    path = largeFile.absolutePath,
                    name = largeFile.name,
                    sizeBytes = largeFile.length(),
                    modifiedMs = largeFile.lastModified(),
                    category = MediaCategory.DOCUMENT,
                    mime = "text/plain",
                    extension = "txt"
                )
            ),
            outputDir = outputDir,
            archiveBaseName = "TestPack",
            moveOriginalsToTrash = true
        )

        assertNotNull(res.archiveFile)
        assertTrue(res.archiveFile!!.exists())
        assertEquals(1, res.archivedCount)
        assertEquals(16_384L, res.originalBytes)
        assertTrue("Protected original must remain on disk", largeFile.exists())
        assertTrue("Protected original must not be trashed", res.trashIds.isEmpty())
        assertEquals(0L, res.netSavedBytes)
        assertTrue("Expected failure entry explaining protected original was skipped", res.failures.isNotEmpty())

        val history = db.cleanupHistoryDao().recent().single()
        assertEquals(0L, history.bytesFreed)
        assertEquals(0L, history.movedToTrashBytes)
    }

    @Test
    fun fileRepository_renameRejectsTraversal_andCsvEscapesFormulas() = runBlocking {
        val pipeline = buildPipeline()
        val repo = FileRepository(
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            exclusionDao = db.exclusionDao(),
            ioDispatcher = mainDispatcher,
            defaultDispatcher = mainDispatcher
        )
        val dir = tempFolder.newFolder("RenameDir")
        val original = File(dir, "note.txt").apply { writeText("hello") }
        val escaped = File(tempFolder.root, "escape.txt")

        val invalidNames = listOf(
            "../escape.txt",
            "sub/file.txt",
            "sub\\file.txt",
            "..",
            ".",
            "",
            "   ",
            "bad\u0000.txt"
        )
        for (bad in invalidNames) {
            assertFalse("Expected rename rejection for '$bad'", repo.renameFile(original.absolutePath, bad))
        }
        assertTrue(original.exists())
        assertFalse(escaped.exists())

        // StorageViewModel fallback (fileRepository == null) must also reject path traversal.
        val vm = StorageViewModel(
            storageAnalyzer = StorageAnalyzer(FileScanner(context)),
            safeCleanupUseCase = pipeline.safeCleanupUseCase,
            fileRepository = null,
            ioDispatcher = mainDispatcher
        )
        val renameDeferred = CompletableDeferred<String>()
        vm.renameNode(original.absolutePath, "../escape.txt") { renameDeferred.complete(it) }
        val renameMsg = withTimeout(5_000L) { renameDeferred.await() }
        assertTrue(renameMsg.contains("Unable to rename", ignoreCase = true))
        assertTrue(original.exists())
        assertFalse(escaped.exists())

        assertTrue(repo.renameFile(original.absolutePath, "renamed.txt"))
        assertFalse(original.exists())
        assertTrue(File(dir, "renamed.txt").exists())

        assertEquals("\"'=CMD()\"", FileRepository.csvCell("=CMD()"))
        assertEquals("\"'+1\"", FileRepository.csvCell("+1"))
        assertEquals("\"'-1\"", FileRepository.csvCell("-1"))
        assertEquals("\"'@SUM(A1)\"", FileRepository.csvCell("@SUM(A1)"))
        assertEquals("\"'\ttab\"", FileRepository.csvCell("\ttab"))
        assertEquals("\"'\rcr\"", FileRepository.csvCell("\rcr"))
        assertEquals("\"say \"\"hi\"\"\"", FileRepository.csvCell("say \"hi\""))
        assertEquals("\"plain.txt\"", FileRepository.csvCell("plain.txt"))
    }
}
