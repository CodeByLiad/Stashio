// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NoteLockTest {
    private val fast = Argon2Params(memoryKiB = 64, iterations = 1, parallelism = 1)

    @Test fun roundTrip() {
        val k = NoteLock.newKey("pw one".toCharArray(), fast)
        val stored = NoteLock.seal(k, "secret text ✓")
        assertTrue(NoteLock.isSealed(stored))
        assertFalse(stored.contains("secret"))
        val again = NoteLock.keyFor("pw one".toCharArray(), stored, fast)!!
        assertEquals("secret text ✓", NoteLock.open(again, stored))
    }

    @Test fun wrongPasswordFails() {
        val stored = NoteLock.seal(NoteLock.newKey("right".toCharArray(), fast), "x")
        val bad = NoteLock.keyFor("wrong".toCharArray(), stored, fast)!!
        try { NoteLock.open(bad, stored); fail() } catch (_: AuthenticationException) {}
    }

    @Test fun sameKeyResealsWithFreshNonce() {
        val k = NoteLock.newKey("p".toCharArray(), fast)
        assertTrue(NoteLock.seal(k, "a") != NoteLock.seal(k, "a"))
    }

    @Test fun garbageIsRejected() {
        assertNull(NoteLock.keyFor("p".toCharArray(), "", fast))
        assertNull(NoteLock.keyFor("p".toCharArray(), "L1.zzz", fast))
    }
}
