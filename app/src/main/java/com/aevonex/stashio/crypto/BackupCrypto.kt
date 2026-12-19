// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom

/**
 * Encrypts a backup file under a password that is separate from the app's master password.
 * The same file format is used for every target (Google Drive, local file, WebDAV), and nothing but this
 * file ever leaves the device. The password is never stored or sent anywhere.
 *
 * File layout: header(33) | [ChunkedAead stream]
 * header = magic "STBK"(4) | version(1) | memKiB(4) | iterations(4) | parallelism(4) | salt(16)
 * The header is authenticated as AAD of every chunk. The key is Argon2id(password, salt) run through HKDF with
 * a backup-specific label, so it can never equal a vault key even if a password is reused.
 *
 * The format is public (this file and the docs) so a backup can be decrypted without the app.
 */
object BackupCrypto {
    val MAGIC: ByteArray = "STBK".toByteArray(Charsets.US_ASCII)
    const val VERSION: Byte = 1
    const val HEADER_SIZE = 4 + 1 + 12 + 16
    private const val SALT_SIZE = 16
    private val KEY_INFO = "stashio/v1/backup".toByteArray(Charsets.US_ASCII)

    fun encrypt(
        input: InputStream,
        output: OutputStream,
        password: CharArray,
        params: Argon2Params = Argon2Params.BACKUP,
        random: SecureRandom = SecureRandom(),
        chunkSize: Int = ChunkedAead.DEFAULT_CHUNK_SIZE,
    ) {
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_SIZE)
            .put(MAGIC).put(VERSION)
            .putInt(params.memoryKiB).putInt(params.iterations).putInt(params.parallelism)
            .put(salt)
            .array()
        val key = deriveKey(password, salt, params)
        try {
            output.write(header)
            ChunkedAead.encrypt(key, header, input, output, random, chunkSize)
        } finally {
            key.wipe()
        }
    }

    /**
     * @throws InvalidFormatException if this is not a Stashio backup, or asks for unreasonable cost settings.
     * @throws AuthenticationException for a wrong password, a modified file or a truncated file. Wrong password
     *   is detected on the first chunk, before any plaintext is written.
     */
    fun decrypt(
        input: InputStream,
        output: OutputStream,
        password: CharArray,
        chunkSize: Int = ChunkedAead.DEFAULT_CHUNK_SIZE,
    ) {
        val header = ByteArray(HEADER_SIZE)
        var read = 0
        while (read < HEADER_SIZE) {
            val n = input.read(header, read, HEADER_SIZE - read)
            if (n < 0) throw InvalidFormatException("file too short")
            read += n
        }
        if (!header.copyOfRange(0, 4).contentEquals(MAGIC)) throw InvalidFormatException("not a Stashio backup")
        if (header[4] != VERSION) throw InvalidFormatException("unsupported backup version")
        val buf = ByteBuffer.wrap(header, 5, 12)
        val params = try {
            Argon2Params(buf.int, buf.int, buf.int)
        } catch (e: IllegalArgumentException) {
            throw InvalidFormatException("cost parameters out of range")
        }
        val salt = header.copyOfRange(17, HEADER_SIZE)
        val key = deriveKey(password, salt, params)
        try {
            ChunkedAead.decrypt(key, header, input, output, chunkSize)
        } finally {
            key.wipe()
        }
    }

    /** "Test restore": decrypts everything and discards it. Succeeds only if the whole file is intact. */
    fun verify(input: InputStream, password: CharArray, chunkSize: Int = ChunkedAead.DEFAULT_CHUNK_SIZE) {
        decrypt(input, DiscardOutputStream, password, chunkSize)
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
        val master = Argon2Kdf.deriveKey(password, salt, params)
        try {
            return Hkdf.derive(master, null, KEY_INFO, Aead.KEY_SIZE)
        } finally {
            master.wipe()
        }
    }

    private object DiscardOutputStream : OutputStream() {
        override fun write(b: Int) {}
        override fun write(b: ByteArray, off: Int, len: Int) {}
    }
}
