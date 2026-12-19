// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui

import com.aevonex.stashio.data.AttachmentEntity
import com.aevonex.stashio.data.ChecklistItemEntity
import com.aevonex.stashio.data.LabelEntity
import com.aevonex.stashio.data.NoteDetails
import com.aevonex.stashio.data.NoteEntity
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.ui.editor.NoteSnapshot
import com.aevonex.stashio.ui.home.toTile
import com.aevonex.stashio.ui.home.trashDaysLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTilesTest {
    private fun note(type: NoteType, title: String = "T", body: String = "", color: Int = 0, pinned: Boolean = false) =
        NoteEntity("n1", type, title, body, "", color, pinned, false, null, 1, 1)

    private fun details(
        n: NoteEntity, items: List<ChecklistItemEntity> = emptyList(),
        files: List<AttachmentEntity> = emptyList(), labels: List<LabelEntity> = emptyList(),
    ) = NoteDetails(n, items, files, labels)

    @Test fun textNoteShowsPlainTextNotMarkdown() {
        val t = details(note(NoteType.TEXT, body = "# Heading\n**bold** and *it*\n- one")).toTile()
        assertEquals("Heading\nbold and it\none", t.preview)
    }

    @Test fun blankTitleBecomesUntitled() = assertEquals("Untitled", details(note(NoteType.TEXT, title = "  ")).toTile().title)

    @Test fun secretNotesNeverExposeContent() {
        val n = note(NoteType.WALLET_PASSPHRASE, body = "abandon ability able").copy(fields = """{"words":"abandon ability able"}""")
        val t = details(n).toTile()
        assertEquals("", t.preview)
        assertTrue(t.isSecret)
    }

    @Test fun checklistFigureCountsDoneItems() {
        val items = listOf(ChecklistItemEntity(1, "n1", 0, "a", true), ChecklistItemEntity(2, "n1", 1, "b", false), ChecklistItemEntity(3, "n1", 2, "c", true))
        val t = details(note(NoteType.CHECKLIST), items = items).toTile()
        assertEquals("2/3", t.figure?.big)
        assertEquals(listOf("a", "b", "c"), t.checklist.map { it.text })
        assertEquals(listOf(true, false, true), t.checklist.map { it.done })
    }

    @Test fun attachmentsBecomeAFileCount() {
        fun file(i: Int) = AttachmentEntity("a$i", "n1", "f", "image/jpeg", 1, i, 1)
        assertEquals("file", details(note(NoteType.TEXT), files = listOf(file(0))).toTile().figure?.small)
        assertEquals("2", details(note(NoteType.TEXT), files = listOf(file(0), file(1))).toTile().figure?.big)
        assertNull(details(note(NoteType.TEXT)).toTile().figure)
    }

    @Test fun categoriesAreLabelNames() {
        val t = details(note(NoteType.TEXT), labels = listOf(LabelEntity("1", "Home"), LabelEntity("2", "Work"))).toTile()
        assertEquals(listOf("Home", "Work"), t.categories)
    }

    @Test fun colourAndPinCarryOver() {
        val t = details(note(NoteType.TEXT, color = 4, pinned = true)).toTile()
        assertEquals(4, t.color); assertTrue(t.pinned)
    }

    @Test fun trashCountdown() {
        val day = 24L * 60 * 60 * 1000
        assertEquals(30, trashDaysLeft(0, 0))
        assertEquals(30, trashDaysLeft(0, 1))          // part of a day counts as a day
        assertEquals(1, trashDaysLeft(0, 29 * day + 1))
        assertEquals(0, trashDaysLeft(0, NoteRepository.TRASH_RETENTION_MS))
        assertEquals(0, trashDaysLeft(0, 100 * day))
    }

    @Test fun snapshotBlankness() {
        assertTrue(NoteSnapshot("", "", 0, emptySet()).isBlank)
        assertFalse(NoteSnapshot("x", "", 0, emptySet()).isBlank)
        assertFalse(NoteSnapshot("", "hello", 0, emptySet()).isBlank)
    }
}
