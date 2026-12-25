// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.richtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {
    /** Type [text] one character at a time, the way a keyboard does, and return the final text. */
    private fun EditHistory<String>.type(from: String, text: String): String {
        var now = from
        for (c in text) {
            val next = now + c
            record(now, EditHistory.kindOf(now, next, next.length))
            now = next
        }
        return now
    }

    @Test fun undoStepsBackAWordAtATimeAndRedoReturns() {
        val h = EditHistory<String>()
        val text = h.type("", "one two")
        val a = h.undo(text)!!
        assertEquals("one ", a)
        val b = h.undo(a)!!
        assertEquals("one", b)
        assertEquals("", h.undo(b))
        assertFalse(h.canUndo)
        assertEquals("one", h.redo(""))
    }

    @Test fun aNewEditDropsRedo() {
        val h = EditHistory<String>()
        val text = h.type("", "ab")
        val back = h.undo(text)!!
        assertTrue(h.canRedo)
        h.type(back, "c")
        assertFalse(h.canRedo)
        assertNull(h.redo("c"))
    }

    @Test fun breakingARunSplitsIt() {
        val h = EditHistory<String>()
        val first = h.type("", "ab")
        h.breakRun()
        val text = h.type(first, "cd")
        assertEquals("ab", h.undo(text))
    }

    @Test fun historyIsCapped() {
        val h = EditHistory<Int>(limit = 3)
        for (i in 0 until 10) h.record(i)
        var now = 10
        var steps = 0
        while (h.canUndo) { now = h.undo(now)!!; steps++ }
        assertEquals(3, steps)
        assertEquals(7, now)
    }
}
