// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import com.aevonex.stashio.crypto.toHexString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.SecureRandom

data class ChecklistInput(val text: String, val checked: Boolean = false)

/**
 * Everything the screens do with notes. Keeps the database rows and the encrypted attachment files in step:
 * deleting a note also deletes its files, and a failed attachment insert never leaves a stray file behind.
 */
class NoteRepository(
    private val db: StashioDatabase,
    private val attachments: AttachmentStore,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.notes()
    private val random = SecureRandom()

    val active: Flow<List<NoteDetails>> = dao.observeActive().map { l -> l.map { it.ordered() } }
    val archived: Flow<List<NoteDetails>> = dao.observeArchived().map { l -> l.map { it.ordered() } }
    val trash: Flow<List<NoteDetails>> = dao.observeTrash().map { l -> l.map { it.ordered() } }
    val labels: Flow<List<LabelEntity>> = dao.observeLabels()

    fun observe(id: String): Flow<NoteDetails?> = dao.observe(id).map { it?.ordered() }

    suspend fun get(id: String): NoteDetails? = dao.get(id)?.ordered()

    // ---- notes
    suspend fun create(
        type: NoteType,
        title: String = "",
        body: String = "",
        fields: String = "",
        color: Int = 0,
    ): String {
        val id = newId()
        val t = now()
        dao.upsert(NoteEntity(id, type, title, body, fields, color, false, false, null, t, t))
        return id
    }

    /** Changes the content of a note and marks it as just edited. Throws if the note does not exist. */
    suspend fun update(id: String, title: String, body: String, fields: String, color: Int) {
        val existing = dao.get(id)?.note ?: throw NoSuchElementException("note $id")
        if (existing.type == NoteType.TEXT && (existing.title != title || existing.body != body) &&
            (existing.title.isNotBlank() || existing.body.isNotBlank())
        ) {
            // At most one version per VERSION_GAP_MS, so typing does not create hundreds.
            val t = now()
            if (t - dao.lastVersionAt(id) >= VERSION_GAP_MS) {
                dao.insertVersion(NoteVersionEntity(noteId = id, savedAt = t, title = existing.title, body = existing.body))
                dao.trimVersions(id, MAX_VERSIONS)
            }
        }
        dao.upsert(existing.copy(title = title, body = body, fields = fields, color = color, updatedAt = now()))
    }

    suspend fun versions(noteId: String): List<NoteVersionEntity> = dao.versions(noteId)

    /** Puts an old version back as the current text. The text it replaces becomes a version itself. */
    suspend fun restoreVersion(versionId: Long) {
        val v = dao.version(versionId) ?: throw NoSuchElementException("version $versionId")
        val n = dao.get(v.noteId)?.note ?: throw NoSuchElementException("note ${v.noteId}")
        update(n.id, v.title, v.body, n.fields, n.color)
    }

    suspend fun setPinned(id: String, pinned: Boolean) = dao.setPinned(id, pinned)

    /** Colour is a look, not an edit: the note keeps its place in the list. */
    suspend fun setColor(id: String, color: Int) = dao.setColor(id, color)

    suspend fun setArchived(id: String, archived: Boolean) = dao.setArchived(id, archived)

    suspend fun moveToTrash(id: String) = dao.setTrashedAt(id, now())

    suspend fun restore(id: String) = dao.setTrashedAt(id, null)

    /** Removes the note, its rows and its encrypted files for good. */
    suspend fun deleteForever(id: String) {
        val files = dao.attachmentIds(id)
        dao.deleteNote(id)
        deleteFiles(files)
    }

    suspend fun emptyTrash(): Int = deleteAll(dao.allTrashedIds())

    /** Permanently deletes notes that have been in the trash longer than [TRASH_RETENTION_MS]. */
    suspend fun purgeExpiredTrash(): Int = deleteAll(dao.trashedBefore(now() - TRASH_RETENTION_MS))

    // ---- checklist
    suspend fun setChecklist(noteId: String, items: List<ChecklistInput>) {
        val rows = items.mapIndexed { i, it -> ChecklistItemEntity(noteId = noteId, position = i, text = it.text, checked = it.checked) }
        dao.replaceItems(noteId, rows, now())
    }

    // ---- attachments
    /** Encrypts [source] to disk and records it on the note. Large files are streamed, never held in memory. */
    suspend fun addAttachment(noteId: String, name: String, mime: String, source: InputStream): AttachmentEntity =
        withContext(Dispatchers.IO) {
            val id = attachments.newId(random)
            val size = attachments.write(id, source)
            try {
                val entity = AttachmentEntity(id, noteId, name, mime, size, dao.nextAttachmentPosition(noteId), now())
                dao.insert(entity)
                dao.touch(noteId, now())
                entity
            } catch (e: Throwable) {
                attachments.delete(id)
                throw e
            }
        }

    /** Decrypts a whole attachment into memory (photos, small files). Refuses anything over [maxBytes]. */
    suspend fun attachmentBytes(attachmentId: String, maxBytes: Int = AttachmentStore.DEFAULT_MAX_IN_MEMORY): ByteArray =
        withContext(Dispatchers.IO) { attachments.readBytes(attachmentId, maxBytes) }

    /** Decrypts an attachment into [out], for saving a copy outside the vault. */
    suspend fun copyAttachmentTo(attachmentId: String, out: java.io.OutputStream) =
        withContext(Dispatchers.IO) { attachments.read(attachmentId, out) }

    suspend fun removeAttachment(attachmentId: String) {
        dao.deleteAttachment(attachmentId)
        deleteFiles(listOf(attachmentId))
    }

    /** Deletes attachment files that no database row refers to (for example after a crash). */
    suspend fun sweepOrphanFiles(): Int = withContext(Dispatchers.IO) { attachments.sweep(dao.allAttachmentIds().toSet()) }

    // ---- labels
    suspend fun createLabel(name: String): LabelEntity {
        val label = LabelEntity(newId(), name.trim())
        require(label.name.isNotEmpty()) { "label name must not be empty" }
        require(dao.labelNameCount(label.name) == 0) { "a label with this name already exists" }
        dao.insert(label)
        return label
    }

    suspend fun renameLabel(id: String, name: String) {
        require(name.isNotBlank()) { "label name must not be empty" }
        require(dao.labelNameCount(name.trim(), exceptId = id) == 0) { "a label with this name already exists" }
        dao.renameLabel(id, name.trim())
    }

    suspend fun deleteLabel(id: String) = dao.deleteLabel(id)

    suspend fun setNoteLabels(noteId: String, labelIds: List<String>) = dao.replaceNoteLabels(noteId, labelIds)

    // ---- search
    /** Case-insensitive substring search over titles, and over text and list items of non-secret notes. */
    /** Backups are built from this. */
    fun archive(): com.aevonex.stashio.backup.VaultArchive = com.aevonex.stashio.backup.VaultArchive(dao, attachments)

    suspend fun labelList(): List<LabelEntity> = dao.allLabels()

    suspend fun allIds(): List<String> = dao.allIds()

    suspend fun noteCount(): Int = dao.noteCount()

    suspend fun lastChange(): Long = dao.lastChange()

    suspend fun search(query: String): List<NoteDetails> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return dao.search("%$escaped%").map { it.ordered() }
    }

    private suspend fun deleteAll(ids: List<String>): Int {
        for (id in ids) deleteForever(id)
        return ids.size
    }

    private suspend fun deleteFiles(ids: List<String>) = withContext(Dispatchers.IO) {
        // A file that cannot be deleted now is removed by sweepOrphanFiles() later.
        ids.forEach { runCatching { attachments.delete(it) } }
    }

    private fun newId(): String = ByteArray(16).also(random::nextBytes).toHexString()

    companion object {
        const val TRASH_RETENTION_MS = 30L * 24 * 60 * 60 * 1000
        const val VERSION_GAP_MS = 10L * 60 * 1000
        const val MAX_VERSIONS = 30
    }
}
