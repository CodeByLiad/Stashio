// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import android.util.Log
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Calibrates for the device the tests run on, then times a real run at the chosen cost and writes it to logcat
 * under the tag StashioBench. It asserts nothing about speed (an emulator says little about a phone), but it
 * shows how close the calibrated run lands to its target, and proves the cost fits this runtime's memory.
 * Run it on a real phone to see that phone's numbers:  adb logcat -d -s StashioBench
 */
class Argon2BenchmarkTest {
    private fun run(label: String, target: Argon2Calibrator.Target) {
        val c0 = System.nanoTime()
        val params = Argon2Calibrator.calibrate(target)
        val calibrationMs = (System.nanoTime() - c0) / 1_000_000

        val salt = ByteArray(16) { it.toByte() }
        val t0 = System.nanoTime()
        val key = Argon2Kdf.deriveKey("benchmark password".toCharArray(), salt, params)
        val ms = (System.nanoTime() - t0) / 1_000_000
        Log.i(
            "StashioBench",
            "$label target ${target.millis} ms -> chose ${params.memoryKiB / 1024} MiB x${params.iterations}; " +
                "real run $ms ms (calibration took $calibrationMs ms, heap max ${Runtime.getRuntime().maxMemory() / 1024 / 1024} MiB)",
        )
        assertEquals(32, key.size)
    }

    @Test
    fun unlock() = run("UNLOCK", Argon2Calibrator.UNLOCK)

    @Test
    fun backup() = run("BACKUP", Argon2Calibrator.BACKUP)
}
