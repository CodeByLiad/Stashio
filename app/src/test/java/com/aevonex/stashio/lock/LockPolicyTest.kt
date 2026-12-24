// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockPolicyTest {
    private class FakeStore : LockStore {
        override var failures = 0
        override var lockedUntil = 0L
        override var wipeAfter = 0
        override var autoLock = AutoLockOption.DEFAULT
        override var lastPasswordAt = 0L
    }

    private var now = 1_000_000L
    private val store = FakeStore()
    private val tracker = AttemptTracker(store) { now }

    @Test fun firstFourWrongGuessesAreFree() {
        repeat(4) { assertEquals(FailureResult.Wait(0), tracker.recordFailure()) }
        assertEquals(0L, tracker.remainingMillis())
    }

    @Test fun delaysEscalate() {
        repeat(4) { tracker.recordFailure() }
        val waits = (5..9).map { (tracker.recordFailure() as FailureResult.Wait).millis }
        assertEquals(listOf(30_000L, 60_000L, 300_000L, 900_000L, 3_600_000L), waits)
        assertEquals(3_600_000L, LockPolicy.delayMillis(50))
    }

    @Test fun waitCountsDownAndEnds() {
        repeat(5) { tracker.recordFailure() }
        assertEquals(30_000L, tracker.remainingMillis())
        now += 10_000
        assertEquals(20_000L, tracker.remainingMillis())
        now += 25_000
        assertEquals(0L, tracker.remainingMillis())
    }

    @Test fun clockMovedBackCannotStretchTheWait() {
        repeat(5) { tracker.recordFailure() }
        now -= 10 * 3_600_000L
        assertEquals(30_000L, tracker.remainingMillis())
    }

    @Test fun successClearsEverything() {
        repeat(6) { tracker.recordFailure() }
        tracker.recordSuccess()
        assertEquals(0, tracker.failures)
        assertEquals(0L, tracker.remainingMillis())
        assertEquals(FailureResult.Wait(0), tracker.recordFailure())
    }

    @Test fun wipeIsOffByDefaultAndTriggersAtTheChosenCount() {
        repeat(30) { assertTrue(tracker.recordFailure() is FailureResult.Wait) }
        tracker.reset()
        store.wipeAfter = 10
        repeat(9) { assertTrue(tracker.recordFailure() is FailureResult.Wait) }
        assertEquals(FailureResult.Wipe, tracker.recordFailure())
    }

    @Test fun passwordRules() {
        fun c(s: String) = s.toCharArray()
        assertEquals(PasswordProblem.TOO_SHORT, PasswordRules.check(c("short"), c("short")))
        assertEquals(PasswordProblem.ONE_CHARACTER, PasswordRules.check(c("aaaaaaaaaaaa"), c("aaaaaaaaaaaa")))
        assertEquals(PasswordProblem.MISMATCH, PasswordRules.check(c("correct horse battery"), c("correct horse batter")))
        assertNull(PasswordRules.check(c("correct horse battery"), c("correct horse battery")))
        assertNull(PasswordRules.check(c("0123456789"), c("0123456789")))
    }

    @Test fun autoLockDecisions() {
        assertTrue(!AutoLock.mustLock(AutoLockOption.MINUTE_1, null, 99_999))
        assertTrue(!AutoLock.mustLock(AutoLockOption.MINUTE_1, 0, 59_999))
        assertTrue(AutoLock.mustLock(AutoLockOption.MINUTE_1, 0, 60_000))
        assertTrue(AutoLock.mustLock(AutoLockOption.IMMEDIATELY, 5, 5))
        // A trip the app started itself (file picker) is given five minutes even with "as soon as you leave".
        assertTrue(!AutoLock.mustLock(AutoLockOption.IMMEDIATELY, 0, 60_000, external = true))
        assertTrue(AutoLock.mustLock(AutoLockOption.IMMEDIATELY, 0, AutoLock.EXTERNAL_GRACE_MS, external = true))
        assertTrue(!AutoLock.mustLock(AutoLockOption.MINUTE_1, 0, 120_000, external = true))
    }

    @Test fun autoLockDecodeFallsBack() {
        assertEquals(AutoLockOption.DEFAULT, AutoLockOption.decode("NOPE"))
        assertEquals(AutoLockOption.MINUTES_5, AutoLockOption.decode("MINUTES_5"))
    }

    @Test fun waitText() {
        assertEquals("30 seconds", LockPolicy.formatWait(30_000))
        assertEquals("2 minutes", LockPolicy.formatWait(61_000))
        assertEquals("15 minutes", LockPolicy.formatWait(900_000))
        assertEquals("1 hour", LockPolicy.formatWait(3_600_000))
    }
}

class BiometricPolicyTest {
    private val day = 24L * 3_600_000L

    @Test fun neverTypedMeansPasswordNeeded() {
        assertEquals(false, BiometricPolicy.allowed(0L, 5 * day))
    }

    @Test fun allowedUntilTheLimit() {
        val t = 100 * day
        assertEquals(true, BiometricPolicy.allowed(t, t))
        assertEquals(true, BiometricPolicy.allowed(t, t + 7 * day))
        assertEquals(false, BiometricPolicy.allowed(t, t + 7 * day + 1))
    }

    @Test fun clockMovedBackMeansPasswordNeeded() {
        assertEquals(false, BiometricPolicy.allowed(100 * day, 99 * day))
    }
}
