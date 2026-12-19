// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aevonex.stashio.lock.KeystoreKeyWrap
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real Android Keystore, with the fingerprint requirement off (a test cannot touch a sensor). */
@RunWith(AndroidJUnit4::class)
class KeystoreKeyWrapTest {
    private val wrap = KeystoreKeyWrap("stashio.test.wrap", requireAuth = false)

    @After fun cleanUp() = wrap.delete()

    private val secret = ByteArray(32) { it.toByte() }

    @Test fun sealAndOpenRoundTrip() {
        wrap.createKey()
        val blob = KeystoreKeyWrap.seal(wrap.encryptCipher(), secret)
        assertFalse("ciphertext must not contain the key", blob.toList().windowed(32).any { it == secret.toList() })
        assertArrayEquals(secret, KeystoreKeyWrap.open(wrap.decryptCipher(blob), blob))
    }

    @Test fun eachSealUsesAFreshIv() {
        wrap.createKey()
        val a = KeystoreKeyWrap.seal(wrap.encryptCipher(), secret)
        val b = KeystoreKeyWrap.seal(wrap.encryptCipher(), secret)
        assertNotEquals(a.toList(), b.toList())
    }

    @Test fun changedBlobIsRejected() {
        wrap.createKey()
        val blob = KeystoreKeyWrap.seal(wrap.encryptCipher(), secret)
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 1).toByte()
        try {
            KeystoreKeyWrap.open(wrap.decryptCipher(blob), blob)
            fail("tampered blob must not open")
        } catch (_: Exception) {
        }
    }

    @Test fun deletedKeyCannotOpenAnything() {
        wrap.createKey()
        val blob = KeystoreKeyWrap.seal(wrap.encryptCipher(), secret)
        wrap.delete()
        assertFalse(wrap.hasKey())
        try {
            wrap.decryptCipher(blob)
            fail("no key, no cipher")
        } catch (_: Exception) {
        }
    }

    @Test fun newKeyCannotOpenOldBlob() {
        wrap.createKey()
        val blob = KeystoreKeyWrap.seal(wrap.encryptCipher(), secret)
        wrap.createKey()
        assertTrue(wrap.hasKey())
        try {
            KeystoreKeyWrap.open(wrap.decryptCipher(blob), blob)
            fail("a replaced key must not open the old blob")
        } catch (_: Exception) {
        }
    }

    @Test fun malformedBlobIsRejected() {
        wrap.createKey()
        for (bad in listOf(byteArrayOf(), byteArrayOf(1), byteArrayOf(9, 12, 0, 0, 0), ByteArray(40))) {
            try {
                wrap.decryptCipher(bad)
                fail("malformed blob accepted")
            } catch (_: IllegalArgumentException) {
            }
        }
    }
}
