// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import java.nio.ByteBuffer
import java.security.SecureRandom

/**
 * Protects a random 256-bit key with a password. Used for the vault key, the decoy (duress) vault key and
 * per-note locks. Changing a password only re-wraps the key; the data it protects is not touched.
 *
 * Blob layout (93 bytes): magic(4) | version(1) | memKiB(4) | iterations(4) | parallelism(4) | salt(16) | sealed(60)
 * where sealed = nonce(12) | encrypted key(32) | tag(16). The first 33 bytes are authenticated as AAD, so changing
 * the cost parameters or salt makes unwrapping fail.
 */
object PasswordKeyWrap {
    const val VERSION: Byte = 1
    const val SECRET_SIZE = 32
    const val SALT_SIZE = 16
    const val MAGIC_SIZE = 4
    private const val AAD_SIZE = MAGIC_SIZE + 1 + 12 + SALT_SIZE // 33
    const val ENCODED_SIZE = AAD_SIZE + Aead.NONCE_SIZE + SECRET_SIZE + Aead.TAG_SIZE // 93

    fun wrap(
        secret: ByteArray,
        password: CharArray,
        params: Argon2Params,
        magic: ByteArray,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        require(secret.size == SECRET_SIZE) { "secret must be $SECRET_SIZE bytes" }
        require(magic.size == MAGIC_SIZE) { "magic must be $MAGIC_SIZE bytes" }
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val aad = ByteBuffer.allocate(AAD_SIZE)
            .put(magic).put(VERSION)
            .putInt(params.memoryKiB).putInt(params.iterations).putInt(params.parallelism)
            .put(salt)
            .array()
        val kek = Argon2Kdf.deriveKey(password, salt, params)
        try {
            return aad + Aead.seal(kek, secret, aad, random)
        } finally {
            kek.wipe()
        }
    }

    /** @throws WrongPasswordException for a wrong password or any modification of the blob. */
    fun unwrap(blob: ByteArray, password: CharArray, magic: ByteArray): ByteArray {
        val params = readParams(blob, magic)
        val salt = blob.copyOfRange(MAGIC_SIZE + 1 + 12, AAD_SIZE)
        val aad = blob.copyOfRange(0, AAD_SIZE)
        val sealed = blob.copyOfRange(AAD_SIZE, blob.size)
        val kek = Argon2Kdf.deriveKey(password, salt, params)
        try {
            return Aead.open(kek, sealed, aad)
        } catch (e: AuthenticationException) {
            throw WrongPasswordException()
        } finally {
            kek.wipe()
        }
    }

    /** Validates structure and returns the stored cost parameters without doing any expensive work. */
    fun readParams(blob: ByteArray, magic: ByteArray): Argon2Params {
        if (blob.size != ENCODED_SIZE) throw InvalidFormatException("wrong length")
        if (!blob.copyOfRange(0, MAGIC_SIZE).contentEquals(magic)) throw InvalidFormatException("wrong magic")
        if (blob[MAGIC_SIZE] != VERSION) throw InvalidFormatException("unsupported version")
        val buf = ByteBuffer.wrap(blob, MAGIC_SIZE + 1, 12)
        return try {
            Argon2Params(buf.int, buf.int, buf.int)
        } catch (e: IllegalArgumentException) {
            throw InvalidFormatException("cost parameters out of range")
        }
    }
}
