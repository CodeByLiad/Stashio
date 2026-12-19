// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.text.Normalizer

/** Password to 256-bit key using Argon2id (RFC 9106). Pure Java, no native code. */
object Argon2Kdf {
    const val KEY_SIZE = 32
    const val MIN_SALT_SIZE = 16

    /**
     * Derives a 32-byte key. The password is Unicode-normalised (NFKC) so the same typed text always gives the
     * same key regardless of keyboard or input method. The caller owns and should wipe the returned key.
     *
     * Known limitation of the JVM: normalising creates an immutable String copy of the password that cannot be
     * wiped. Everything else (the UTF-8 bytes, the key) is wiped.
     */
    fun deriveKey(password: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
        require(password.isNotEmpty()) { "password must not be empty" }
        val pw = encodePassword(password)
        try {
            return deriveRaw(pw, salt, params, KEY_SIZE)
        } finally {
            pw.wipe()
        }
    }

    internal fun encodePassword(password: CharArray): ByteArray =
        Normalizer.normalize(String(password), Normalizer.Form.NFKC).toByteArray(Charsets.UTF_8)

    /** Raw Argon2id. [secret] and [additional] exist so the RFC 9106 test vector can be checked exactly. */
    internal fun deriveRaw(
        password: ByteArray,
        salt: ByteArray,
        params: Argon2Params,
        outLength: Int,
        secret: ByteArray? = null,
        additional: ByteArray? = null,
    ): ByteArray {
        require(salt.size >= MIN_SALT_SIZE) { "salt must be at least $MIN_SALT_SIZE bytes" }
        val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withIterations(params.iterations)
            .withMemoryAsKB(params.memoryKiB)
            .withParallelism(params.parallelism)
        if (secret != null) builder.withSecret(secret)
        if (additional != null) builder.withAdditional(additional)
        val generator = Argon2BytesGenerator()
        generator.init(builder.build())
        val out = ByteArray(outLength)
        generator.generateBytes(password, out)
        return out
    }
}
