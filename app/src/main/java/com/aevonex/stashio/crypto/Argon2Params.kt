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

        /** App unlock and per-note locks. Runs on every unlock, so it is kept to roughly a second on a phone. */
        val UNLOCK = Argon2Params(memoryKiB = 65_536, iterations = 3, parallelism = 1)

        /** Backups. Runs rarely and is the target of offline guessing if a Google account is stolen: costlier. */
        val BACKUP = Argon2Params(memoryKiB = 131_072, iterations = 4, parallelism = 1)
    }
}
