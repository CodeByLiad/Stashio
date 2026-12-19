// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import androidx.test.platform.app.InstrumentationRegistry
import com.aevonex.stashio.crypto.AuthenticationException
import com.aevonex.stashio.crypto.ChunkedAead
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.SecureRandom
import java.util.UUID

class AttachmentStoreTest {
    private lateinit var dir: File
    private lateinit var store: AttachmentStore
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }

    @Before
    fun setUp() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        dir = File(cache, "att-" + UUID.randomUUID())
        store = AttachmentStore(dir, key)
    }

    @After
    fun tearDown() {
        store.close()
        dir.deleteRecursively()
    }

    private fun bytes(n: Int) = ByteArray(n).also { SecureRandom().nextBytes(it) }

    @Test
    fun roundTripsAcrossChunkBoundaries() {
        val chunk = ChunkedAead.DEFAULT_CHUNK_SIZE
        for (size in listOf(0, 1, chunk - 1, chunk, chunk + 1, 3 * chunk + 17)) {
            val plain = bytes(size)
            val id = store.newId()
            assertEquals(size.toLong(), store.write(id, plain.inputStream()))
            assertArrayEquals("size $size", plain, store.readBytes(id))
        }
    }

    @Test
    fun fileOnDiskIsCiphertextOfTheExpectedSize() {
        val marker = "TOP-SECRET-MARKER-0123456789".toByteArray()
        val plain = ByteArray(5000) { marker[it % marker.size] }
        val id = store.newId()
        store.write(id, plain.inputStream())
        val onDisk = File(dir, "$id.bin").readBytes()
        assertEquals(ChunkedAead.encryptedSize(plain.size.toLong()), onDisk.size.toLong())
        assertFalse(String(onDisk, Charsets.ISO_8859_1).contains("TOP-SECRET-MARKER"))
    }

    @Test
    fun aModifiedFileIsRejected() {
        val id = store.newId()
        store.write(id, bytes(200_000).inputStream())
        val f = File(dir, "$id.bin")
        val data = f.readBytes()
        data[data.size / 2] = (data[data.size / 2].toInt() xor 1).toByte()
        f.writeBytes(data)
        assertThrows(AuthenticationException::class.java) { store.readBytes(id) }
    }

    @Test
    fun aTruncatedFileIsRejected() {
        val id = store.newId()
        store.write(id, bytes(200_000).inputStream())
        val f = File(dir, "$id.bin")
        val data = f.readBytes()
        f.writeBytes(data.copyOf(data.size - (ChunkedAead.DEFAULT_CHUNK_SIZE + 16)))
        assertThrows(AuthenticationException::class.java) { store.readBytes(id) }
    }

    @Test
    fun aFileCopiedUnderAnotherIdIsRejected() {
        val a = store.newId()
        val b = store.newId()
        store.write(a, bytes(100).inputStream())
        File(dir, "$a.bin").copyTo(File(dir, "$b.bin"))
        assertThrows(AuthenticationException::class.java) { store.readBytes(b) }
    }

    @Test
    fun aDifferentKeyCannotReadTheFile() {
        val id = store.newId()
        store.write(id, bytes(100).inputStream())
        AttachmentStore(dir, bytes(32)).use {
            assertThrows(AuthenticationException::class.java) { it.readBytes(id) }
        }
    }

    @Test
    fun idsThatCouldEscapeTheFolderAreRefused() {
        for (bad in listOf("", "../secret", "..\\x", "a/b", "ABCDEF0123456789ABCDEF0123456789", "short", "0".repeat(33))) {
            assertThrows("id '$bad'", IllegalArgumentException::class.java) { store.exists(bad) }
            assertThrows("id '$bad'", IllegalArgumentException::class.java) { store.write(bad, ByteArray(1).inputStream()) }
        }
    }

    @Test
    fun readBytesRefusesFilesLargerThanTheLimit() {
        val id = store.newId()
        store.write(id, bytes(10_000).inputStream())
        assertThrows(IOException::class.java) { store.readBytes(id, maxBytes = 5_000) }
        assertEquals(10_000, store.readBytes(id, maxBytes = 10_000).size)
    }

    @Test
    fun aFailedWriteLeavesNoFiles() {
        val id = store.newId()
        val broken = object : InputStream() {
            var n = 0
            override fun read(): Int = if (n++ < 100) 7 else throw IOException("boom")
        }
        assertThrows(IOException::class.java) { store.write(id, broken) }
        assertFalse(store.exists(id))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun deleteAndSweepAndList() {
        val a = store.newId(); val b = store.newId(); val c = store.newId()
        listOf(a, b, c).forEach { store.write(it, bytes(10).inputStream()) }
        assertEquals(setOf(a, b, c), store.listIds())
        assertTrue(store.delete(a)); assertFalse(store.delete(a))
        assertEquals(1, store.sweep(setOf(b)))
        assertEquals(setOf(b), store.listIds())
    }

    @Test
    fun readStreamsToAnyOutput() {
        val plain = bytes(150_000)
        val id = store.newId()
        store.write(id, plain.inputStream())
        val out = ByteArrayOutputStream()
        store.read(id, out)
        assertArrayEquals(plain, out.toByteArray())
    }
}
