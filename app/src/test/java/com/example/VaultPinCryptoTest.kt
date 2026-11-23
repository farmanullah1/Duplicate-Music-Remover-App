package com.example

import com.example.data.vault.VaultPinCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.crypto.AEADBadTagException

class VaultPinCryptoTest {

    @Test
    fun generateSaltHexProducesUniqueExpectedLength() {
        val saltA = VaultPinCrypto.generateSaltHex()
        val saltB = VaultPinCrypto.generateSaltHex()
        assertEquals(32, saltA.length)
        assertEquals(32, saltB.length)
        assertNotEquals(saltA, saltB)
    }

    @Test
    fun pinHashingVerifiesMatchingPinAndRejectsDecoyOrBlank() {
        val realSalt = VaultPinCrypto.generateSaltHex()
        val decoySalt = VaultPinCrypto.generateSaltHex()
        val realHash = VaultPinCrypto.hashPin("2580", realSalt)
        val decoyHash = VaultPinCrypto.hashPin("1379", decoySalt)

        assertTrue(VaultPinCrypto.verifyPin("2580", realSalt, realHash))
        assertFalse(VaultPinCrypto.verifyPin("1379", realSalt, realHash))
        assertFalse(VaultPinCrypto.verifyPin("0000", realSalt, realHash))
        assertTrue(VaultPinCrypto.verifyPin("1379", decoySalt, decoyHash))

        assertFalse(VaultPinCrypto.verifyPin("", realSalt, realHash))
        assertFalse(VaultPinCrypto.verifyPin("2580", null, realHash))
        assertFalse(VaultPinCrypto.verifyPin("2580", realSalt, null))
        assertFalse(VaultPinCrypto.verifyPin("2580", realSalt, "abcd"))
    }

    @Test
    fun archiveStreamRoundTripsMultiChunkPayloadAndRejectsWrongPassphrase() {
        val payload = ByteArray(150_000) { idx -> ((idx * 31) and 0xFF).toByte() }
        val encoded = ByteArrayOutputStream()

        VaultPinCrypto.openPasswordEncryptingOutputStream(encoded, "SafaiVault#42").use { out ->
            out.write(payload)
        }

        val archiveBytes = encoded.toByteArray()
        assertTrue(archiveBytes.size > payload.size)

        val decoded = VaultPinCrypto.openPasswordDecryptingInputStream(
            ByteArrayInputStream(archiveBytes),
            "SafaiVault#42"
        ).use { input ->
            input.readBytes()
        }
        assertArrayEquals(payload, decoded)

        var wrongPassFailed = false
        try {
            VaultPinCrypto.openPasswordDecryptingInputStream(
                ByteArrayInputStream(archiveBytes),
                "WrongPass#99"
            ).use { input ->
                input.readBytes()
            }
        } catch (_: AEADBadTagException) {
            wrongPassFailed = true
        }
        assertTrue("Expected AEADBadTagException for wrong passphrase", wrongPassFailed)
    }

    @Test(expected = IllegalArgumentException::class)
    fun archiveRejectsNonSafaiMagicHeader() {
        val bogus = ByteArray(32) { 0x01 }
        VaultPinCrypto.openPasswordDecryptingInputStream(
            ByteArrayInputStream(bogus),
            "SafaiVault#42"
        ).use { it.readBytes() }
    }
}
