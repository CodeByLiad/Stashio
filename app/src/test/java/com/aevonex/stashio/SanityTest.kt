// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio

import org.junit.Assert.assertEquals
import org.junit.Test

class SanityTest {
    @Test
    fun packageIdIsPermanent() {
        // The package ID cannot change after the first publish. This guards against accidental edits in Gradle.
        assertEquals("com.aevonex.stashio", BuildConfig.APPLICATION_ID)
    }
}
