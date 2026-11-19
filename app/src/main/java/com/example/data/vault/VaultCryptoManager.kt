package com.example.data.vault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Chunked AES-256-GCM encryption backed by AndroidKeyStore.
 * Supports arbitrary file sizes (photos, videos, PDFs) without buffering entire files in RAM.
 */
class VaultCryptoManager {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "safai_private_vault_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val CHUNK_SIZE = 256 * 1024
        private const val MAGIC_HEADER = 0x53414656 // "SAFV"
    }

    private fun getOrCreateKey(): SecretKey {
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
            require(encLen > 0) { "Invalid encrypted block length" }
            val enc = ByteArray(encLen)
            dis.readFully(enc)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(enc)
            output.write(plain)
        }
        output.flush()
    }
}
