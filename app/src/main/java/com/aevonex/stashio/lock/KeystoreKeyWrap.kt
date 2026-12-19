// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.lock

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * A key that lives in the Android Keystore and never leaves it, used to wrap the vault's data key.
 *
 * With [requireAuth] the key can only be used right after a fingerprint or face check, for that one operation,
 * and is destroyed by Android when a new fingerprint is enrolled. The hardware (StrongBox where the phone has it,
 * the trusted environment otherwise) does the encryption; this class only builds the ciphers.
 * Tests pass requireAuth = false, because a test cannot touch a fingerprint sensor.
 */
class KeystoreKeyWrap(private val alias: String, private val requireAuth: Boolean = true) {
    private val keyStore: KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    fun hasKey(): Boolean = keyStore.containsAlias(alias)

    /** Makes a fresh key, replacing any old one. */
    fun createKey() {
        delete()
        val tryStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        try {
            generate(strongBox = tryStrongBox)
        } catch (e: java.security.ProviderException) {
            // StrongBoxUnavailableException (API 28+) is a ProviderException: phones without a StrongBox chip land here.
            if (!tryStrongBox) throw e
            generate(strongBox = false)
        }
    }

    private fun generate(strongBox: Boolean) {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .apply {
                if (requireAuth) {
                    setUserAuthenticationRequired(true)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        // Timeout 0: every single use needs its own biometric check. Strong class only.
                        setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    } else {
                        @Suppress("DEPRECATION")
                        setUserAuthenticationValidityDurationSeconds(-1)
                    }
                    setInvalidatedByBiometricEnrollment(true)
                }
                if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setIsStrongBoxBacked(true)
            }
            .build()
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    fun delete() {
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }

    /** @throws android.security.keystore.KeyPermanentlyInvalidatedException when the fingerprints changed. */
    fun encryptCipher(): Cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }

    /** @throws android.security.keystore.KeyPermanentlyInvalidatedException when the fingerprints changed. */
    fun decryptCipher(blob: ByteArray): Cipher {
        val (iv, _) = split(blob)
        return Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv)) }
    }

    private fun key(): SecretKey = (keyStore.getKey(alias, null) as? SecretKey) ?: throw IllegalStateException("no key")

    companion object {
        private const val PROVIDER = "AndroidKeyStore"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
        private const val VERSION: Byte = 1
        private val AAD = "stashio-bio-v1".toByteArray(Charsets.US_ASCII)

        /** Encrypts with an [encryptCipher] that has been authorised. Layout: version, iv length, iv, ciphertext. */
        fun seal(cipher: Cipher, plain: ByteArray): ByteArray {
            cipher.updateAAD(AAD)
            val ct = cipher.doFinal(plain)
            val iv = cipher.iv
            return byteArrayOf(VERSION, iv.size.toByte()) + iv + ct
        }

        /** Decrypts with a [decryptCipher] that has been authorised. Throws if the blob was changed. */
        fun open(cipher: Cipher, blob: ByteArray): ByteArray {
            val (_, ct) = split(blob)
            cipher.updateAAD(AAD)
            return cipher.doFinal(ct)
        }

        internal fun split(blob: ByteArray): Pair<ByteArray, ByteArray> {
            require(blob.size > 2 && blob[0] == VERSION) { "unknown wrap format" }
            val ivLen = blob[1].toInt() and 0xFF
            require(ivLen in 12..16 && blob.size > 2 + ivLen) { "bad wrap format" }
            return blob.copyOfRange(2, 2 + ivLen) to blob.copyOfRange(2 + ivLen, blob.size)
        }
    }
}

/** When a fingerprint or face may stand in for the password. */
object BiometricPolicy {
    const val MAX_DAYS = 7
    private const val MAX_MILLIS = MAX_DAYS * 24L * 3_600_000L

    /**
     * Biometrics skip the password only for a limited time since the password was last typed, so it is never
     * forgotten. A clock set backwards (a negative gap) also means the password is needed.
     */
    fun allowed(lastPasswordAt: Long, now: Long): Boolean {
        if (lastPasswordAt <= 0L) return false
        val gap = now - lastPasswordAt
        return gap in 0..MAX_MILLIS
    }
}
