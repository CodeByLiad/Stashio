// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class Argon2KdfTest {

    /** RFC 9106 section 5.3, Argon2id test vector. Proves the primitive matches the standard. */
    @Test
    fun rfc9106Argon2idVector() {
        val password = ByteArray(32) { 0x01 }
        val salt = ByteArray(16) { 0x02 }
        val secret = ByteArray(8) { 0x03 }
        val ad = ByteArray(12) { 0x04 }
        val tag = Argon2Kdf.deriveRaw(
            password, salt, Argon2Params(memoryKiB = 32, iterations = 3, parallelism = 4), 32, secret, ad,
        )
        assertEquals("0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659", tag.toHex())
    }

    @Test
    fun sameInputsGiveSameKey() {
        val salt = ByteArray(16) { it.toByte() }
        val a = Argon2Kdf.deriveKey("correct horse".toCharArray(), salt, FAST_PARAMS)
        val b = Argon2Kdf.deriveKey("correct horse".toCharArray(), salt, FAST_PARAMS)
        assertArrayEquals(a, b)
        assertEquals(32, a.size)
    }

    @Test
    fun differentSaltOrPasswordOrCostGivesDifferentKey() {
        val salt = ByteArray(16) { it.toByte() }
        val base = Argon2Kdf.deriveKey("pw-one".toCharArray(), salt, FAST_PARAMS)
        val otherSalt = Argon2Kdf.deriveKey("pw-one".toCharArray(), ByteArray(16) { 9 }, FAST_PARAMS)
        val otherPw = Argon2Kdf.deriveKey("pw-two".toCharArray(), salt, FAST_PARAMS)
        val otherCost = Argon2Kdf.deriveKey("pw-one".toCharArray(), salt, FAST_PARAMS.copy(iterations = 2))
        assertFalse(base.contentEquals(otherSalt))
        assertFalse(base.contentEquals(otherPw))
        assertFalse(base.contentEquals(otherCost))
    }

    @Test
    fun equivalentUnicodeSpellingsGiveTheSameKey() {
        val salt = ByteArray(16) { 7 }
        val composed = "caf\u00e9".toCharArray() // e with acute as one code point
        val decomposed = "cafe\u0301".toCharArray() // e followed by combining acute
        assertArrayEquals(
            Argon2Kdf.deriveKey(composed, salt, FAST_PARAMS),
            Argon2Kdf.deriveKey(decomposed, salt, FAST_PARAMS),
        )
    }

    @Test
    fun rejectsEmptyPasswordAndShortSalt() {
        assertThrows(IllegalArgumentException::class.java) {
            Argon2Kdf.deriveKey(CharArray(0), ByteArray(16), FAST_PARAMS)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Argon2Kdf.deriveKey("x".toCharArray(), ByteArray(8), FAST_PARAMS)
        }
    }

    @Test
    fun costParametersAreBounded() {
        assertThrows(IllegalArgumentException::class.java) { Argon2Params(Int.MAX_VALUE, 3, 1) }
        assertThrows(IllegalArgumentException::class.java) { Argon2Params(65_536, 1000, 1) }
        assertThrows(IllegalArgumentException::class.java) { Argon2Params(65_536, 3, 0) }
        assertThrows(IllegalArgumentException::class.java) { Argon2Params(4, 3, 1) }
    }
}
