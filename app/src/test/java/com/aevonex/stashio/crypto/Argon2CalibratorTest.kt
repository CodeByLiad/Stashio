// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Argon2CalibratorTest {
    /** A pretend phone where one pass over 1 MiB costs [msPerMiBPass] ms, exactly linear. */
    private fun phone(msPerMiBPass: Double): (Argon2Params) -> Long = { p ->
        (p.memoryKiB / 1024.0 * p.iterations * msPerMiBPass).toLong()
    }

    @Test
    fun aFastPhoneGetsMoreMemoryUpToTheCeiling() {
        // 1 ms per MiB-pass: 3 passes would take only ~196 ms at the 64 MiB ceiling.
        val p = Argon2Calibrator.calibrate(Argon2Calibrator.UNLOCK, phone(1.0))
        assertEquals(Argon2Calibrator.UNLOCK.maxMemoryKiB, p.memoryKiB)
    }

    @Test
    fun aMidRangePhoneLandsNearTheTargetTime() {
        // 20 ms per MiB-pass -> 1000 ms / (3 passes * 20) = ~16 MiB, below the floor, so the floor applies.
        // 10 ms per MiB-pass -> ~33 MiB.
        val p = Argon2Calibrator.calibrate(Argon2Calibrator.UNLOCK, phone(10.0))
        val predicted = p.memoryKiB / 1024.0 * p.iterations * 10.0
        assertTrue("predicted $predicted ms", predicted in 900.0..1000.0)
    }

    @Test
    fun aVerySlowPhoneNeverDropsBelowTheFloor() {
        val p = Argon2Calibrator.calibrate(Argon2Calibrator.UNLOCK, phone(500.0))
        assertEquals(Argon2Calibrator.UNLOCK.minMemoryKiB, p.memoryKiB)
        assertEquals(3, p.iterations)
    }

    @Test
    fun backupHasItsOwnHigherFloorAndCeiling() {
        val slow = Argon2Calibrator.calibrate(Argon2Calibrator.BACKUP, phone(500.0))
        val fast = Argon2Calibrator.calibrate(Argon2Calibrator.BACKUP, phone(0.5))
        assertEquals(65_536, slow.memoryKiB)
        assertEquals(131_072, fast.memoryKiB)
        assertEquals(4, slow.iterations)
    }

    @Test
    fun resultIsAlwaysAWholeNumberOfMebibytesAndInRange() {
        for (ms in listOf(0.2, 1.0, 3.3, 7.7, 12.0, 40.0, 250.0)) {
            for (t in listOf(Argon2Calibrator.UNLOCK, Argon2Calibrator.BACKUP)) {
                val p = Argon2Calibrator.calibrate(t, phone(ms))
                assertTrue(p.memoryKiB in t.minMemoryKiB..t.maxMemoryKiB)
                assertEquals(0, p.memoryKiB % 1024)
                assertEquals(1, p.parallelism)
            }
        }
    }

    @Test
    fun aZeroMillisecondMeasurementDoesNotBreakIt() {
        val p = Argon2Calibrator.calibrate(Argon2Calibrator.UNLOCK) { 0L }
        assertEquals(Argon2Calibrator.UNLOCK.maxMemoryKiB, p.memoryKiB)
    }

    @Test
    fun theTrialRunIsWarmedUpBeforeItIsMeasured() {
        var calls = 0
        Argon2Calibrator.calibrate(Argon2Calibrator.UNLOCK) { calls++; 10L }
        assertEquals(2, calls)
    }

    @Test
    fun defaultsAreNeverBelowTheOwaspMinimum() {
        for (p in listOf(Argon2Params.UNLOCK, Argon2Params.BACKUP)) {
            assertTrue(p.memoryKiB >= 19_456)
            assertTrue(p.iterations >= 2)
        }
        assertTrue(Argon2Calibrator.UNLOCK.minMemoryKiB >= 19_456)
        assertTrue(Argon2Calibrator.BACKUP.minMemoryKiB >= 19_456)
    }

    @Test
    fun realCalibrationRunsAndStaysInRange() {
        val p = Argon2Calibrator.forUnlock()
        assertTrue(p.memoryKiB in Argon2Calibrator.UNLOCK.minMemoryKiB..Argon2Calibrator.UNLOCK.maxMemoryKiB)
    }
}
