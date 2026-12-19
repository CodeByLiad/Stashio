// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordStrengthTest {
    private fun r(s: String) = PasswordStrength.rate(s.toCharArray())

    @Test fun emptyAndTrivialAreVeryWeak() {
        assertEquals(Strength.VERY_WEAK, r(""))
        assertEquals(Strength.VERY_WEAK, r("aaaaaaaaaa"))
        assertEquals(Strength.VERY_WEAK, r("password123"))
        assertEquals(Strength.VERY_WEAK, r("qwertyuiop"))
    }

    @Test fun fewUnrelatedWordsAreStrong() {
        assertTrue(r("correct horse battery staple").bars >= 3)
    }

    @Test fun mixedLongPasswordIsExcellent() {
        assertEquals(Strength.EXCELLENT, r("Tr0ub4dor&3-plum-Lantern-77"))
    }

    @Test fun lengthBeatsComplexity() {
        assertTrue(PasswordStrength.bits("this is a long boring sentence".toCharArray()) > PasswordStrength.bits("Xk9#mQ2$".toCharArray()))
    }
}
