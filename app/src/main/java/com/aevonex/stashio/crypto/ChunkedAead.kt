// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom

/**
 * Streaming AES-256-GCM for photos, documents and backups, so a large file never has to fit in memory.
 *
 * Stream layout: prefix(7) | chunk | chunk | ... | final chunk. Each chunk is ciphertext | tag(16).
 * Chunk nonce = prefix(7) | counter(4, big-endian) | lastFlag(1).
 *
 * - A fresh random prefix per stream plus a counter means a nonce is never reused under one key.
 * - The last-chunk flag is authenticated, so cutting a stream short at a chunk boundary fails verification.
 * - Reordering, duplicating or dropping chunks changes the counter and fails verification.
 * - [aad] (for example the file header) is authenticated in every chunk.
 *
 * On decrypt each chunk is verified before its plaintext is written. If the stream fails part-way, the output
 * holds verified-but-incomplete data: callers must write to a temporary file and delete it on failure.
 */
object ChunkedAead {
    const val DEFAULT_CHUNK_SIZE = 64 * 1024
    const val PREFIX_SIZE = 7
    private const val MAX_CHUNKS = 0xFFFF_FFFFL

    fun encrypt(
        key: ByteArray,
        aad: ByteArray,
        input: InputStream,
        output: OutputStream,
        random: SecureRandom = SecureRandom(),
        chunkSize: Int = DEFAULT_CHUNK_SIZE,
    ) {
        require(chunkSize > 0) { "chunkSize must be positive" }
        val prefix = ByteArray(PREFIX_SIZE).also(random::nextBytes)
        output.write(prefix)
        var current = ByteArray(chunkSize)
        var next = ByteArray(chunkSize)
        var currentLen = readFully(input, current)
        var counter = 0L
        try {
            while (true) {
                // A short read means end of input; a full chunk is last only if nothing follows it.
                val nextLen = if (currentLen < chunkSize) 0 else readFully(input, next)
                val last = nextLen == 0
                val nonce = nonce(prefix, counter, last)
                output.write(Aead.sealWithNonce(key, nonce, aad, current, 0, currentLen))
                if (last) break
                counter++
                if (counter > MAX_CHUNKS) throw CryptoException("stream too long")
                val swap = current; current = next; next = swap
                currentLen = nextLen
            }
        } finally {
            current.wipe()
            next.wipe()
        }
    }

    /** @throws AuthenticationException on a wrong key/AAD, tampering, reordering or truncation. */
    fun decrypt(
        key: ByteArray,
        aad: ByteArray,
        input: InputStream,
        output: OutputStream,
        chunkSize: Int = DEFAULT_CHUNK_SIZE,
    ) {
        require(chunkSize > 0) { "chunkSize must be positive" }
        val fullSize = chunkSize + Aead.TAG_SIZE
        val prefix = ByteArray(PREFIX_SIZE)
        if (readFully(input, prefix) < PREFIX_SIZE) throw InvalidFormatException("stream too short")
        var current = ByteArray(fullSize)
        var next = ByteArray(fullSize)
        var currentLen = readFully(input, current)
        var counter = 0L
        try {
            while (true) {
                val nextLen = if (currentLen < fullSize) 0 else readFully(input, next)
                val last = nextLen == 0
                if (currentLen < Aead.TAG_SIZE) throw AuthenticationException("stream truncated")
                val nonce = nonce(prefix, counter, last)
                val plain = Aead.openWithNonce(key, nonce, aad, current, 0, currentLen)
                try {
                    output.write(plain)
                } finally {
                    plain.wipe()
                }
                if (last) break
                counter++
                if (counter > MAX_CHUNKS) throw CryptoException("stream too long")
                val swap = current; current = next; next = swap
                currentLen = nextLen
            }
        } finally {
            current.wipe()
            next.wipe()
        }
    }

    /** Number of bytes [encrypt] produces for [plainSize] bytes of input. */
    fun encryptedSize(plainSize: Long, chunkSize: Int = DEFAULT_CHUNK_SIZE): Long {
        val chunks = if (plainSize == 0L) 1L else (plainSize + chunkSize - 1) / chunkSize
        return PREFIX_SIZE + plainSize + chunks * Aead.TAG_SIZE
    }

    private fun nonce(prefix: ByteArray, counter: Long, last: Boolean): ByteArray {
        val n = ByteArray(Aead.NONCE_SIZE)
        System.arraycopy(prefix, 0, n, 0, PREFIX_SIZE)
        n[7] = (counter ushr 24).toByte()
        n[8] = (counter ushr 16).toByte()
        n[9] = (counter ushr 8).toByte()
        n[10] = counter.toByte()
        n[11] = if (last) 1 else 0
        return n
    }

    /** Reads until [buf] is full or the stream ends. Returns the number of bytes read. */
    private fun readFully(input: InputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = input.read(buf, total, buf.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }
}
