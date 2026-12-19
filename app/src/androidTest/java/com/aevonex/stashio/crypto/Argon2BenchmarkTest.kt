// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import android.util.Log
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Measures the real production cost settings on the device the tests run on. It asserts nothing about speed
 * (an emulator says little about a phone) but writes the timings to logcat under the tag StashioBench so they
 * can be read, and proves the production parameters run in this runtime's memory limit.
 */
class Argon2BenchmarkTest {
    private fun time(label: String, params: Argon2Params) {
        val salt = ByteArray(16) { it.toByte() }
        val runtime = Runtime.getRuntime()
        val t0 = System.nanoTime()
        val key = Argon2Kdf.deriveKey("benchmark password".toCharArray(), salt, params)
        val ms = (System.nanoTime() - t0) / 1_000_000
        Log.i("StashioBench", "$label ${params.memoryKiB / 1024} MiB x${params.iterations}: $ms ms (heap max ${runtime.maxMemory() / 1024 / 1024} MiB)")
        assertEquals(32, key.size)
    }

    @Test
    fun unlockCost() = time("UNLOCK", Argon2Params.UNLOCK)

    @Test
    fun backupCost() = time("BACKUP", Argon2Params.BACKUP)
}
