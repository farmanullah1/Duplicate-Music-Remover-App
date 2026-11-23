package com.example.data.scan

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import kotlin.math.min

/**
 * Lightweight, zero-dependency streaming document & PDF near-duplicate analyzer.
 * Extracts normalized 3-word text shingles into a 64-bit SimHash for LSH candidate lookup
 * and performs exact Jaccard similarity verification on candidate pairs.
 */
object DocumentSimilarity {

    private val SUPPORTED_TEXT_EXTS = setOf("txt", "md", "csv", "json", "xml", "log", "html", "htm", "rtf", "ini", "yaml", "yml")
    private const val MAX_READ_BYTES = 256 * 1024 // 256 KB cap keeps scans fast and low-memory

    fun isSupportedExtension(ext: String): Boolean {
        val lower = ext.lowercase(Locale.ROOT)
        return lower == "pdf" || lower in SUPPORTED_TEXT_EXTS
    }

    fun computeSimHash(path: String, ext: String): Long? {
        val tokens = extractShingles(path, ext)
        if (tokens.size < 6) return null

        val v = IntArray(64)
        for (token in tokens) {
            val h = fnv1a64(token)
            for (bit in 0 until 64) {
                if (((h ushr bit) and 1L) == 1L) v[bit]++ else v[bit]--
            }
        }
        var simHash = 0L
        for (bit in 0 until 64) {
            if (v[bit] > 0) simHash = simHash or (1L shl bit)
        }
        return if (simHash == 0L || simHash == -1L) simHash xor 0x5A5A5A5A5A5A5A5AL else simHash
    }

    fun jaccardSimilarity(pathA: String, extA: String, pathB: String, extB: String): Float {
        val setA = extractShingles(pathA, extA)
        val setB = extractShingles(pathB, extB)
        if (setA.isEmpty() || setB.isEmpty()) return 0f
        var intersection = 0
        val (smaller, larger) = if (setA.size <= setB.size) setA to setB else setB to setA
        for (s in smaller) {
            if (s in larger) intersection++
        }
        val union = setA.size + setB.size - intersection
        return if (union <= 0) 0f else intersection.toFloat() / union.toFloat()
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    internal fun extractShinglesFromText(rawText: String): Set<String> {
        val words = ArrayList<String>(512)
        val current = StringBuilder(24)
        for (ch in rawText) {
            if (ch.isLetterOrDigit()) {
                current.append(ch.lowercaseChar())
            } else if (current.isNotEmpty()) {
                if (current.length >= 2) words.add(current.toString())
                current.setLength(0)
                if (words.size >= 1800) break
            }
        }
        if (current.length >= 2 && words.size < 1800) {
            words.add(current.toString())
        }
        if (words.size < 3) return emptySet()

        val shingles = HashSet<String>(min(words.size, 1200))
        for (i in 0..words.size - 3) {
            shingles.add("${words[i]} ${words[i + 1]} ${words[i + 2]}")
        }
        return shingles
    }

    internal fun extractReadablePdfText(bytes: ByteArray): String {
        val sb = StringBuilder(min(bytes.size, 32768))
        var inParens = false
        var escaped = false
        var i = 0
        while (i < bytes.size && sb.length < 24_000) {
            val b = bytes[i].toInt() and 0xFF
            if (escaped) {
                val c = b.toChar()
                if (c.isLetterOrDigit() || c == ' ') sb.append(c)
                escaped = false
            } else if (b == '\\'.code && inParens) {
                escaped = true
            } else if (b == '('.code) {
                inParens = true
                sb.append(' ')
            } else if (b == ')'.code) {
                inParens = false
                sb.append(' ')
            } else if (inParens) {
                if (b in 32..126) sb.append(b.toChar())
            }
            i++
        }
        // Fallback: if compressed streams yielded very few literal parenthesized strings, scan plain ASCII tokens
        if (sb.length < 80) {
            var run = 0
            val fallback = StringBuilder(min(bytes.size, 16_000))
            for (raw in bytes) {
                val b = raw.toInt() and 0xFF
                if (b in 32..126) {
                    fallback.append(b.toChar())
                    run++
                } else {
                    if (run >= 4) fallback.append(' ')
                    run = 0
                }
                if (fallback.length >= 16_000) break
            }
            return fallback.toString()
        }
        return sb.toString()
    }

    private fun extractShingles(path: String, ext: String): Set<String> {
        val f = File(path)
        if (!f.exists() || !f.isFile || f.length() < 64L) return emptySet()
        return runCatching {
            val bytes = BufferedInputStream(FileInputStream(f), 16 * 1024).use { input ->
                val buf = ByteArray(min(f.length().toInt().coerceAtLeast(0), MAX_READ_BYTES))
                var readTotal = 0
                while (readTotal < buf.size) {
                    val n = input.read(buf, readTotal, buf.size - readTotal)
                    if (n <= 0) break
                    readTotal += n
                }
                if (readTotal == buf.size) buf else buf.copyOf(readTotal)
            }
            val text = if (ext.equals("pdf", ignoreCase = true)) {
                extractReadablePdfText(bytes)
            } else {
                String(bytes, Charsets.UTF_8)
            }
            extractShinglesFromText(text)
        }.getOrElse { emptySet() }
    }

    private fun fnv1a64(s: String): Long {
        var hash = -0x340d631b7bdddcdbL
        for (i in 0 until s.length) {
            hash = hash xor s[i].code.toLong()
            hash *= 0x100000001b3L
        }
        // Finalizer avalanche mix (Murmur3 fmix64) for uniform 64-bit SimHash projections
        hash = hash xor (hash ushr 33)
        hash *= -0xae502812aa7333L
        hash = hash xor (hash ushr 33)
        hash *= -0x3b314601e57a13adL
        hash = hash xor (hash ushr 33)
        return hash
    }
}
