package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.trash.FileOps
import com.example.data.vault.VaultCryptoManager
import com.example.data.vault.VaultImportResult
import com.example.data.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class VaultBackupRoundTripTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var vaultRepo: VaultRepository

    private class InMemoryAesVaultCryptoManager : VaultCryptoManager() {
        private val ramKey: SecretKey by lazy {
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        }

        override fun getOrCreateKey(): SecretKey = ramKey
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        vaultRepo = VaultRepository(
            context = context,
            vaultDao = db.vaultDao(),
            scannedFileDao = db.scannedFileDao(),
            duplicateDao = db.duplicateDao(),
            fileOps = FileOps(context),
            cryptoManager = InMemoryAesVaultCryptoManager(),
            io = Dispatchers.Unconfined
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun exportShredImportRestoresEncryptedBundleAndSkipsDuplicates() = runBlocking {
        val secretFile = tempFolder.newFile("passport_scan.jpg").apply {
            writeBytes(ByteArray(4096) { idx -> (idx % 251).toByte() })
        }
        val importRes = vaultRepo.importFromPath(secretFile.absolutePath, deleteOriginal = false)
        assertTrue(importRes is VaultImportResult.Success)
        assertEquals(1, db.vaultDao().itemsFlow().first().size)

        val backupArchive = File(tempFolder.root, "backup_v7.safai-vault")
        val exportUri = Uri.fromFile(backupArchive)
        val exportResult = vaultRepo.exportEncryptedArchive(exportUri, "Vault#2026Pass")
        assertTrue(exportResult.isSuccess)
        assertEquals(1, exportResult.getOrNull())
        assertTrue(backupArchive.exists() && backupArchive.length() > 128L)

        // Importing immediately again should skip existing item (duplicate protection)
        val duplicateImport = vaultRepo.importEncryptedArchive(exportUri, "Vault#2026Pass")
        assertTrue(duplicateImport.isSuccess)
        assertEquals(0, duplicateImport.getOrNull())
        assertEquals(1, db.vaultDao().itemsFlow().first().size)

        // Wrong passphrase must fail cleanly
        val wrongPass = vaultRepo.importEncryptedArchive(exportUri, "Wrong#Password")
        assertTrue(wrongPass.isFailure)

        // Shred existing vault item, then restore cleanly from encrypted backup
        val storedItem = db.vaultDao().itemsFlow().first().first()
        vaultRepo.shredItem(storedItem)
        assertEquals(0, db.vaultDao().itemsFlow().first().size)

        val restoredResult = vaultRepo.importEncryptedArchive(exportUri, "Vault#2026Pass")
        assertTrue(restoredResult.isSuccess)
        assertEquals(1, restoredResult.getOrNull())
        val restoredItems = db.vaultDao().itemsFlow().first()
        assertEquals(1, restoredItems.size)
        assertEquals("passport_scan.jpg", restoredItems.first().displayName)
        assertFalse(restoredItems.first().vaultFileName.isBlank())
    }
}
