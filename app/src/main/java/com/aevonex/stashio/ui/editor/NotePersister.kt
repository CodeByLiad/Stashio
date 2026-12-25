// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import com.aevonex.stashio.data.ChecklistInput
import com.aevonex.stashio.data.NoteDetails
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.richtext.RichDoc
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the editor holds at one moment. */
data class NoteSnapshot(val title: String, val markdown: String, val color: Int, val labelIds: Set<String>, val fields: String = "", val items: List<ChecklistInput> = emptyList()) {
    val isBlank: Boolean get() = title.isBlank() && fields.isBlank() && items.none { it.text.isNotBlank() } && RichDoc.plainTextOf(markdown).isBlank()
}

/**
 * Saves a text note while it is being edited. A new note is stored only once it has something in it, so opening
 * the editor and backing out leaves no empty note behind. Saving the same content twice writes nothing the second time.
 */
class NotePersister(private val repo: NoteRepository, existing: NoteDetails?, private val type: NoteType = NoteType.TEXT) {
    var noteId: String? = existing?.note?.id
        private set
    private var last: NoteSnapshot? = existing?.let {
        NoteSnapshot(it.note.title, it.note.body, it.note.color, it.labels.map { l -> l.id }.toSet(), it.note.fields, it.items.map { i -> ChecklistInput(i.text, i.checked) })
    }
    private val lock = Mutex()

    // Autosave is cancelled by the next keystroke. A write that has started must still finish and record its id,
    // or the next save would create the same note a second time.
    suspend fun save(s: NoteSnapshot) = lock.withLock { withContext(NonCancellable) { write(s) } }

    private suspend fun write(s: NoteSnapshot) {
        val before = last
        if (s == before) return
        var id = noteId
        if (id == null) {
            if (s.isBlank) return
            id = repo.create(type, s.title, s.markdown, s.fields, s.color)
            noteId = id
        } else if (before == null || before.title != s.title || before.markdown != s.markdown || before.color != s.color || before.fields != s.fields) {
            repo.update(id, s.title, s.markdown, s.fields, s.color)
        }
        if (before == null || before.labelIds != s.labelIds) {
            if (s.labelIds.isNotEmpty() || before != null) repo.setNoteLabels(id, s.labelIds.toList())
        }
        if (type == NoteType.CHECKLIST && (before == null || before.items != s.items)) repo.setChecklist(id, s.items)
        last = s
    }

    /** Makes sure the note exists in the database (even while still blank) so something can be attached to it. */
    suspend fun ensureCreated(s: NoteSnapshot): String {
        save(s)
        noteId?.let { return it }
        return lock.withLock { withContext(NonCancellable) {
            noteId ?: repo.create(type, s.title, s.markdown, s.fields, s.color).also { id ->
                noteId = id
                if (s.labelIds.isNotEmpty()) repo.setNoteLabels(id, s.labelIds.toList())
                if (type == NoteType.CHECKLIST) repo.setChecklist(id, s.items)
                last = s
            }
        } }
    }
}
