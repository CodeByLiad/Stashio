// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import com.aevonex.stashio.crypto.ChunkedAead
import com.aevonex.stashio.crypto.toHexString
import com.aevonex.stashio.crypto.wipe
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom

/**
 * Photos and documents, each encrypted into its own file (streaming AES-256-GCM, see ChunkedAead).
 * Files are named by a random id only, so nothing about the content or original name is visible on disk.
 *
 * The id is part of the authenticated data, so an attacker with file access cannot swap one attachment's file
 * for another's. Writes go to a temporary file and are renamed into place, so a crash never leaves a
 * half-written attachment under its real name.
 */
class AttachmentStore(private val dir: File, key: ByteArray) : Closeable {
    private val key: ByteArray = key.copyOf()

    init {
        dir.mkdirs()
    }

    fun newId(random: SecureRandom = SecureRandom()): String =
        ByteArray(ID_BYTES).also(random::nextBytes).toHexString()

    /** Encrypts [source] under [id]. Returns the plaintext size in bytes. */
    fun write(id: String, source: InputStream): Long {
        val target = fileFor(id)
        val temp = File(dir, "$id.tmp")
        val counting = CountingInputStream(source)
        try {
            FileOutputStream(temp).use { out ->
                ChunkedAead.encrypt(key, aad(id), counting, out)
                out.fd.sync()
            }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Throwable) {
            temp.delete()
            throw e
        }
        return counting.count
    }

    /**
     * Decrypts into [out]. Each chunk is verified before it is written, but a damaged file fails part-way:
     * write to a temporary destination and discard it on failure.
     * @throws com.aevonex.stashio.crypto.AuthenticationException if the file was changed or swapped.
     */
    fun read(id: String, out: OutputStream) {
        FileInputStream(fileFor(id)).use { ChunkedAead.decrypt(key, aad(id), it, out) }
    }

    /** For images and small files. Refuses anything larger than [maxBytes] rather than exhausting memory. */
    fun readBytes(id: String, maxBytes: Int = DEFAULT_MAX_IN_MEMORY): ByteArray {
        val out = LimitedByteArrayOutputStream(maxBytes)
        read(id, out)
        return out.toByteArray()
    }

    fun exists(id: String): Boolean = fileFor(id).isFile

    fun delete(id: String): Boolean = fileFor(id).delete()

    fun listIds(): Set<String> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".bin") }
            ?.map { it.name.removeSuffix(".bin") }
            ?.filter { ID_PATTERN.matches(it) }
            ?.toSet()
            ?: emptySet()

    /** Deletes every attachment file whose id is not in [keep], and any leftover temporary files. */
    fun sweep(keep: Set<String>): Int {
        var removed = 0
        dir.listFiles()?.forEach { f ->
            val orphan = when {
                f.name.endsWith(".tmp") -> true
                f.name.endsWith(".bin") -> f.name.removeSuffix(".bin") !in keep
                else -> false
            }
            if (orphan && f.delete()) removed++
        }
        return removed
    }

    /** Removes the whole attachment folder. Used when the vault is reset. */
    fun deleteAll() {
        dir.deleteRecursively()
    }

    override fun close() {
        key.wipe()
    }

    private fun fileFor(id: String): File {
        // The id is used in a path, so anything other than our own id format is refused (no "../").
        require(ID_PATTERN.matches(id)) { "invalid attachment id" }
        return File(dir, "$id.bin")
    }

    private fun aad(id: String): ByteArray = "stashio/attachment/v1/$id".toByteArray(Charsets.US_ASCII)

    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        var count = 0L
            private set

        override fun read(): Int = super.read().also { if (it >= 0) count++ }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) count += it }
    }

    private class LimitedByteArrayOutputStream(private val limit: Int) : ByteArrayOutputStream() {
        override fun write(b: Int) {
            check(1)
            super.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            check(len)
            super.write(b, off, len)
        }

        private fun check(extra: Int) {
            if (size().toLong() + extra > limit) throw IOException("attachment larger than $limit bytes")
        }
    }

    companion object {
        const val ID_BYTES = 16
        const val DEFAULT_MAX_IN_MEMORY = 32 * 1024 * 1024
        val ID_PATTERN = Regex("[0-9a-f]{32}")
    }
}
