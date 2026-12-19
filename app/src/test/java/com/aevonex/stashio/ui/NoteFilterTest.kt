// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui

import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.ui.components.NoteTileModel
import com.aevonex.stashio.ui.home.NoteFilter
import com.aevonex.stashio.ui.home.SampleNotes
import com.aevonex.stashio.ui.home.categoryNameError
import com.aevonex.stashio.ui.home.matches
import com.aevonex.stashio.ui.home.matchesQuery
import com.aevonex.stashio.ui.home.visibleNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteFilterTest {
    private val notes = SampleNotes.notes
    private fun ids(f: NoteFilter, q: String = "") = visibleNotes(notes, f, q).map { it.id }

    @Test fun allShowsEveryNoteWithPinnedFirst() {
        val all = ids(NoteFilter.All)
        assertEquals(notes.size, all.size)
        assertEquals("s1", all.first())
    }

    @Test fun walletsCodesAndLockedFilterByKind() {
        assertEquals(listOf("s1"), ids(NoteFilter.Wallets))
        assertEquals(listOf("s3"), ids(NoteFilter.Codes))
        assertEquals(listOf("s6"), ids(NoteFilter.Locked))
    }

    @Test fun userCategoryMatchesIgnoringCase() {
        assertEquals(listOf("s2", "s5"), ids(NoteFilter.Category("home")))
        assertEquals(listOf("s7"), ids(NoteFilter.Category("Travel")))
        assertTrue(ids(NoteFilter.Category("Nothing")).isEmpty())
    }

    @Test fun searchMatchesTitleAndPreviewButNeverSecretContent() {
        assertEquals(listOf("s4"), ids(NoteFilter.All, "passport"))
        assertEquals(listOf("s5"), ids(NoteFilter.All, "ignite"))
        val secret = notes.first { it.type == NoteType.WALLET_PASSPHRASE }.copy(preview = "abandon ability able")
        assertFalse(matchesQuery(secret, "abandon"))
        assertTrue(matchesQuery(secret, "ledger"))
    }

    @Test fun searchCombinesWithFilter() {
        assertEquals(listOf("s5"), ids(NoteFilter.Category("Home"), "boiler"))
        assertTrue(ids(NoteFilter.Wallets, "boiler").isEmpty())
    }

    @Test fun blankQueryMatchesEverything() {
        assertTrue(matchesQuery(notes[0], "   "))
    }

    @Test fun categoryNamesAreValidated() {
        val existing = listOf("Home", "Travel")
        assertNull(categoryNameError("Work", existing))
        assertNotNull(categoryNameError("  ", existing))
        assertNotNull(categoryNameError("home", existing))
        assertNotNull(categoryNameError("All", existing)) // built-in name
        assertNotNull(categoryNameError("x".repeat(25), existing))
        // Renaming a category to a different case of itself is fine.
        assertNull(categoryNameError("HOME", existing, ignore = "Home"))
    }

    @Test fun everyBuiltInFilterHasADistinctLabel() {
        assertEquals(4, NoteFilter.builtIn.map { it.label }.toSet().size)
        val m: NoteTileModel = notes[0]
        assertTrue(NoteFilter.All.matches(m))
    }
}
