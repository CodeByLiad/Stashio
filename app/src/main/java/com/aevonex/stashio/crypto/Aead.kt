// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM for small messages (wrapped keys, short fields). Output layout: nonce(12) | ciphertext | tag(16).
 *
 * Nonces are random 96-bit values, which is safe for the handful of messages encrypted under any one key here.
 * Large data must use [ChunkedAead], which never repeats a nonce by construction.
 */
object Aead {
    const val KEY_SIZE = 32
    const val NONCE_SIZE = 12
    const val TAG_SIZE = 16
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun seal(
        key: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray = ByteArray(0),
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
        val body = sealWithNonce(key, nonce, aad, plaintext, 0, plaintext.size)
        return nonce + body
    }

    /** @throws AuthenticationException if the key, AAD or data is wrong. Nothing is returned in that case. */
    fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray = ByteArray(0)): ByteArray {
        if (sealed.size < NONCE_SIZE + TAG_SIZE) throw AuthenticationException()
        val nonce = sealed.copyOfRange(0, NONCE_SIZE)
        return openWithNonce(key, nonce, aad, sealed, NONCE_SIZE, sealed.size - NONCE_SIZE)
    }

    /** Returns ciphertext | tag. The caller must guarantee the nonce is never reused with this key. */
    internal fun sealWithNonce(
        key: ByteArray,
        nonce: ByteArray,
        aad: ByteArray,
        input: ByteArray,
        offset: Int,
        length: Int,
    ): ByteArray {
        val cipher = newCipher(Cipher.ENCRYPT_MODE, key, nonce)
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        return cipher.doFinal(input, offset, length)
    }

    /** [input] holds ciphertext | tag at [offset]. */
    internal fun openWithNonce(
        key: ByteArray,
        nonce: ByteArray,
        aad: ByteArray,
        input: ByteArray,
        offset: Int,
        length: Int,
    ): ByteArray {
        if (length < TAG_SIZE) throw AuthenticationException()
        try {
            val cipher = newCipher(Cipher.DECRYPT_MODE, key, nonce)
            if (aad.isNotEmpty()) cipher.updateAAD(aad)
            return cipher.doFinal(input, offset, length)
        } catch (e: AEADBadTagException) {
            throw AuthenticationException()
        } catch (e: BadPaddingException) {
            throw AuthenticationException()
        } catch (e: GeneralSecurityException) {
            throw AuthenticationException()
        }
    }

    private fun newCipher(mode: Int, key: ByteArray, nonce: ByteArray): Cipher {
        require(key.size == KEY_SIZE) { "key must be $KEY_SIZE bytes" }
        require(nonce.size == NONCE_SIZE) { "nonce must be $NONCE_SIZE bytes" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_SIZE * 8, nonce))
        return cipher
    }
}
