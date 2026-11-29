package com.example.data.scan

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import kotlin.math.min

class Hasher {
    /** first 64KB + last 64KB + size, SHA-1. Cheap filter only. NEVER used to declare a duplicate. */
    fun quick(open: () -> InputStream, size: Long): String {
        val md = MessageDigest.getInstance("SHA-1")
        md.update(size.toString().toByteArray())
        open().use { s ->
            val buf = ByteArray(QUICK_WINDOW_BYTES)
            val n1 = s.readFully(buf)
            md.update(buf, 0, n1)
            if (size > QUICK_WINDOW_BYTES) {
                val toSkip = (size - QUICK_WINDOW_BYTES) - n1
                if (toSkip > 0) {
                    s.skipFully(toSkip)
                }
                val n2 = s.readFully(buf)
                md.update(buf, 0, n2)
            }
        }
        return md.digest().toHex()
    }

    /**
     * O(1)-seek quick hash directly on a File using FileChannel.
     * Byte-for-byte identical to [quick] for all file sizes while avoiding multi-GB stream skips.
     */
    fun quickFile(file: File): String {
        val size = file.length()
        val md = MessageDigest.getInstance("SHA-1")
        md.update(size.toString().toByteArray())
        FileChannel.open(file.toPath(), StandardOpenOption.READ).use { channel ->
            val buf = ByteBuffer.allocate(QUICK_WINDOW_BYTES)
            readChannelIntoDigest(channel, 0L, min(size, QUICK_WINDOW_BYTES.toLong()).toInt(), buf, md)
            if (size > QUICK_WINDOW_BYTES) {
                val tailStart = maxOf(QUICK_WINDOW_BYTES.toLong(), size - QUICK_WINDOW_BYTES)
                val tailLen = (size - tailStart).toInt()
                if (tailLen > 0) {
                    readChannelIntoDigest(channel, tailStart, tailLen, buf, md)
                }
            }
        }
        return md.digest().toHex()
    }

    /** Streaming SHA-256, 64KB buffer, never loads file in memory. The ONLY basis for "Exact duplicate". */
    fun full(open: () -> InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        open().use { s ->
            val buf = ByteArray(QUICK_WINDOW_BYTES)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().toHex()
    }

    /**
     * High-throughput SHA-256 using chunked memory-mapped I/O (`FileChannel.MapMode.READ_ONLY`)
     * for large files (>= 16 MB) with direct `ByteBuffer` fallback. Identical output to [full].
     */
    fun fullFile(file: File): String {
        val size = file.length()
        if (size < MMAP_THRESHOLD_BYTES) {
            return full { file.inputStream() }
        }
        val md = MessageDigest.getInstance("SHA-256")
        FileChannel.open(file.toPath(), StandardOpenOption.READ).use { channel ->
            var offset = 0L
            while (offset < size) {
                val chunkSize = min(MMAP_CHUNK_BYTES, size - offset)
                val mapped = runCatching {
                    channel.map(FileChannel.MapMode.READ_ONLY, offset, chunkSize)
                }.getOrNull()
                if (mapped != null) {
                    md.update(mapped)
                    offset += chunkSize
                } else {
                    // Fallback to direct ByteBuffer NIO reads if mmap is restricted on this filesystem
                    val direct = ByteBuffer.allocateDirect(NIO_DIRECT_BUFFER_BYTES)
                    channel.position(offset)
                    while (true) {
                        direct.clear()
                        val read = channel.read(direct)
                        if (read <= 0) break
                        direct.flip()
                        md.update(direct)
                        offset += read
                    }
                    break
                }
            }
        }
        return md.digest().toHex()
    }

    private fun readChannelIntoDigest(
        channel: FileChannel,
        position: Long,
        targetBytes: Int,
        buf: ByteBuffer,
        md: MessageDigest
    ) {
        channel.position(position)
        var remaining = targetBytes
        while (remaining > 0) {
            buf.clear()
            if (remaining < buf.capacity()) {
                buf.limit(remaining)
            }
            val read = channel.read(buf)
            if (read <= 0) break
            buf.flip()
            md.update(buf)
            remaining -= read
        }
    }

    companion object {
        const val QUICK_WINDOW_BYTES = 65_536
        const val MMAP_THRESHOLD_BYTES = 16L * 1024L * 1024L
        private const val MMAP_CHUNK_BYTES = 32L * 1024L * 1024L
        private const val NIO_DIRECT_BUFFER_BYTES = 256 * 1024
    }
}

private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

private fun InputStream.readFully(b: ByteArray): Int {
    var t = 0
    while (t < b.size) {
        val n = read(b, t, b.size - t)
        if (n < 0) break
        t += n
    }
    return t
}

private fun InputStream.skipFully(n: Long) {
    var left = n
    while (left > 0) {
        val s = skip(left)
        if (s <= 0) {
            if (read() < 0) return
            left--
        } else left -= s
    }
}
