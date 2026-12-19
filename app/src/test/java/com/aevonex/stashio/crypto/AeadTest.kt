// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class AeadTest {

    /** GCM specification test case 14: AES-256, zero key, zero nonce, one zero block. */
    @Test
    fun gcmSpecTestCase14() {
        val key = ByteArray(32)
        val nonce = ByteArray(12)
        val plain = ByteArray(16)
        val out = Aead.sealWithNonce(key, nonce, ByteArray(0), plain, 0, plain.size)
        assertEquals("cea7403d4d606b6e074ec5d3baf39d18" + "d0d1c8a799996bf0265b98b5d48ab919", out.toHex())
    }

    @Test
    fun roundTrip() {
        val key = randomBytes(32)
        val msg = "seed phrase goes here".toByteArray()
        val sealed = Aead.seal(key, msg, "ctx".toByteArray())
        assertEquals(12 + msg.size + 16, sealed.size)
        assertArrayEquals(msg, Aead.open(key, sealed, "ctx".toByteArray()))
    }

    @Test
    fun emptyMessageRoundTrips() {
        val key = randomBytes(32)
        assertArrayEquals(ByteArray(0), Aead.open(key, Aead.seal(key, ByteArray(0))))
    }

    @Test
    fun noncesAreFreshEachCall() {
        val key = randomBytes(32)
        val a = Aead.seal(key, ByteArray(4))
        val b = Aead.seal(key, ByteArray(4))
        assertFalse(a.copyOfRange(0, 12).contentEquals(b.copyOfRange(0, 12)))
    }

    @Test
    fun anyModificationIsRejected() {
        val key = randomBytes(32)
        val aad = "aad".toByteArray()
        val sealed = Aead.seal(key, ByteArray(40) { it.toByte() }, aad)
        for (i in sealed.indices) {
            val bad = sealed.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertThrows("flip at byte $i", AuthenticationException::class.java) { Aead.open(key, bad, aad) }
        }
    }

    @Test
    fun wrongKeyWrongAadAndTruncationAreRejected() {
        val key = randomBytes(32)
        val sealed = Aead.seal(key, ByteArray(10), "a".toByteArray())
        assertThrows(AuthenticationException::class.java) { Aead.open(randomBytes(32), sealed, "a".toByteArray()) }
        assertThrows(AuthenticationException::class.java) { Aead.open(key, sealed, "b".toByteArray()) }
        assertThrows(AuthenticationException::class.java) { Aead.open(key, sealed.copyOf(sealed.size - 1), "a".toByteArray()) }
        assertThrows(AuthenticationException::class.java) { Aead.open(key, ByteArray(5), ByteArray(0)) }
    }
}
