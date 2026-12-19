// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InputStream

class NoteRepositoryTest : VaultTestBase() {
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun createAndRead() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, title = "T", body = "B", color = 3)
        val n = repo.get(id)!!.note
        assertEquals("T", n.title); assertEquals("B", n.body); assertEquals(3, n.color)
        assertEquals(NoteType.TEXT, n.type)
        assertFalse(n.pinned); assertFalse(n.archived); assertNull(n.trashedAt)
        assertEquals(n.createdAt, n.updatedAt)
    }

    @Test
    fun updateChangesContentAndBumpsUpdatedAt() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, title = "old")
        clock.now += 5_000
        repo.update(id, "new", "body", "", 2)
        val n = repo.get(id)!!.note
        assertEquals("new", n.title); assertEquals("body", n.body); assertEquals(2, n.color)
        assertEquals(n.createdAt + 5_000, n.updatedAt)
    }

    @Test
    fun updatingAMissingNoteThrows() {
        val repo = newVault().notes
        assertThrows(NoSuchElementException::class.java) { runBlocking { repo.update("nope", "t", "b", "", 0) } }
    }

    @Test
    fun updateKeepsChecklistAttachmentsAndLabels() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.CHECKLIST, title = "x")
        repo.setChecklist(id, listOf(ChecklistInput("a"), ChecklistInput("b", true)))
        repo.addAttachment(id, "f.bin", "application/octet-stream", ByteArray(10).inputStream())
        val label = repo.createLabel("work")
        repo.setNoteLabels(id, listOf(label.id))

        repo.update(id, "renamed", "", "", 1)

        val d = repo.get(id)!!
        assertEquals(2, d.items.size); assertEquals(1, d.attachments.size); assertEquals(1, d.labels.size)
    }

    @Test
    fun listsAreOrderedPinnedFirstThenNewestEdit() = runBlocking {
        val repo = newVault().notes
        val a = repo.create(NoteType.TEXT, title = "a"); clock.now += 1000
        val b = repo.create(NoteType.TEXT, title = "b"); clock.now += 1000
        val c = repo.create(NoteType.TEXT, title = "c")
        assertEquals(listOf(c, b, a), repo.active.first().map { it.note.id })
        repo.setPinned(a, true)
        assertEquals(listOf(a, c, b), repo.active.first().map { it.note.id })
    }

    @Test
    fun archiveTrashAndRestoreMoveNotesBetweenLists() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, title = "n")

        repo.setArchived(id, true)
        assertTrue(repo.active.first().isEmpty()); assertEquals(1, repo.archived.first().size)

        repo.moveToTrash(id)
        assertTrue(repo.archived.first().isEmpty()); assertEquals(1, repo.trash.first().size)

        repo.restore(id)
        assertTrue(repo.trash.first().isEmpty()); assertEquals(1, repo.archived.first().size)

        repo.setArchived(id, false)
        assertEquals(1, repo.active.first().size)
    }

    @Test
    fun trashIsPurgedOnlyAfterThirtyDays() = runBlocking {
        val repo = newVault().notes
        val old = repo.create(NoteType.TEXT, title = "old")
        val recent = repo.create(NoteType.TEXT, title = "recent")
        val kept = repo.create(NoteType.TEXT, title = "kept")
        repo.moveToTrash(old)
        clock.now += 20 * day
        repo.moveToTrash(recent)
        clock.now += 11 * day // old is now 31 days in the trash, recent 11

        assertEquals(1, repo.purgeExpiredTrash())
        assertNull(repo.get(old))
        assertEquals(recent, repo.trash.first().single().note.id)
        assertEquals(kept, repo.get(kept)!!.note.id)
    }

    @Test
    fun emptyTrashDeletesEverythingInItIncludingFiles() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, title = "t")
        val att = repo.addAttachment(id, "a.bin", "x/y", ByteArray(100).inputStream())
        repo.moveToTrash(id)
        assertEquals(1, repo.emptyTrash())
        assertNull(repo.get(id))
        assertEquals(0, repo.sweepOrphanFiles()) // nothing left over: the file went with the note
        assertFalse(att.id.isEmpty())
    }

    @Test
    fun checklistKeepsOrderAndCheckedStateAndCanBeReplaced() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.CHECKLIST, title = "groceries")
        repo.setChecklist(id, listOf(ChecklistInput("milk"), ChecklistInput("eggs", true), ChecklistInput("bread")))
        assertEquals(listOf("milk", "eggs", "bread"), repo.get(id)!!.items.map { it.text })
        assertEquals(listOf(false, true, false), repo.get(id)!!.items.map { it.checked })

        repo.setChecklist(id, listOf(ChecklistInput("bread", true), ChecklistInput("milk")))
        assertEquals(listOf("bread", "milk"), repo.get(id)!!.items.map { it.text })
        repo.setChecklist(id, emptyList())
        assertTrue(repo.get(id)!!.items.isEmpty())
    }

    @Test
    fun labelsCanBeCreatedAssignedRenamedAndDeleted() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, title = "n")
        val work = repo.createLabel("  work ")
        val home = repo.createLabel("Home")
        assertEquals("work", work.name)

        repo.setNoteLabels(id, listOf(work.id, home.id, work.id))
        assertEquals(listOf("Home", "work"), repo.get(id)!!.labels.map { it.name })

        repo.renameLabel(work.id, "office")
        assertEquals(listOf("Home", "office"), repo.get(id)!!.labels.map { it.name })

        repo.deleteLabel(home.id)
        assertEquals(listOf("office"), repo.get(id)!!.labels.map { it.name })
        assertEquals(id, repo.get(id)!!.note.id) // deleting a label never deletes the note
        assertEquals(1, repo.labels.first().size)
    }

    @Test
    fun duplicateOrEmptyLabelNamesAreRejected() {
        val repo = newVault().notes
        val first = runBlocking { repo.createLabel("Dup") }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.createLabel("Dup") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.createLabel("dup") } } // case-insensitive
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.createLabel("   ") } }
        runBlocking {
            val other = repo.createLabel("other")
            assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.renameLabel(other.id, "DUP") } }
            repo.renameLabel(other.id, "Other") // changing only the capitals of its own name is fine
            assertEquals(2, repo.labels.first().size) // the rejected attempts stored nothing
            assertEquals(first.id, repo.labels.first().first { it.name == "Dup" }.id)
        }
    }

    // ---- search
    @Test
    fun searchFindsTitlesBodiesAndChecklistItemsCaseInsensitively() = runBlocking {
        val repo = newVault().notes
        val t = repo.create(NoteType.TEXT, title = "Passport scan")
        val b = repo.create(NoteType.TEXT, title = "x", body = "my dentist is Dr. Okafor")
        val c = repo.create(NoteType.CHECKLIST, title = "y"); repo.setChecklist(c, listOf(ChecklistInput("buy OKAFOR gift")))
        repo.create(NoteType.TEXT, title = "unrelated")

        assertEquals(listOf(t), repo.search("passport").map { it.note.id })
        assertEquals(setOf(b, c), repo.search("okafor").map { it.note.id }.toSet())
        assertTrue(repo.search("   ").isEmpty())
        assertTrue(repo.search("zzzz").isEmpty())
    }

    @Test
    fun searchTreatsPercentAndUnderscoreAsPlainCharacters() = runBlocking {
        val repo = newVault().notes
        val pct = repo.create(NoteType.TEXT, title = "100% done")
        repo.create(NoteType.TEXT, title = "100 percent")
        val under = repo.create(NoteType.TEXT, title = "a_b")
        repo.create(NoteType.TEXT, title = "axb")

        assertEquals(listOf(pct), repo.search("100%").map { it.note.id })
        assertEquals(listOf(under), repo.search("a_b").map { it.note.id })
    }

    @Test
    fun secretNotesAreFoundByTitleButNeverByTheirSecretContent() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(
            NoteType.WALLET_PASSPHRASE, title = "Ledger backup",
            body = "abandon ability able", fields = """{"words":["abandon","ability","able"]}""",
        )
        assertEquals(listOf(id), repo.search("ledger").map { it.note.id })
        assertTrue(repo.search("abandon").isEmpty())
        assertTrue(repo.search("ability").isEmpty())
    }

    @Test
    fun searchExcludesTrashButIncludesArchived() = runBlocking {
        val repo = newVault().notes
        val archived = repo.create(NoteType.TEXT, title = "needle one"); repo.setArchived(archived, true)
        val trashed = repo.create(NoteType.TEXT, title = "needle two"); repo.moveToTrash(trashed)
        assertEquals(listOf(archived), repo.search("needle").map { it.note.id })
    }

    // ---- attachments and files
    @Test
    fun attachmentsAreStoredEncryptedAndDeletedWithTheNote() = runBlocking {
        val v = newVault()
        val repo = v.notes
        val id = repo.create(NoteType.TEXT, title = "photos")
        val a1 = repo.addAttachment(id, "a.jpg", "image/jpeg", ByteArray(1000) { 1 }.inputStream())
        val a2 = repo.addAttachment(id, "b.pdf", "application/pdf", ByteArray(70_000) { 2 }.inputStream())
        assertEquals(1000L, a1.sizeBytes); assertEquals(70_000L, a2.sizeBytes)
        assertEquals(listOf(0, 1), listOf(a1.position, a2.position))
        assertEquals(listOf("a.jpg", "b.pdf"), repo.get(id)!!.attachments.map { it.name })

        val dir = java.io.File(context.filesDir, "${storage.name}-attachments")
        assertEquals(2, dir.listFiles()!!.count { it.name.endsWith(".bin") })

        repo.deleteForever(id)
        assertEquals(0, dir.listFiles()!!.count { it.name.endsWith(".bin") })
    }

    @Test
    fun removingOneAttachmentKeepsTheOthers() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, title = "n")
        val a = repo.addAttachment(id, "a", "x/y", ByteArray(5).inputStream())
        val b = repo.addAttachment(id, "b", "x/y", ByteArray(5).inputStream())
        repo.removeAttachment(a.id)
        assertEquals(listOf(b.id), repo.get(id)!!.attachments.map { it.id })
    }

    @Test
    fun attachingToAMissingNoteLeavesNoFileAndNoRow() = runBlocking {
        val repo = newVault().notes
        assertThrows(Exception::class.java) {
            runBlocking { repo.addAttachment("no-such-note", "a", "x/y", ByteArray(50).inputStream()) }
        }
        assertEquals(0, repo.sweepOrphanFiles())
        val dir = java.io.File(context.filesDir, "${storage.name}-attachments")
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun aFailingSourceStreamLeavesNothingBehind() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, title = "n")
        val broken = object : InputStream() {
            var n = 0
            override fun read(): Int = if (n++ < 10) 1 else throw IOException("disk gone")
        }
        assertThrows(IOException::class.java) { runBlocking { repo.addAttachment(id, "a", "x/y", broken) } }
        assertTrue(repo.get(id)!!.attachments.isEmpty())
        val dir = java.io.File(context.filesDir, "${storage.name}-attachments")
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun orphanFilesAreSweptButReferencedOnesAreKept() = runBlocking {
        val repo = newVault().notes
        val id = repo.create(NoteType.TEXT, title = "n")
        val real = repo.addAttachment(id, "a", "x/y", ByteArray(5).inputStream())
        val dir = java.io.File(context.filesDir, "${storage.name}-attachments")
        java.io.File(dir, "0".repeat(32) + ".bin").writeBytes(ByteArray(10))
        java.io.File(dir, "leftover.tmp").writeBytes(ByteArray(10))

        assertEquals(2, repo.sweepOrphanFiles())
        assertEquals(listOf(real.id + ".bin"), dir.list()!!.toList())
    }
}
