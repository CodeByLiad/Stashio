// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

/**
 * Argon2id cost parameters. They are stored in every encrypted header so they can be raised later without
 * breaking old data.
 *
 * The upper limits exist because these values are read from files that may be attacker-supplied (a stolen
 * backup could claim 64 GiB of memory to crash the app). Anything above the limits is rejected before any work.
 */
data class Argon2Params(val memoryKiB: Int, val iterations: Int, val parallelism: Int) {
    init {
        require(parallelism in 1..MAX_PARALLELISM) { "parallelism out of range" }
        require(iterations in 1..MAX_ITERATIONS) { "iterations out of range" }
        require(memoryKiB in (8 * parallelism)..MAX_MEMORY_KIB) { "memory out of range" }
    }

    companion object {
        const val MAX_MEMORY_KIB = 262_144 // 256 MiB
        const val MAX_ITERATIONS = 16
        const val MAX_PARALLELISM = 4

        /**
         * Safe defaults used only when no calibration was done. Real use goes through [Argon2Calibrator], which
         * tunes the cost to the phone. Both defaults sit at or above the OWASP minimum (19 MiB, 2 passes).
         */
        val UNLOCK = Argon2Params(memoryKiB = 32_768, iterations = 3, parallelism = 1)

        val BACKUP = Argon2Params(memoryKiB = 65_536, iterations = 4, parallelism = 1)
    }
}
