package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ProtectedPathMatcher
import com.example.data.compress.MediaCompressor
import com.example.data.db.AppDatabase
import com.example.data.db.RecycleBinEntity
import com.example.data.db.VaultItemEntity
import com.example.data.junk.JunkScanner
import com.example.data.privacy.ExifPrivacyStripper
import com.example.data.scan.FileScanner
import com.example.data.settings.SettingsRepository
import com.example.data.trash.FileOps
import com.example.data.trash.RecycleBinManager
import com.example.data.trash.RestoreConflictPolicy
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultPinCrypto
import com.example.data.vault.VaultRepository
import com.example.domain.model.JunkCategoryResult
import com.example.domain.model.JunkItem
import com.example.domain.model.JunkKind
import com.example.domain.model.MediaCategory
import com.example.domain.model.MediaFile
import com.example.domain.usecase.SmartCleanUseCase
import com.example.domain.usecase.SmartPlan
import com.example.domain.usecase.TrashUseCase
import com.example.ui.junk.JunkViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipInputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ProductionHardeningPass3Test {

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
        File(context.filesDir, "private_vault").deleteRecursively()
        File(context.cacheDir, "vault_preview_tmp").deleteRecursively()
        context.cacheDir.listFiles { _, name -> name.startsWith("exif_bak_") }?.forEach { it.delete() }
        Dispatchers.resetMain()
    }

    @Test
    fun mainActivity_extractSharedContentUris_rejectsNonContentSchemes() {
        val fileUri = Uri.parse("file:///data/user/0/com.aistudio.duplicatemusic.remover/databases/safai_db")
        val contentUri = Uri.parse("content://media/external/images/media/42")
        val httpUri = Uri.parse("https://example.com/payload.bin")

        val singleBlocked = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_STREAM, fileUri)
        }
        val (blockedList, blockedIgnored) = MainActivity.extractSharedContentUris(singleBlocked)
        assertTrue(blockedList.isEmpty())
        assertEquals(1, blockedIgnored)

        val singleAllowed = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_STREAM, contentUri)
        }
        val (allowedList, allowedIgnored) = MainActivity.extractSharedContentUris(singleAllowed)
        assertEquals(listOf(contentUri), allowedList)
        assertEquals(0, allowedIgnored)

        val mixed = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(fileUri, contentUri, httpUri))
        }
        val (mixedList, mixedIgnored) = MainActivity.extractSharedContentUris(mixed)
        assertEquals(listOf(contentUri), mixedList)
        assertEquals(2, mixedIgnored)
    }

    @Test
    fun vaultRepository_rejectsFileUriImport_andCleansPartialRestoreOnFailure() = runBlocking {
        val crypto = InMemoryAesCrypto()
        val vaultRepo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = fileOps,
            cryptoManager = crypto,
            io = Dispatchers.IO
        )

        val canary = tempFolder.newFile("private_canary.txt").apply { writeText("top-secret") }
        val fileImport = vaultRepo.importFromUri(Uri.fromFile(canary))
        assertTrue("Expected file:// import to fail", fileImport is VaultImportResult.Failure)

        // Seed an encrypted item whose second chunk is truncated/corrupt so partial bytes get written before failure.
        val vaultDir = File(context.filesDir, "private_vault").apply { mkdirs() }
        val encFile = File(vaultDir, "corrupt_multi.enc")
        val twoChunkPayload = ByteArray(300 * 1024) { (it and 0xFF).toByte() }
        val rawEnc = ByteArrayOutputStream().also { out ->
            crypto.encryptStream(ByteArrayInputStream(twoChunkPayload), out)
        }.toByteArray()
        // Truncate inside the second chunk so chunk 1 writes to disk and chunk 2 throws EOFException.
        encFile.writeBytes(rawEnc.copyOf(rawEnc.size - 16))

        val restoreDir = tempFolder.newFolder("vault_restore_target")
        val entity = VaultItemEntity(
            displayName = "doc.bin",
            originalPath = File(restoreDir, "doc.bin").absolutePath,
            vaultFileName = encFile.name,
            sizeBytes = twoChunkPayload.size.toLong(),
            category = MediaCategory.DOCUMENT.name,
            mime = "application/octet-stream",
            addedAt = System.currentTimeMillis()
        )
        val insertedId = db.vaultDao().insert(entity)

        val restoreResult = vaultRepo.restoreItem(entity.copy(id = insertedId))
        assertTrue("Expected restore of truncated vault file to fail", restoreResult.isFailure)
        assertTrue("Encrypted source must be preserved on restore failure", encFile.exists())
        assertTrue(
            "Partial decrypted output must be removed on failure",
            restoreDir.listFiles().orEmpty().isEmpty()
        )
    }

    @Test
    fun vaultCrypto_rejectsOversizedChunkHeaders_andMalformedPinHex() {
        val oversizedArchive = ByteArrayOutputStream().apply {
            DataOutputStream(this).use { dos ->
                dos.writeInt(0x53465642) // SFVB
                dos.writeInt(1)
                dos.writeInt(16)
                dos.write(ByteArray(16) { 0x07 })
                dos.writeInt(12)
                dos.write(ByteArray(12) { 0x03 })
                dos.writeInt(Int.MAX_VALUE)
            }
        }.toByteArray()

        var archiveRejected = false
        try {
            VaultPinCrypto.openPasswordDecryptingInputStream(
                ByteArrayInputStream(oversizedArchive),
                "Pass#1234"
            ).use { it.readBytes() }
        } catch (_: IllegalArgumentException) {
            archiveRejected = true
        }
        assertTrue("Oversized archive chunk length must throw IllegalArgumentException", archiveRejected)

        val oversizedContainer = ByteArrayOutputStream().apply {
            DataOutputStream(this).use { dos ->
                dos.writeInt(0x53414656) // SAFV
                dos.writeInt(12)
                dos.write(ByteArray(12) { 0x05 })
                dos.writeInt(Int.MAX_VALUE)
            }
        }.toByteArray()

        var containerRejected = false
        try {
            InMemoryAesCrypto().decryptStream(
                ByteArrayInputStream(oversizedContainer),
                ByteArrayOutputStream()
            )
        } catch (_: IllegalArgumentException) {
            containerRejected = true
        }
        assertTrue("Oversized vault chunk length must throw IllegalArgumentException", containerRejected)

        val validSalt = VaultPinCrypto.generateSaltHex()
        assertFalse(VaultPinCrypto.verifyPin("1234", "zzzz", "abcd"))
        assertFalse(VaultPinCrypto.verifyPin("1234", validSalt, "not_hex!"))
    }

    @Test
    fun recycleBinManager_blocksOutOfTrashPaths_andSanitizesTraversalNames() = runBlocking {
        val dao = db.recycleBinDao()
        val manager = RecycleBinManager(context, dao, fileOps, Dispatchers.IO)

        val outsideCanary = tempFolder.newFile("outside_canary.txt").apply { writeText("do-not-delete") }
        val outsideId = dao.insert(
            RecycleBinEntity(
                originalPath = File(tempFolder.root, "restored_canary.txt").absolutePath,
                trashPath = outsideCanary.absolutePath,
                name = "outside_canary.txt",
                sizeBytes = outsideCanary.length(),
                category = MediaCategory.DOCUMENT.name,
                mime = "text/plain",
                deletedAt = 1_700_000_000_000L
            )
        )

        val purgeRes = manager.purgeDetailed(listOf(outsideId))
        assertEquals(0, purgeRes.purgedCount)
        assertEquals(1, purgeRes.failedCount)
        assertTrue("Canary outside trashDir must survive purge", outsideCanary.exists())

        val restoreOutside = manager.restore(listOf(outsideId))
        assertEquals(0, restoreOutside.restored)
        assertEquals(1, restoreOutside.failed)
        assertTrue(outsideCanary.exists())

        val emptyZip = File(tempFolder.root, "blocked_export.zip")
        val (exportedBlocked, _) = manager.exportToZip(Uri.fromFile(emptyZip), listOf(outsideId))
        assertEquals(0, exportedBlocked)

        // Traversal item.name during conflict-rename restore stays inside original parent directory.
        val nestedDir = tempFolder.newFolder("nested_restore")
        File(nestedDir, "note.txt").writeText("existing")
        val stagedTrash = File(fileOps.trashDir, "uuid__note.txt").apply { writeText("from-trash") }
        val traversalId = dao.insert(
            RecycleBinEntity(
                originalPath = File(nestedDir, "note.txt").absolutePath,
                trashPath = stagedTrash.absolutePath,
                name = "../evil.txt",
                sizeBytes = stagedTrash.length(),
                category = MediaCategory.DOCUMENT.name,
                mime = "text/plain",
                deletedAt = 1_700_000_000_000L
            )
        )
        val restoreTrav = manager.restore(listOf(traversalId), RestoreConflictPolicy.KEEP_BOTH_RENAME)
        assertEquals(1, restoreTrav.restored)
        assertFalse(File(tempFolder.root, "evil_restored.txt").exists())
        val expectedSafeRestore = File(nestedDir, "evil_restored.txt")
        assertTrue(expectedSafeRestore.exists())
        assertEquals("from-trash", expectedSafeRestore.readText())

        // Traversal item.name during ZIP export is flattened to a safe entry name.
        val stagedZipSrc = File(fileOps.trashDir, "uuid__zipsrc.txt").apply { writeText("zip-body") }
        val zipId = dao.insert(
            RecycleBinEntity(
                originalPath = File(nestedDir, "zipsrc.txt").absolutePath,
                trashPath = stagedZipSrc.absolutePath,
                name = "../../escaped.txt",
                sizeBytes = stagedZipSrc.length(),
                category = MediaCategory.DOCUMENT.name,
                mime = "text/plain",
                deletedAt = 1_700_000_000_000L
            )
        )
        val zipFile = File(tempFolder.root, "safe_export.zip")
        val (zipCount, _) = manager.exportToZip(Uri.fromFile(zipFile), listOf(zipId))
        assertEquals(1, zipCount)
        val entryNames = mutableListOf<String>()
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryNames.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertEquals(listOf("escaped.txt"), entryNames)
    }

    @Test
    fun mediaCompressor_promoteCompressedOutput_preservesOriginalOnFailure_andReplacesSafely() {
        val dir = tempFolder.newFolder("compress_dir")
        val stageDir = tempFolder.newFolder("compress_cache")

        // 1. Different target: failure leaves original intact and deletes partial target.
        val originalMkv = File(dir, "clip.mkv").apply { writeText("original-video-bytes") }
        val targetMp4 = File(dir, "clip_compressed.mp4")
        val badTemp = File(stageDir, "bad.mp4").apply { writeText("short") }
        var failed = false
        try {
            MediaCompressor.promoteCompressedOutput(
                tempOutput = badTemp,
                originalFile = originalMkv,
                targetFile = targetMp4,
                expectedSize = 999L,
                backupAlreadyTaken = false
            )
        } catch (_: IOException) {
            failed = true
        }
        assertTrue(failed)
        assertTrue(originalMkv.exists())
        assertEquals("original-video-bytes", originalMkv.readText())
        assertFalse(targetMp4.exists())

        // 2. Different target: valid temp copies, verifies, then deletes original.
        val goodTemp = File(stageDir, "good.mp4").apply { writeText("tiny-mp4") }
        MediaCompressor.promoteCompressedOutput(
            tempOutput = goodTemp,
            originalFile = originalMkv,
            targetFile = targetMp4,
            expectedSize = goodTemp.length(),
            backupAlreadyTaken = false
        )
        assertFalse(originalMkv.exists())
        assertTrue(targetMp4.exists())
        assertEquals("tiny-mp4", targetMp4.readText())

        // 3. Same target across directories without backup: zero-size fails without touching original.
        val inPlace = File(dir, "photo.jpg").apply { writeText("original-photo") }
        val emptyTemp = File(stageDir, "empty.webp").apply { writeBytes(ByteArray(0)) }
        var emptyFailed = false
        try {
            MediaCompressor.promoteCompressedOutput(
                tempOutput = emptyTemp,
                originalFile = inPlace,
                targetFile = inPlace,
                expectedSize = 0L,
                backupAlreadyTaken = false
            )
        } catch (_: IOException) {
            emptyFailed = true
        }
        assertTrue(emptyFailed)
        assertEquals("original-photo", inPlace.readText())

        // 4. Same target across directories without backup: succeeds cleanly with no leftover temp files.
        val newPhotoTemp = File(stageDir, "new.webp").apply { writeText("smaller") }
        MediaCompressor.promoteCompressedOutput(
            tempOutput = newPhotoTemp,
            originalFile = inPlace,
            targetFile = inPlace,
            expectedSize = newPhotoTemp.length(),
            backupAlreadyTaken = false
        )
        assertEquals("smaller", inPlace.readText())
        assertTrue(dir.listFiles { _, name -> name.startsWith(".safai_comp_") }.orEmpty().isEmpty())
    }

    @Test
    fun smartCleanUseCase_fallback_preservesNestedProtectedSubfoldersAndCountsActualBytes() = runBlocking {
        val junkRoot = tempFolder.newFolder("smart_junk_root")
        val sub = File(junkRoot, "sub").apply { mkdirs() }
        val junkFile = File(sub, "cache.tmp").apply { writeText("123456789012") } // 12 bytes
        val keepFull = File(sub, "KeepFull").apply { mkdirs() }
        val secretFile = File(keepFull, "secret.txt").apply { writeText("123456789") }
        val keepEmpty = File(sub, "KeepEmpty").apply { mkdirs() }
        val emptyJunk = File(junkRoot, "empty_junk").apply { mkdirs() }

        settingsRepository.update {
            it.copy(protectedFolders = setOf(keepFull.absolutePath, keepEmpty.absolutePath))
        }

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
        val smartClean = SmartCleanUseCase(
            duplicateDao = db.duplicateDao(),
            scannedFileDao = db.scannedFileDao(),
            junkScanner = JunkScanner(context, FileScanner(context), Dispatchers.IO),
            trashUseCase = trashUseCase,
            settingsRepository = settingsRepository,
            safeCleanupUseCase = null
        )

        val plan = SmartPlan(
            exactDuplicateFiles = emptyList(),
            junk = listOf(
                JunkCategoryResult(
                    kind = JunkKind.TEMP_LOG,
                    items = listOf(
                        JunkItem(
                            path = junkRoot.absolutePath,
                            sizeBytes = 999L,
                            modifiedMs = junkRoot.lastModified(),
                            kind = JunkKind.TEMP_LOG,
                            isDir = true
                        )
                    ),
                    totalBytes = 999L,
                    preselected = true
                )
            ),
            totalBytes = 999L
        )

        val result = smartClean.execute(plan, setOf(junkRoot.absolutePath))
        assertFalse(junkFile.exists())
        assertFalse(emptyJunk.exists())
        assertTrue(keepFull.exists())
        assertTrue(secretFile.exists())
        assertTrue(keepEmpty.exists())
        assertEquals(12L, result.bytes)
        assertTrue(result.failed.any { it.contains("protected", ignoreCase = true) })
    }

    @Test
    fun junkViewModel_fallback_blocksTraversalRename_andSymlinkedDirIsNotTraversed() = runBlocking {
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
        val vm = JunkViewModel(
            junkScanner = JunkScanner(context, FileScanner(context), Dispatchers.IO),
            fileOps = fileOps,
            trashUseCase = trashUseCase,
            recycleBinManager = recycleBin,
            scanSessionDao = db.scanSessionDao(),
            settingsRepository = settingsRepository,
            fileRepository = null,
            safeCleanupUseCase = null
        )

        val nested = tempFolder.newFolder("large_files")
        val target = File(nested, "big.bin").apply { writeText("payload") }
        val message = CompletableDeferred<String>()
        vm.renameLargeFile(target.absolutePath, "../escaped.bin", 10) { msg ->
            message.complete(msg)
        }
        val resultMsg = withTimeout(5_000L) { message.await() }
        assertTrue(resultMsg.contains("Could not rename"))
        assertTrue(target.exists())
        assertFalse(File(tempFolder.root, "escaped.bin").exists())

        val outside = tempFolder.newFolder("outside_symlink_target")
        val outsideFile = File(outside, "stay.txt").apply { writeText("safe") }
        val container = tempFolder.newFolder("symlink_container")
        val link = File(container, "link_out").toPath()
        val createdLink = runCatching { Files.createSymbolicLink(link, outside.toPath()) }.isSuccess
        if (createdLink) {
            ProtectedPathMatcher.deleteTreeRespectingProtected(container, emptySet())
            assertTrue("Symlinked outside directory contents must not be deleted", outsideFile.exists())
        }
    }

    @Test
    fun exifPrivacyStripper_skipsProtectedFolder_withoutModifyingOrLeavingTempBackup() = runBlocking {
        val protectedDir = tempFolder.newFolder("protected_photos")
        val photo = File(protectedDir, "family.jpg").apply { writeBytes("unchanged-bytes".toByteArray()) }
        val originalBytes = photo.readBytes()
        settingsRepository.update { it.copy(protectedFolders = setOf(protectedDir.absolutePath)) }

        val recycleBin = RecycleBinManager(context, db.recycleBinDao(), fileOps, Dispatchers.IO)
        val stripper = ExifPrivacyStripper(
            context = context,
            recycleBinManager = recycleBin,
            ioDispatcher = Dispatchers.IO,
            settingsRepository = settingsRepository
        )

        val summary = stripper.stripBatch(listOf(photo.absolutePath), keepBackupInRecycleBin = true)
        assertEquals(0, summary.processedCount)
        assertEquals(1, summary.skippedCount)
        assertTrue(summary.failures.isEmpty())
        assertArrayEquals(originalBytes, photo.readBytes())
        assertTrue(
            context.cacheDir.listFiles { _, name -> name.startsWith("exif_bak_") }.orEmpty().isEmpty()
        )
    }

    @Test
    fun settingsRepository_concurrentUpdates_preserveAllWritesAtomically() = runBlocking {
        val count = 16
        val expected = (0 until count).map { "concurrent_tip_$it" }.toSet()
        settingsRepository.update { it.copy(dismissedTips = emptySet()) }

        (0 until count).map { idx ->
            async(Dispatchers.Default) {
                settingsRepository.update { s ->
                    s.copy(dismissedTips = s.dismissedTips + "concurrent_tip_$idx")
                }
            }
        }.awaitAll()

        val finalTips = settingsRepository.flow.first().dismissedTips
        assertEquals(expected, finalTips)
    }

    @Test
    fun trashUseCase_missingAndModifiedFiles_doNotDoubleIncrementProgress() = runBlocking {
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

        val missingPath = File(tempFolder.root, "does_not_exist.txt").absolutePath
        val changedFile = tempFolder.newFile("changed.txt").apply { writeText("new-content") }

        val files = listOf(
            MediaFile(missingPath, "does_not_exist.txt", 10L, 1_000L, MediaCategory.DOCUMENT, null, "txt"),
            MediaFile(changedFile.absolutePath, "changed.txt", 999L, 1_000L, MediaCategory.DOCUMENT, null, "txt")
        )
        val res = trashUseCase.trashFromGroups(mapOf(0L to files))
        assertEquals(2, res.failed.size)
        assertEquals(2 to 2, trashUseCase.progress.value)
    }
}
