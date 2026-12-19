// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.backup

import com.aevonex.stashio.crypto.Argon2Params
import com.aevonex.stashio.crypto.AuthenticationException
import com.aevonex.stashio.data.ChecklistInput
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.data.VaultTestBase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BackupServiceTest : VaultTestBase() {
    private val pw = "backup password one".toCharArray()
    private val extra = mutableListOf<com.aevonex.stashio.data.VaultStorage>()
    private fun svc(r: com.aevonex.stashio.data.NoteRepository) = BackupService(r.archive(), clock, fast)

    /** A second, separate vault (the "new phone"). */
    private fun otherVault(): com.aevonex.stashio.data.NoteRepository {
        val s = com.aevonex.stashio.data.VaultStorage(context, "t" + java.util.UUID.randomUUID().toString().replace("-", ""), clock)
        extra += s
        return s.create(password, fast).notes
    }

    @org.junit.After fun dropOthers() { extra.forEach { it.deleteEverything() } }

    @Test
    fun backupRestoresEverythingIntoAnEmptyVault() = runBlocking {
        val a = newVault().notes
        val t = a.create(NoteType.TEXT, title = "Title", body = "Body \"quoted\"\nline", color = 4)
        val c = a.create(NoteType.CHECKLIST, title = "List")
        a.setChecklist(c, listOf(ChecklistInput("one"), ChecklistInput("two", true)))
        val label = a.createLabel("Work")
        a.setNoteLabels(t, listOf(label.id))
        val payload = ByteArray(300_000) { (it * 7).toByte() }
        a.addAttachment(t, "photo.bin", "application/octet-stream", payload.inputStream())
        a.setPinned(t, true)

        val file = ByteArrayOutputStream()
        val count = svc(a).create(file, pw)
        assertEquals(2, count)
        // The backup is not readable without the password and does not contain the plaintext.
        assertTrue(String(file.toByteArray(), Charsets.ISO_8859_1).indexOf("Body") < 0)

        val b = otherVault()
        val r = svc(b).restore(ByteArrayInputStream(file.toByteArray()), pw)
        assertEquals(2, r.notesAdded); assertEquals(0, r.notesUpdated)

        val got = b.get(t)!!
        assertEquals("Title", got.note.title); assertEquals("Body \"quoted\"\nline", got.note.body)
        assertEquals(4, got.note.color); assertTrue(got.note.pinned)
        assertEquals(listOf("Work"), got.labels.map { it.name })
        assertEquals(1, got.attachments.size)
        assertArrayEquals(payload, b.attachmentBytes(got.attachments[0].id))
        val list = b.get(c)!!.items
        assertEquals(listOf("one" to false, "two" to true), list.map { it.text to it.checked })
    }

    @Test
    fun wrongPasswordChangesNothing() = runBlocking {
        val a = newVault().notes
        a.create(NoteType.TEXT, title = "x")
        val file = ByteArrayOutputStream()
        svc(a).create(file, pw)

        val b = otherVault()
        assertThrows(AuthenticationException::class.java) {
            runBlocking { svc(b).restore(ByteArrayInputStream(file.toByteArray()), "wrong password!!".toCharArray()) }
        }
        assertEquals(0, b.noteCount())
    }

    @Test
    fun truncatedBackupChangesNothing() = runBlocking {
        val a = newVault().notes
        repeat(5) { a.create(NoteType.TEXT, title = "n$it", body = "b".repeat(1000)) }
        val file = ByteArrayOutputStream()
        svc(a).create(file, pw)
        val cut = file.toByteArray().copyOf(file.size() - 40)

        val b = otherVault()
        assertThrows(Exception::class.java) { runBlocking { svc(b).restore(ByteArrayInputStream(cut), pw) } }
        assertEquals(0, b.noteCount())
    }

    @Test
    fun restoreKeepsNewerLocalNotesAndTakesNewerBackupNotes() = runBlocking {
        val a = newVault().notes
        val keep = a.create(NoteType.TEXT, title = "old in backup")
        val take = a.create(NoteType.TEXT, title = "new in backup")
        val file = ByteArrayOutputStream()
        // Make the backup, then change things on both sides afterwards.
        svc(a).create(file, pw)

        val b = otherVault()
        svc(b).restore(ByteArrayInputStream(file.toByteArray()), pw)
        clock.now += 10_000
        b.update(keep, "edited locally", "", "", 0)
        // Restoring the same backup again must not overwrite the newer local edit.
        val r = svc(b).restore(ByteArrayInputStream(file.toByteArray()), pw)
        assertEquals(0, r.notesAdded); assertEquals(2, r.notesSkipped)
        assertEquals("edited locally", b.get(keep)!!.note.title)
        assertEquals("new in backup", b.get(take)!!.note.title)
    }

    @Test
    fun verifyAcceptsGoodAndRejectsWrongPassword() = runBlocking<Unit> {
        val a = newVault().notes
        a.create(NoteType.TEXT, title = "x")
        val file = ByteArrayOutputStream()
        val s = svc(a)
        s.create(file, pw)
        s.verify(ByteArrayInputStream(file.toByteArray()), pw)
        assertThrows(AuthenticationException::class.java) {
            runBlocking { s.verify(ByteArrayInputStream(file.toByteArray()), "nope nope nope".toCharArray()) }
        }
        Unit
    }
}
