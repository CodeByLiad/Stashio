// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import com.aevonex.stashio.crypto.WrongPasswordException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VaultStorageTest : VaultTestBase() {

    private fun vaultFiles(): List<File> {
        val prefix = storage.name
        val dbDir = context.getDatabasePath("$prefix.db").parentFile!!
        return dbDir.listFiles { f -> f.name.startsWith(prefix) }?.toList().orEmpty()
    }

    @Test
    fun dataSurvivesLockAndUnlock() = runBlocking {
        val v = newVault()
        val id = v.notes.create(NoteType.TEXT, title = "Hello", body = "World")
        v.close()

        val again = unlock()
        val note = again.notes.get(id)
        assertNotNull(note)
        assertEquals("Hello", note!!.note.title)
        assertEquals("World", note.note.body)
    }

    @Test
    fun wrongPasswordIsRejected() {
        newVault().close()
        assertThrows(WrongPasswordException::class.java) { storage.unlock("not the password".toCharArray()) }
    }

    @Test
    fun cannotCreateOverAnExistingVault() {
        newVault().close()
        assertThrows(IllegalStateException::class.java) { storage.create(password, fast) }
    }

    @Test
    fun cannotUnlockWhenThereIsNoVault() {
        assertFalse(storage.exists())
        assertThrows(IllegalStateException::class.java) { storage.unlock(password) }
    }

    @Test
    fun databaseFileIsEncryptedOnDisk() = runBlocking {
        val secretTitle = "SuperSecretTitle-9f3a"
        val secretBody = "seed words: abandon ability able about above absent"
        val v = newVault()
        v.notes.create(NoteType.TEXT, title = secretTitle, body = secretBody)
        v.close()

        val files = vaultFiles()
        assertTrue("expected a database file", files.any { it.name == "${storage.name}.db" })
        for (f in files) {
            val bytes = f.readBytes()
            val text = String(bytes, Charsets.ISO_8859_1)
            assertFalse("${f.name} has the SQLite plaintext header", text.startsWith("SQLite format 3"))
            assertFalse("${f.name} leaks the title", text.contains(secretTitle))
            assertFalse("${f.name} leaks the body", text.contains(secretBody))
        }
    }

    @Test
    fun changePasswordKeepsDataAndInvalidatesTheOldPassword() = runBlocking {
        val v = newVault()
        val id = v.notes.create(NoteType.TEXT, title = "kept")
        v.close()

        val newPw = "a completely different passphrase".toCharArray()
        storage.changePassword(password, newPw, fast)

        assertThrows(WrongPasswordException::class.java) { storage.unlock(password) }
        val again = unlock(newPw)
        assertEquals("kept", again.notes.get(id)!!.note.title)
    }

    @Test
    fun changePasswordWithWrongOldPasswordLeavesTheVaultUntouched() {
        newVault().close()
        assertThrows(WrongPasswordException::class.java) {
            storage.changePassword("wrong".toCharArray(), "new".toCharArray(), fast)
        }
        unlock().close() // still opens with the original password
    }

    @Test
    fun closeIsIdempotentAndMarksTheVaultLocked() {
        val v = newVault()
        assertTrue(v.isOpen)
        v.close()
        assertFalse(v.isOpen)
        v.close()
    }

    @Test
    fun deleteEverythingRemovesAllTraces() = runBlocking {
        val v = newVault()
        val note = v.notes.create(NoteType.TEXT, title = "gone")
        v.notes.addAttachment(note, "a.txt", "text/plain", "bytes".byteInputStream())
        v.close()

        storage.deleteEverything()

        assertFalse(storage.exists())
        assertTrue(vaultFiles().isEmpty())
        assertFalse(File(context.filesDir, "${storage.name}-attachments").exists())
        assertNull(runCatching { storage.unlock(password) }.getOrNull())
    }
}
