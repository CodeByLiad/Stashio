// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom

/** Cheap cost settings so the test suite runs in seconds. Production values are Argon2Params.UNLOCK / BACKUP. */
val FAST_PARAMS = Argon2Params(memoryKiB = 64, iterations = 1, parallelism = 1)

fun hex(s: String): ByteArray {
    val clean = s.replace(" ", "").replace("\n", "")
    return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

fun randomBytes(n: Int): ByteArray = ByteArray(n).also { SecureRandom().nextBytes(it) }

fun chunkedEncrypt(key: ByteArray, aad: ByteArray, plain: ByteArray, chunkSize: Int): ByteArray {
    val out = ByteArrayOutputStream()
    ChunkedAead.encrypt(key, aad, ByteArrayInputStream(plain), out, chunkSize = chunkSize)
    return out.toByteArray()
}

fun chunkedDecrypt(key: ByteArray, aad: ByteArray, sealed: ByteArray, chunkSize: Int): ByteArray {
    val out = ByteArrayOutputStream()
    ChunkedAead.decrypt(key, aad, ByteArrayInputStream(sealed), out, chunkSize)
    return out.toByteArray()
}
