package com.example.data.vault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM PBKDF2-HMAC-SHA256 PIN hashing & password-based AES-256 key derivation helpers.
 */
object VaultPinCrypto {
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PIN_ITERATIONS = 60_000
    private const val KEY_BITS = 256
    private const val ARCHIVE_MAGIC = 0x53465642 // "SFVB"
    private const val ARCHIVE_VERSION = 1
    private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val STREAM_CHUNK_BYTES = 64 * 1024
    private const val MAX_ARCHIVE_ENC_CHUNK_BYTES = STREAM_CHUNK_BYTES + 1024

    fun generateSaltHex(bytes: Int = 16): String {
        val raw = ByteArray(bytes)
        SecureRandom().nextBytes(raw)
        return raw.toHex()
    }

    fun hashPin(pin: String, saltHex: String): String {
        val salt = saltHex.fromHex()
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, PIN_ITERATIONS, KEY_BITS)
        var derived: ByteArray? = null
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
            derived = factory.generateSecret(spec).encoded
            derived.toHex()
        } finally {
            chars.fill('\u0000')
            spec.clearPassword()
            derived?.fill(0)
        }
    }

    fun verifyPin(pin: String, saltHex: String?, expectedHashHex: String?): Boolean {
        if (pin.isBlank() || saltHex.isNullOrBlank() || expectedHashHex.isNullOrBlank()) return false
        val expected = expectedHashHex.fromHex()
        if (expected.isEmpty()) return false
        val salt = saltHex.fromHex()
        if (salt.isEmpty()) return false
        val actual = hashPin(pin, saltHex).fromHex()
        return actual.size == expected.size && MessageDigest.isEqual(actual, expected)
    }

    fun deriveArchiveKey(passphrase: CharArray, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(passphrase, salt, 80_000, KEY_BITS)
        var encoded: ByteArray? = null
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
            encoded = factory.generateSecret(spec).encoded
            SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
            encoded?.fill(0)
        }
    }

    fun openPasswordEncryptingOutputStream(output: OutputStream, passphrase: String): OutputStream {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val chars = passphrase.toCharArray()
        val key = try {
            deriveArchiveKey(chars, salt)
        } finally {
            chars.fill('\u0000')
        }
        val dos = DataOutputStream(output)
        dos.writeInt(ARCHIVE_MAGIC)
        dos.writeInt(ARCHIVE_VERSION)
        dos.writeInt(salt.size)
        dos.write(salt)
        return ChunkedAesGcmOutputStream(dos, key)
    }

    fun openPasswordDecryptingInputStream(input: InputStream, passphrase: String): InputStream {
        require(passphrase.isNotEmpty()) { "Passphrase required" }
        val dis = DataInputStream(input)
        val magic = dis.readInt()
        require(magic == ARCHIVE_MAGIC) { "Not a valid Safai Vault archive (.sfvault)" }
        val version = dis.readInt()
        require(version == ARCHIVE_VERSION) { "Unsupported vault archive version ($version)" }
        val saltLen = dis.readInt()
        require(saltLen in 8..64) { "Invalid archive header" }
        val salt = ByteArray(saltLen)
        dis.readFully(salt)
        val chars = passphrase.toCharArray()
        val key = try {
            deriveArchiveKey(chars, salt)
        } finally {
            chars.fill('\u0000')
        }
        return ChunkedAesGcmInputStream(dis, key)
    }

    private class ChunkedAesGcmOutputStream(
        private val dos: DataOutputStream,
        private val key: SecretKey
    ) : FilterOutputStream(dos) {
        private val buffer = ByteArray(STREAM_CHUNK_BYTES)
        private var count = 0
        private var closed = false

        override fun write(b: Int) {
            if (count == buffer.size) flushChunk()
            buffer[count++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var offset = off
            var remaining = len
            while (remaining > 0) {
                if (count == buffer.size) flushChunk()
                val toCopy = minOf(remaining, buffer.size - count)
                System.arraycopy(b, offset, buffer, count, toCopy)
                count += toCopy
                offset += toCopy
                remaining -= toCopy
            }
        }

        private fun flushChunk() {
            if (count == 0) return
            val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(buffer, 0, count)
            dos.writeInt(iv.size)
            dos.write(iv)
            dos.writeInt(encrypted.size)
            dos.write(encrypted)
            count = 0
        }

        override fun flush() {
            flushChunk()
            dos.flush()
        }

        override fun close() {
            if (closed) return
            closed = true
            try {
                flushChunk()
                dos.writeInt(-1)
                dos.flush()
            } finally {
                buffer.fill(0)
                dos.close()
            }
        }
    }

    private class ChunkedAesGcmInputStream(
        private val dis: DataInputStream,
        private val key: SecretKey
    ) : FilterInputStream(dis) {
        private var currentPlain = ByteArray(0)
        private var pos = 0
        private var eof = false

        private fun refill(): Boolean {
            while (!eof) {
                val ivLen = dis.readInt()
                if (ivLen == -1) {
                    eof = true
                    return false
                }
                require(ivLen in 8..32) { "Corrupt archive IV header" }
                val iv = ByteArray(ivLen)
                dis.readFully(iv)
                val encLen = dis.readInt()
                require(encLen in 1..MAX_ARCHIVE_ENC_CHUNK_BYTES) { "Corrupt or oversized archive encrypted block" }
                val enc = ByteArray(encLen)
                dis.readFully(enc)

                val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                currentPlain.fill(0)
                currentPlain = cipher.doFinal(enc)
                pos = 0
                if (currentPlain.isNotEmpty()) return true
            }
            return false
        }

        override fun read(): Int {
            while (pos >= currentPlain.size) {
                if (!refill()) return -1
            }
            return currentPlain[pos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= currentPlain.size) {
                if (!refill()) return -1
            }
            val avail = minOf(len, currentPlain.size - pos)
            System.arraycopy(currentPlain, pos, b, off, avail)
            pos += avail
            return avail
        }

        override fun close() {
            currentPlain.fill(0)
            dis.close()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(Locale.ROOT, it) }

    private fun String.fromHex(): ByteArray {
        if (length % 2 != 0) return ByteArray(0)
        return try {
            ByteArray(length / 2) { i ->
                substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            ByteArray(0)
        }
    }
}

/**
 * Chunked AES-256-GCM encryption backed by AndroidKeyStore.
 * Supports arbitrary file sizes (photos, videos, PDFs) without buffering entire files in RAM.
 */
open class VaultCryptoManager {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "safai_private_vault_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val CHUNK_SIZE = 256 * 1024
        private const val MAX_ENC_CHUNK_BYTES = CHUNK_SIZE + 1024
        private const val MAGIC_HEADER = 0x53414656 // "SAFV"
    }

    @Synchronized
    protected open fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    fun encryptStream(input: InputStream, output: OutputStream): Long {
        val key = getOrCreateKey()
        val dos = DataOutputStream(output)
        dos.writeInt(MAGIC_HEADER)

        val buffer = ByteArray(CHUNK_SIZE)
        var totalPlainBytes = 0L
        try {
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalPlainBytes += read

                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(buffer, 0, read)

                dos.writeInt(iv.size)
                dos.write(iv)
                dos.writeInt(encrypted.size)
                dos.write(encrypted)
            }
            dos.writeInt(-1) // EOF marker
            dos.flush()
            return totalPlainBytes
        } finally {
            buffer.fill(0)
        }
    }

    fun decryptStream(input: InputStream, output: OutputStream) {
        val key = getOrCreateKey()
        val dis = DataInputStream(input)
        val magic = dis.readInt()
        require(magic == MAGIC_HEADER) { "Invalid encrypted vault container" }

        while (true) {
            val ivLen = dis.readInt()
            if (ivLen == -1) break
            require(ivLen in 8..32) { "Invalid IV header" }
            val iv = ByteArray(ivLen)
            dis.readFully(iv)

            val encLen = dis.readInt()
            require(encLen in 1..MAX_ENC_CHUNK_BYTES) { "Invalid or oversized encrypted block length" }
            val enc = ByteArray(encLen)
            dis.readFully(enc)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(enc)
            try {
                output.write(plain)
            } finally {
                plain.fill(0)
            }
        }
        output.flush()
    }
}
