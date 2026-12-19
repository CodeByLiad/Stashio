// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class BackupCryptoTest {
    private val pw = "backup passphrase, different from the master one".toCharArray()
    private val chunk = 32

    private fun encrypt(plain: ByteArray, password: CharArray = pw): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCrypto.encrypt(ByteArrayInputStream(plain), out, password, FAST_PARAMS, chunkSize = chunk)
        return out.toByteArray()
    }

    private fun decrypt(file: ByteArray, password: CharArray = pw): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCrypto.decrypt(ByteArrayInputStream(file), out, password, chunk)
        return out.toByteArray()
    }

    @Test
    fun roundTrip() {
        for (size in listOf(0, 1, chunk, chunk + 1, 10 * chunk + 7)) {
            val plain = randomBytes(size)
            assertArrayEquals("size $size", plain, decrypt(encrypt(plain)))
        }
    }

    @Test
    fun fileStartsWithMagicAndVersion() {
        val file = encrypt(randomBytes(10))
        assertEquals("STBK", String(file, 0, 4, Charsets.US_ASCII))
        assertEquals(BackupCrypto.VERSION, file[4])
    }

    @Test
    fun wrongPasswordFailsAndWritesNothing() {
        val file = encrypt(randomBytes(200))
        val out = ByteArrayOutputStream()
        assertThrows(AuthenticationException::class.java) {
            BackupCrypto.decrypt(ByteArrayInputStream(file), out, "wrong password".toCharArray(), chunk)
        }
        assertEquals(0, out.size())
    }

    @Test
    fun theMasterPasswordStyleReuseStillGivesDifferentKeysPerBackup() {
        val plain = randomBytes(50)
        assertEquals(false, encrypt(plain).contentEquals(encrypt(plain)))
    }

    @Test
    fun anyModifiedByteIsRejected() {
        val file = encrypt(randomBytes(3 * chunk + 4))
        for (i in file.indices) {
            val bad = file.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertThrows("flip at byte $i", CryptoException::class.java) { decrypt(bad) }
        }
    }

    @Test
    fun truncationIsRejected() {
        val file = encrypt(randomBytes(3 * chunk))
        assertThrows(AuthenticationException::class.java) { decrypt(file.copyOf(file.size - (chunk + Aead.TAG_SIZE))) }
        assertThrows(InvalidFormatException::class.java) { decrypt(file.copyOf(BackupCrypto.HEADER_SIZE - 1)) }
    }

    @Test
    fun notABackupIsRejected() {
        assertThrows(InvalidFormatException::class.java) { decrypt(ByteArray(100) { 1 }) }
    }

    @Test
    fun hostileCostParametersAreRefusedWithoutAllocatingMemory() {
        val file = encrypt(randomBytes(10))
        val hostile = file.copyOf().also { ByteBuffer.wrap(it).putInt(5, Int.MAX_VALUE) }
        assertThrows(InvalidFormatException::class.java) { decrypt(hostile) }
    }

    @Test
    fun verifyAcceptsGoodFilesAndRejectsBadOnes() {
        val file = encrypt(randomBytes(500))
        BackupCrypto.verify(ByteArrayInputStream(file), pw, chunk)
        assertThrows(AuthenticationException::class.java) {
            BackupCrypto.verify(ByteArrayInputStream(file), "nope".toCharArray(), chunk)
        }
        val bad = file.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertThrows(AuthenticationException::class.java) { BackupCrypto.verify(ByteArrayInputStream(bad), pw, chunk) }
    }
}
