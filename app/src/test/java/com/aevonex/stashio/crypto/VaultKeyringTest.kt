// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.ByteBuffer

class VaultKeyringTest {
    private val pw = "a long passphrase for the vault".toCharArray()

    @Test
    fun createThenUnlockGivesTheSameDataKey() {
        val created = VaultKeyring.create(pw, FAST_PARAMS)
        assertEquals(PasswordKeyWrap.ENCODED_SIZE, created.header.size)
        assertArrayEquals(created.dataKey, VaultKeyring.unlock(created.header, pw))
    }

    @Test
    fun wrongPasswordIsRejected() {
        val created = VaultKeyring.create(pw, FAST_PARAMS)
        assertThrows(WrongPasswordException::class.java) { VaultKeyring.unlock(created.header, "wrong".toCharArray()) }
    }

    @Test
    fun twoVaultsNeverShareKeysOrSalts() {
        val a = VaultKeyring.create(pw, FAST_PARAMS)
        val b = VaultKeyring.create(pw, FAST_PARAMS)
        assertFalse(a.dataKey.contentEquals(b.dataKey))
        assertFalse(a.header.contentEquals(b.header))
    }

    @Test
    fun changePasswordKeepsDataKeyAndInvalidatesOldPassword() {
        val created = VaultKeyring.create(pw, FAST_PARAMS)
        val newPw = "a brand new passphrase".toCharArray()
        val newHeader = VaultKeyring.changePassword(created.header, pw, newPw, FAST_PARAMS)
        assertArrayEquals(created.dataKey, VaultKeyring.unlock(newHeader, newPw))
        assertThrows(WrongPasswordException::class.java) { VaultKeyring.unlock(newHeader, pw) }
        assertFalse(newHeader.contentEquals(created.header))
    }

    @Test
    fun changePasswordWithWrongOldPasswordFails() {
        val created = VaultKeyring.create(pw, FAST_PARAMS)
        assertThrows(WrongPasswordException::class.java) {
            VaultKeyring.changePassword(created.header, "nope".toCharArray(), "new".toCharArray(), FAST_PARAMS)
        }
    }

    @Test
    fun anyModifiedHeaderByteIsRejected() {
        val created = VaultKeyring.create(pw, FAST_PARAMS)
        for (i in created.header.indices) {
            val bad = created.header.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertThrows("flip at byte $i", CryptoException::class.java) { VaultKeyring.unlock(bad, pw) }
        }
    }

    @Test
    fun malformedHeadersAreRejectedBeforeAnyExpensiveWork() {
        val good = VaultKeyring.create(pw, FAST_PARAMS).header
        assertThrows(InvalidFormatException::class.java) { VaultKeyring.unlock(good.copyOf(50), pw) }
        assertThrows(InvalidFormatException::class.java) { VaultKeyring.unlock(good + ByteArray(1), pw) }
        // A header claiming 4 GiB of memory must be refused, not attempted.
        val huge = good.copyOf().also { ByteBuffer.wrap(it).putInt(5, Int.MAX_VALUE) }
        assertThrows(InvalidFormatException::class.java) { VaultKeyring.unlock(huge, pw) }
    }

    @Test
    fun headerFromAnotherFormatIsRejected() {
        val created = VaultKeyring.create(pw, FAST_PARAMS)
        assertThrows(InvalidFormatException::class.java) {
            PasswordKeyWrap.unwrap(created.header, pw, "XXXX".toByteArray())
        }
    }
}
