// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.lock

/**
 * Rules for locking, unlocking and wrong guesses. Pure Kotlin so every rule is unit tested on the JVM.
 *
 * Honest limit: the delay and wipe counters live in app storage, so someone who copies the vault files off a
 * device and attacks them elsewhere is not slowed by them. What protects the data there is the password and
 * Argon2id. These rules stop a person holding the unlocked-looking phone from guessing quickly.
 */

/** How long the app may stay in the background before it locks. */
enum class AutoLockOption(val label: String, val millis: Long) {
    IMMEDIATELY("As soon as you leave", 0L),
    SECONDS_30("After 30 seconds", 30_000L),
    MINUTE_1("After 1 minute", 60_000L),
    MINUTES_5("After 5 minutes", 300_000L);

    companion object {
        val DEFAULT = MINUTE_1
        fun decode(name: String?) = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

object LockPolicy {
    /** Wrong guesses allowed before the first wait. */
    const val FREE_ATTEMPTS = 4

    /** Wait after the Nth wrong guess in a row (1-based). The first four are free. */
    fun delayMillis(failures: Int): Long = when {
        failures <= FREE_ATTEMPTS -> 0L
        failures == 5 -> 30_000L
        failures == 6 -> 60_000L
        failures == 7 -> 5 * 60_000L
        failures == 8 -> 15 * 60_000L
        else -> 60 * 60_000L
    }

    /** Choices for "erase everything after this many wrong guesses". 0 means never, the default. */
    val WIPE_CHOICES = listOf(0, 10, 15, 20)

    fun shouldWipe(failures: Int, wipeAfter: Int): Boolean = wipeAfter > 0 && failures >= wipeAfter

    fun formatWait(millis: Long): String {
        val s = (millis + 999) / 1000
        return when {
            s < 60 -> "$s seconds"
            s < 3600 -> "${(s + 59) / 60} minutes"
            else -> "${(s + 3599) / 3600} hour"
        }
    }
}

/** Where the counters are kept. Plain preferences in the app; a map in tests. */
interface LockStore {
    var failures: Int
    /** Wall-clock time before which no guess is accepted, 0 when none. */
    var lockedUntil: Long
    var wipeAfter: Int
    var autoLock: AutoLockOption
    /** Wall-clock time the master password was last typed correctly. */
    var lastPasswordAt: Long
}

sealed interface FailureResult {
    data class Wait(val millis: Long) : FailureResult
    data object Wipe : FailureResult
}

class AttemptTracker(private val store: LockStore, private val clock: () -> Long = System::currentTimeMillis) {
    val failures get() = store.failures

    /** Time left before a guess may be tried. A clock set far into the past cannot extend it past one full delay. */
    fun remainingMillis(): Long {
        val left = store.lockedUntil - clock()
        val cap = LockPolicy.delayMillis(store.failures)
        return left.coerceIn(0L, cap)
    }

    fun recordFailure(): FailureResult {
        store.failures += 1
        if (LockPolicy.shouldWipe(store.failures, store.wipeAfter)) return FailureResult.Wipe
        val wait = LockPolicy.delayMillis(store.failures)
        store.lockedUntil = if (wait > 0) clock() + wait else 0L
        return FailureResult.Wait(wait)
    }

    fun recordSuccess() {
        store.failures = 0
        store.lockedUntil = 0L
    }

    fun reset() = recordSuccess()
}

enum class PasswordProblem(val message: String) {
    TOO_SHORT("Use at least ${PasswordRules.MIN_LENGTH} characters. A few unrelated words in a row work well."),
    ONE_CHARACTER("That is one character repeated. Pick something harder to guess."),
    MISMATCH("The two passwords are different."),
}

object PasswordRules {
    const val MIN_LENGTH = 10

    /** Null when the password is acceptable for a new vault. */
    fun check(password: CharArray, confirm: CharArray): PasswordProblem? = when {
        password.size < MIN_LENGTH -> PasswordProblem.TOO_SHORT
        password.all { it == password[0] } -> PasswordProblem.ONE_CHARACTER
        !password.contentEquals(confirm) -> PasswordProblem.MISMATCH
        else -> null
    }
}

/** Decides if coming back to the app needs the password again. [leftAt] and [now] are monotonic times. */
object AutoLock {
    /**
     * When the app itself opened a system screen (file picker, camera permission, browser sign-in) the trip gets at
     * least [EXTERNAL_GRACE_MS] before the vault locks, so "lock as soon as you leave" does not wipe out a backup
     * or an attachment the user is in the middle of choosing. Leaving by any other route locks as the option says.
     */
    fun mustLock(option: AutoLockOption, leftAt: Long?, now: Long, external: Boolean = false): Boolean {
        if (leftAt == null) return false
        val limit = if (external) maxOf(option.millis, EXTERNAL_GRACE_MS) else option.millis
        return now - leftAt >= limit
    }

    const val EXTERNAL_GRACE_MS = 5 * 60_000L
}
