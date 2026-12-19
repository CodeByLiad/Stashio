// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import java.security.SecureRandom

/**
 * Picks Argon2id cost for THIS phone. A flagship and an old budget phone differ many times over in speed, so
 * one fixed setting is either too slow on the weak phone or too weak on the strong one.
 *
 * It times a small trial run, assumes cost grows linearly with memory x passes, and chooses the largest memory
 * (within a safe range) that lands near the target time. The chosen values are stored in the header of whatever
 * they protect, so any phone can later open it, only more slowly if it is weaker.
 *
 * The range has a hard floor. Even on a very slow phone the cost never drops below it, because a vault that
 * unlocks quickly but guesses quickly is worse than one that is a little slow.
 */
object Argon2Calibrator {
    /** [iterations] is fixed; only memory is tuned. Memory is kept within [minMemoryKiB]..[maxMemoryKiB]. */
    class Target(val millis: Long, val iterations: Int, val minMemoryKiB: Int, val maxMemoryKiB: Int) {
        init {
            require(minMemoryKiB <= maxMemoryKiB) { "empty memory range" }
        }
    }

    /** App unlock happens often, so aim for about a second. Floor is the OWASP minimum memory, 3 passes. */
    val UNLOCK = Target(millis = 1_000, iterations = 3, minMemoryKiB = 19_456, maxMemoryKiB = 65_536)

    /** Backups are rare and are what an attacker guesses offline if a Google account is stolen: spend more. */
    val BACKUP = Target(millis = 6_000, iterations = 4, minMemoryKiB = 65_536, maxMemoryKiB = 131_072)

    private const val PROBE_MEMORY_KIB = 16_384
    private const val MEMORY_STEP_KIB = 1_024

    fun forUnlock(): Argon2Params = calibrate(UNLOCK)

    fun forBackup(): Argon2Params = calibrate(BACKUP)

    /** [measure] returns how many milliseconds a run with the given cost took. Replaceable for tests. */
    fun calibrate(target: Target, measure: (Argon2Params) -> Long = ::timeOneRun): Argon2Params {
        val probe = Argon2Params(PROBE_MEMORY_KIB, iterations = 1, parallelism = 1)
        measure(probe) // warm-up: the first run pays for class loading and JIT, which would overstate the cost
        val millis = measure(probe).coerceAtLeast(1)
        val msPerKiBPass = millis.toDouble() / PROBE_MEMORY_KIB

        val ideal = target.millis / (msPerKiBPass * target.iterations)
        val stepped = (ideal.coerceAtMost(Int.MAX_VALUE.toDouble()).toInt() / MEMORY_STEP_KIB) * MEMORY_STEP_KIB
        val memory = stepped.coerceIn(target.minMemoryKiB, target.maxMemoryKiB)
        return Argon2Params(memory, target.iterations, parallelism = 1)
    }

    private fun timeOneRun(params: Argon2Params): Long {
        val salt = ByteArray(Argon2Kdf.MIN_SALT_SIZE).also(SecureRandom()::nextBytes)
        val start = System.nanoTime()
        Argon2Kdf.deriveKey("calibration".toCharArray(), salt, params).wipe()
        return (System.nanoTime() - start) / 1_000_000
    }
}
