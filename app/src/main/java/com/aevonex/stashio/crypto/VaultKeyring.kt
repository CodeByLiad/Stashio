// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import java.security.SecureRandom

/** What a derived key is for. Each purpose gets an independent key from the same data key. */
enum class KeyPurpose(internal val info: String) {
    DATABASE("stashio/v1/database"),
    ATTACHMENTS("stashio/v1/attachments"),
}

/**
 * The vault's key hierarchy:
 *
 *   master password --Argon2id--> key-encryption key --wraps--> random data key --HKDF--> per-purpose keys
 *
 * The header (a [PasswordKeyWrap] blob) is safe to store next to the data. The data key exists in memory only
 * while the vault is unlocked. A later milestone adds a second wrap by the Android Keystore for hardware
 * protection on top of the password.
 */
object VaultKeyring {
    val MAGIC: ByteArray = "STVH".toByteArray(Charsets.US_ASCII)
    private const val DERIVED_KEY_SIZE = 32

    /** [dataKey] belongs to the caller, who must wipe it when locking. */
    class Created(val header: ByteArray, val dataKey: ByteArray)

    fun create(
        password: CharArray,
        params: Argon2Params = Argon2Params.UNLOCK,
        random: SecureRandom = SecureRandom(),
    ): Created {
        val dataKey = ByteArray(PasswordKeyWrap.SECRET_SIZE).also(random::nextBytes)
        return Created(PasswordKeyWrap.wrap(dataKey, password, params, MAGIC, random), dataKey)
    }

    /** @throws WrongPasswordException for a wrong password or a damaged header. */
    fun unlock(header: ByteArray, password: CharArray): ByteArray =
        PasswordKeyWrap.unwrap(header, password, MAGIC)

    /** Returns a new header with a new salt. The data key, and therefore all stored data, is unchanged. */
    fun changePassword(
        header: ByteArray,
        oldPassword: CharArray,
        newPassword: CharArray,
        newParams: Argon2Params = Argon2Params.UNLOCK,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        val dataKey = unlock(header, oldPassword)
        try {
            return PasswordKeyWrap.wrap(dataKey, newPassword, newParams, MAGIC, random)
        } finally {
            dataKey.wipe()
        }
    }

    fun subKey(dataKey: ByteArray, purpose: KeyPurpose): ByteArray =
        Hkdf.derive(dataKey, null, purpose.info.toByteArray(Charsets.US_ASCII), DERIVED_KEY_SIZE)
}
