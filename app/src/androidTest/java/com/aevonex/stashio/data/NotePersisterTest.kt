// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import com.aevonex.stashio.ui.editor.NotePersister
import com.aevonex.stashio.ui.editor.NoteSnapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NotePersisterTest : VaultTestBase() {
    private fun snap(title: String = "", md: String = "", color: Int = 0, labels: Set<String> = emptySet()) = NoteSnapshot(title, md, color, labels)

    @Test
    fun blankNewNoteIsNotStored() = runBlocking {
        val repo = newVault().notes
        val p = NotePersister(repo, null)
        p.save(snap())
        p.save(snap(color = 3))
        assertNull(p.noteId)
        assertEquals(0, repo.active.first().size)
    }

    @Test
    fun newNoteIsCreatedOnFirstContentThenUpdatedInPlace() = runBlocking {
        val repo = newVault().notes
        val p = NotePersister(repo, null)
        p.save(snap(md = "h"))
        val id = p.noteId
        assertNotNull(id)
        p.save(snap(title = "Trip", md = "hello **world**", color = 2))
        assertEquals(id, p.noteId)
        val all = repo.active.first()
        assertEquals(1, all.size)
        assertEquals("Trip", all[0].note.title)
        assertEquals("hello **world**", all[0].note.body)
        assertEquals(2, all[0].note.color)
    }

    @Test
    fun aCancelledFirstSaveDoesNotLeaveASecondNote() = runBlocking {
        val repo = newVault().notes
        val p = NotePersister(repo, null)
        // Autosave is cancelled by the next keystroke, here while the first write is still running.
        launch(start = CoroutineStart.UNDISPATCHED) { p.save(snap(title = "T")) }.cancelAndJoin()
        p.save(snap(title = "Test"))
        assertEquals(listOf("Test"), repo.active.first().map { it.note.title })
    }

    @Test
    fun categoriesChosenBeforeTheFirstWordAreKept() = runBlocking {
        val repo = newVault().notes
        val label = repo.createLabel("Home")
        val p = NotePersister(repo, null)
        p.save(snap(labels = setOf(label.id)))   // nothing typed yet: not stored
        p.save(snap(md = "boiler", labels = setOf(label.id)))
        assertEquals(listOf("Home"), repo.get(p.noteId!!)!!.labels.map { it.name })
        p.save(snap(md = "boiler", labels = emptySet()))
        assertEquals(emptyList<String>(), repo.get(p.noteId!!)!!.labels.map { it.name })
    }

    @Test
    fun savingTheSameContentTwiceWritesOnce() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, "a", "b")
        val p = NotePersister(repo, repo.get(id))
        clock.now += 10_000
        p.save(snap("a", "b"))           // identical to what is stored
        assertEquals(repo.get(id)!!.note.createdAt, repo.get(id)!!.note.updatedAt)
        p.save(snap("a", "changed"))
        assertEquals("changed", repo.get(id)!!.note.body)
    }

    @Test
    fun editingAnExistingNoteKeepsItsChecklistAndFiles() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, "a", "b")
        repo.setChecklist(id, listOf(ChecklistInput("x")))
        val p = NotePersister(repo, repo.get(id))
        p.save(snap("new", "body"))
        assertEquals(1, repo.get(id)!!.items.size)
    }

    @Test
    fun secretNoteIsStoredWithItsTypeAndFields() = runBlocking {
        val repo = newVault().notes
        val p = NotePersister(repo, null, NoteType.WALLET_PASSPHRASE)
        p.save(snap())                                   // nothing yet
        assertNull(p.noteId)
        p.save(NoteSnapshot("Ledger", "paper copy in the safe", 1, emptySet(), "alpha beta gamma"))
        val n = repo.get(p.noteId!!)!!.note
        assertEquals(NoteType.WALLET_PASSPHRASE, n.type)
        assertEquals("alpha beta gamma", n.fields)
        assertEquals("paper copy in the safe", n.body)
        p.save(NoteSnapshot("Ledger", "paper copy in the safe", 1, emptySet(), "alpha beta gamma delta"))
        assertEquals("alpha beta gamma delta", repo.get(p.noteId!!)!!.note.fields)
    }

    @Test
    fun secretFieldsAreNeverFoundBySearch() = runBlocking {
        val repo = newVault().notes
        repo.create(NoteType.WALLET_PASSPHRASE, title = "Ledger", body = "visible note", fields = "zebra yacht xenon")
        assertEquals(0, repo.search("zebra").size)
        assertEquals(0, repo.search("visible").size)   // secret kinds match on title only
        assertEquals(1, repo.search("Ledger").size)
    }
}
