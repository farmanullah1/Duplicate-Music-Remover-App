package com.example

import android.app.Application
import com.example.core.CleanupSummaryFormatter
import com.example.core.Formatters
import com.example.core.ProtectedPathMatcher
import com.example.data.vault.VaultPinCrypto
import com.example.util.AudioSynthesizer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave10SafetyAndPolishTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        Formatters.useBinaryUnits = false
    }

    @Test
    fun cleanupSummaryFormatterDistinguishesStagedFreedProtectedAndFailures() {
        Formatters.useBinaryUnits = false

        val stagedSingle = CleanupSummaryFormatter.format(
            CleanupSummaryFormatter.Counts(
                stagedToTrash = 1,
                bytesProcessed = 2_000_000L
            ),
            singleLabel = "video.mp4"
        )
        assertTrue(stagedSingle.contains("Moved video.mp4 to Recycle Bin"))
        assertTrue(stagedSingle.contains("2.00 MB"))

        val stagedWithNotes = CleanupSummaryFormatter.format(
            CleanupSummaryFormatter.Counts(
                stagedToTrash = 3,
                skippedProtected = 1,
                skippedKeepers = 2,
                failed = 1,
                bytesProcessed = 5_000_000L
            )
        )
        assertTrue(stagedWithNotes.contains("Staged 3 item(s) to Recycle Bin"))
        assertTrue(stagedWithNotes.contains("1 protected skipped"))
        assertTrue(stagedWithNotes.contains("2 keeper(s) kept"))
        assertTrue(stagedWithNotes.contains("1 failed"))

        val permFreed = CleanupSummaryFormatter.format(
            CleanupSummaryFormatter.Counts(
                permanentlyFreed = 4,
                bytesProcessed = 1_048_576L
            )
        )
        assertTrue(permFreed.contains("Permanently freed 4 item(s)"))

        val mixed = CleanupSummaryFormatter.format(
            CleanupSummaryFormatter.Counts(
                stagedToTrash = 2,
                permanentlyFreed = 1
            )
        )
        assertTrue(mixed.contains("Staged 2 to Recycle Bin, freed 1"))

        val dupOp = CleanupSummaryFormatter.format(
            CleanupSummaryFormatter.Counts(isDuplicateOperation = true)
        )
        assertEquals("Cleanup request already processed", dupOp)

        val blockedOnly = CleanupSummaryFormatter.format(
            CleanupSummaryFormatter.Counts(skippedProtected = 2)
        )
        assertTrue(blockedOnly.contains("Blocked: 2 item(s) in protected folders"))

        val keeperOnly = CleanupSummaryFormatter.format(
            CleanupSummaryFormatter.Counts(skippedKeepers = 1)
        )
        assertTrue(keeperOnly.contains("Kept at least one copy"))

        val nothingMoved = CleanupSummaryFormatter.format(CleanupSummaryFormatter.Counts())
        assertEquals("No items were moved or deleted", nothingMoved)
    }

    @Test
    fun audioSynthesizerSanitizesTitlesAndTargetsAreMutuallyExclusive() {
        assertEquals("Morning_Chime", AudioSynthesizer.sanitizeTitleForFileName("  Morning/Chime  "))
        assertEquals("Morning_Chime", AudioSynthesizer.sanitizeTitleForFileName("Morning:Chime?*."))
        assertEquals("Safai_Sound", AudioSynthesizer.sanitizeTitleForFileName("   ///...   "))
        assertEquals(64, AudioSynthesizer.sanitizeTitleForFileName("a".repeat(120)).length)

        val music = AudioSynthesizer.SoundExportTarget.MUSIC
        val ring = AudioSynthesizer.SoundExportTarget.RINGTONES
        val notif = AudioSynthesizer.SoundExportTarget.NOTIFICATIONS

        assertTrue(music.isMusic && !music.isRingtone && !music.isNotification)
        assertTrue(ring.isRingtone && !ring.isMusic && !ring.isNotification)
        assertTrue(notif.isNotification && !notif.isMusic && !notif.isRingtone)
        assertTrue(ring.relativeDir.contains("Ringtones"))
        assertTrue(notif.relativeDir.contains("Notifications"))
        assertTrue(music.relativeDir.contains("Music"))
    }

    @Test
    fun deleteTreeRespectsProtectedCanonicalPathTraversal() {
        val root = tempFolder.newFolder("scan_root")
        val protectedDir = File(root, "Family").apply { mkdirs() }
        val protectedFile = File(protectedDir, "keep_me.jpg").apply { writeBytes(ByteArray(32) { 1 }) }
        val scratchDir = File(root, "scratch").apply { mkdirs() }
        val traversalRef = File(scratchDir, "../Family/keep_me.jpg")

        val result = ProtectedPathMatcher.deleteTreeRespectingProtected(
            root = traversalRef,
            protectedFolders = setOf(protectedDir.absolutePath)
        )
        assertFalse(result.fullyDeleted)
        assertTrue(result.skippedProtected)
        assertTrue(protectedFile.exists())
    }

    @Test
    fun formattersRespectBinaryAndDecimalUnitPreference() {
        val oneGigDecimal = 1_000_000_000L
        Formatters.useBinaryUnits = false
        assertTrue(Formatters.formatBytes(oneGigDecimal).endsWith("GB"))

        Formatters.useBinaryUnits = true
        assertTrue(Formatters.formatBytes(oneGigDecimal).endsWith("MiB"))
    }

    @Test
    fun vaultPinSaltedHashesAreDistinctAndRejectWhitespace() {
        val salt1 = VaultPinCrypto.generateSaltHex()
        val salt2 = VaultPinCrypto.generateSaltHex()
        val hash1 = VaultPinCrypto.hashPin("4826", salt1)
        val hash2 = VaultPinCrypto.hashPin("4826", salt2)

        assertTrue(hash1 != hash2)
        assertTrue(VaultPinCrypto.verifyPin("4826", salt1, hash1))
        assertFalse(VaultPinCrypto.verifyPin("4826", salt1, hash2))
        assertFalse(VaultPinCrypto.verifyPin("   ", salt1, hash1))
    }
}
