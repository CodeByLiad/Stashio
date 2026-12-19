// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio

import com.aevonex.stashio.backup.MiniJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MiniJsonTest {
    @Test fun roundTripsNestedValues() {
        val v = mapOf(
            "a" to 1L, "b" to listOf("x", null, true, 2.5), "c" to mapOf("d" to "line1\nline2 \"quoted\" \\ tab\t é 😀 \u0001"),
            "empty" to emptyList<Any>(), "emptyMap" to emptyMap<String, Any>(), "neg" to -42L,
        )
        assertEquals(v, MiniJson.parse(MiniJson.write(v)))
    }

    @Test fun rejectsGarbage() {
        assertThrows(IllegalArgumentException::class.java) { MiniJson.parse("{\"a\":") }
        assertThrows(IllegalArgumentException::class.java) { MiniJson.parse("[1,2] x") }
    }

    @Test fun parsesUnicodeEscapes() {
        assertEquals("é", MiniJson.parse("\"\\u00e9\""))
    }
}
