// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ChunkedAeadTest {
    private val chunk = 16
    private val key = randomBytes(32)
    private val aad = "header".toByteArray()
    private val full = chunk + Aead.TAG_SIZE

    @Test
    fun roundTripsAroundEveryChunkBoundary() {
        for (size in listOf(0, 1, chunk - 1, chunk, chunk + 1, 2 * chunk - 1, 2 * chunk, 2 * chunk + 1, 5 * chunk)) {
            val plain = randomBytes(size)
            val sealed = chunkedEncrypt(key, aad, plain, chunk)
            assertEquals("size $size", ChunkedAead.encryptedSize(size.toLong(), chunk), sealed.size.toLong())
            assertArrayEquals("size $size", plain, chunkedDecrypt(key, aad, sealed, chunk))
        }
    }

    @Test
    fun largeFileWithDefaultChunkSize() {
        val plain = randomBytes(300_000)
        val sealed = chunkedEncrypt(key, aad, plain, ChunkedAead.DEFAULT_CHUNK_SIZE)
        assertArrayEquals(plain, chunkedDecrypt(key, aad, sealed, ChunkedAead.DEFAULT_CHUNK_SIZE))
    }

    @Test
    fun sameInputEncryptsDifferentlyEachTime() {
        val plain = randomBytes(40)
        val a = chunkedEncrypt(key, aad, plain, chunk)
        val b = chunkedEncrypt(key, aad, plain, chunk)
        assertEquals(false, a.contentEquals(b))
    }

    @Test
    fun everySingleByteFlipIsRejected() {
        val sealed = chunkedEncrypt(key, aad, randomBytes(3 * chunk + 5), chunk)
        for (i in sealed.indices) {
            val bad = sealed.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertThrows("flip at byte $i", CryptoException::class.java) { chunkedDecrypt(key, aad, bad, chunk) }
        }
    }

    @Test
    fun truncationAtChunkBoundaryIsRejected() {
        val sealed = chunkedEncrypt(key, aad, randomBytes(3 * chunk), chunk)
        val prefix = ChunkedAead.PREFIX_SIZE
        // Drop the final chunk exactly: the remaining stream still looks like whole chunks.
        val cut = sealed.copyOf(sealed.size - full)
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(key, aad, cut, chunk) }
        // Keep only the prefix and one chunk.
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(key, aad, sealed.copyOf(prefix + full), chunk) }
    }

    @Test
    fun truncationMidChunkAndMissingBodyAreRejected() {
        val sealed = chunkedEncrypt(key, aad, randomBytes(3 * chunk), chunk)
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(key, aad, sealed.copyOf(sealed.size - 3), chunk) }
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(key, aad, sealed.copyOf(ChunkedAead.PREFIX_SIZE), chunk) }
        assertThrows(InvalidFormatException::class.java) { chunkedDecrypt(key, aad, ByteArray(3), chunk) }
    }

    @Test
    fun appendedDataIsRejected() {
        val sealed = chunkedEncrypt(key, aad, randomBytes(2 * chunk + 3), chunk)
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(key, aad, sealed + ByteArray(1), chunk) }
        assertThrows(AuthenticationException::class.java) {
            chunkedDecrypt(key, aad, sealed + sealed.copyOfRange(ChunkedAead.PREFIX_SIZE, ChunkedAead.PREFIX_SIZE + full), chunk)
        }
    }

    @Test
    fun reorderedOrDuplicatedChunksAreRejected() {
        val sealed = chunkedEncrypt(key, aad, randomBytes(4 * chunk), chunk)
        val p = ChunkedAead.PREFIX_SIZE
        fun c(i: Int) = sealed.copyOfRange(p + i * full, p + (i + 1) * full)
        val swapped = sealed.copyOf(p) + c(1) + c(0) + c(2) + c(3) + sealed.copyOfRange(p + 4 * full, sealed.size)
        val duplicated = sealed.copyOf(p) + c(0) + c(0) + c(1) + c(2) + c(3) + sealed.copyOfRange(p + 4 * full, sealed.size)
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(key, aad, swapped, chunk) }
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(key, aad, duplicated, chunk) }
    }

    @Test
    fun wrongKeyOrAadIsRejected() {
        val sealed = chunkedEncrypt(key, aad, randomBytes(50), chunk)
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(randomBytes(32), aad, sealed, chunk) }
        assertThrows(AuthenticationException::class.java) { chunkedDecrypt(key, "other".toByteArray(), sealed, chunk) }
    }

    @Test
    fun noPlaintextIsWrittenBeforeFirstChunkVerifies() {
        val sealed = chunkedEncrypt(key, aad, randomBytes(50), chunk)
        val out = ByteArrayOutputStream()
        assertThrows(AuthenticationException::class.java) {
            ChunkedAead.decrypt(randomBytes(32), aad, ByteArrayInputStream(sealed), out, chunk)
        }
        assertEquals(0, out.size())
    }
}
