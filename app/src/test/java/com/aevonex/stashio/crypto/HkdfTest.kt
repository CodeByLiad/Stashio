// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HkdfTest {

    /** RFC 5869 appendix A.1 (basic test case with SHA-256). */
    @Test
    fun rfc5869TestCase1() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = hex("000102030405060708090a0b0c")
        val info = hex("f0f1f2f3f4f5f6f7f8f9")
        val prk = Hkdf.extract(salt, ikm)
        assertEquals("077709362c2e32df0ddc3f0dc47bba6390b6c73bb50f9c3122ec844ad7c2b3e5", prk.toHex())
        val okm = Hkdf.expand(prk, info, 42)
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            okm.toHex(),
        )
    }

    /** RFC 5869 appendix A.3: empty salt and empty info. */
    @Test
    fun rfc5869TestCase3EmptySaltAndInfo() {
        val ikm = ByteArray(22) { 0x0b }
        val okm = Hkdf.derive(ikm, null, ByteArray(0), 42)
        assertEquals(
            "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8",
            okm.toHex(),
        )
    }

    @Test
    fun differentPurposesGiveIndependentKeys() {
        val dataKey = ByteArray(32) { 5 }
        val db = VaultKeyring.subKey(dataKey, KeyPurpose.DATABASE)
        val files = VaultKeyring.subKey(dataKey, KeyPurpose.ATTACHMENTS)
        assertFalse(db.contentEquals(files))
        assertFalse(db.contentEquals(dataKey))
        assertEquals(db.toHex(), VaultKeyring.subKey(dataKey, KeyPurpose.DATABASE).toHex())
    }
}
