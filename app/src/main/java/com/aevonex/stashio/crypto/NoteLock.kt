// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import java.security.SecureRandom
import java.util.Base64

/**
 * Per-note passwords. The text of a locked note is encrypted a second time under a key from its own password
 * (Argon2id), on top of the vault encryption. The stored form is `L1.<salt>.<sealed text>` (url-safe base64).
 * There is no recovery: a forgotten note password means the text is gone.
 */
object NoteLock {
    private val AAD = "stashio/locked-note/v1".toByteArray(Charsets.US_ASCII)
    private const val PREFIX = "L1."
    private const val SALT_BYTES = 16

    class Key internal constructor(internal val salt: ByteArray, internal val key: ByteArray) {
        fun wipe() { key.fill(0) }
    }

    fun isSealed(stored: String) = stored.startsWith(PREFIX)

    fun newKey(password: CharArray, params: Argon2Params = Argon2Params.UNLOCK): Key {
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        return Key(salt, Argon2Kdf.deriveKey(password, salt, params))
    }

    /** Derives the key for an existing note, or null when [stored] is not in our format. Does not check the password. */
    fun keyFor(password: CharArray, stored: String, params: Argon2Params = Argon2Params.UNLOCK): Key? {
        val salt = parts(stored)?.first ?: return null
        return Key(salt, Argon2Kdf.deriveKey(password, salt, params))
    }

    fun seal(key: Key, text: String): String {
        val sealed = Aead.seal(key.key, text.toByteArray(Charsets.UTF_8), AAD)
        return PREFIX + enc(key.salt) + "." + enc(sealed)
    }

    /** @throws AuthenticationException when the password is wrong or the data was changed. */
    fun open(key: Key, stored: String): String {
        val sealed = parts(stored)?.second ?: throw AuthenticationException()
        return String(Aead.open(key.key, sealed, AAD), Charsets.UTF_8)
    }

    private fun parts(stored: String): Pair<ByteArray, ByteArray>? {
        if (!isSealed(stored)) return null
        val p = stored.removePrefix(PREFIX).split('.')
        if (p.size != 2) return null
        return runCatching { dec(p[0]) to dec(p[1]) }.getOrNull()?.takeIf { it.first.size == SALT_BYTES }
    }

    private fun enc(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun dec(s: String) = Base64.getUrlDecoder().decode(s)
}
