// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class NoteDao {
    // ---- reading
    @Transaction
    @Query("SELECT * FROM notes WHERE trashedAt IS NULL AND archived = 0 ORDER BY pinned DESC, updatedAt DESC")
    abstract fun observeActive(): Flow<List<NoteDetails>>

    @Transaction
    @Query("SELECT * FROM notes WHERE trashedAt IS NULL AND archived = 1 ORDER BY updatedAt DESC")
    abstract fun observeArchived(): Flow<List<NoteDetails>>

    @Transaction
    @Query("SELECT * FROM notes WHERE trashedAt IS NOT NULL ORDER BY trashedAt DESC")
    abstract fun observeTrash(): Flow<List<NoteDetails>>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    abstract fun observe(id: String): Flow<NoteDetails?>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    abstract suspend fun get(id: String): NoteDetails?

    /**
     * [pattern] is a ready-made LIKE pattern (the repository escapes it). Titles match for every kind; body and
     * checklist items match only for kinds whose content is searchable, so secret values are never searched.
     */
    @Transaction
    @Query(
        """
        SELECT DISTINCT n.* FROM notes n LEFT JOIN checklist_items c ON c.noteId = n.id
        WHERE n.trashedAt IS NULL AND (
            n.title LIKE :pattern ESCAPE '\'
            OR (n.type IN ('TEXT', 'CHECKLIST') AND (n.body LIKE :pattern ESCAPE '\' OR c.text LIKE :pattern ESCAPE '\'))
        )
        ORDER BY n.pinned DESC, n.updatedAt DESC
        """,
    )
    abstract suspend fun search(pattern: String): List<NoteDetails>

    @Query("SELECT * FROM labels ORDER BY name COLLATE NOCASE")
    abstract fun observeLabels(): Flow<List<LabelEntity>>

    @Query("SELECT id FROM attachments WHERE noteId = :noteId")
    abstract suspend fun attachmentIds(noteId: String): List<String>

    @Query("SELECT id FROM attachments")
    abstract suspend fun allAttachmentIds(): List<String>

    @Query("SELECT id FROM notes WHERE trashedAt IS NOT NULL AND trashedAt < :cutoff")
    abstract suspend fun trashedBefore(cutoff: Long): List<String>

    @Query("SELECT id FROM notes WHERE trashedAt IS NOT NULL")
    abstract suspend fun allTrashedIds(): List<String>

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM attachments WHERE noteId = :noteId")
    abstract suspend fun nextAttachmentPosition(noteId: String): Int

    // ---- backup
    @Transaction
    @Query("SELECT * FROM notes")
    abstract suspend fun allNotes(): List<NoteDetails>

    @Query("SELECT * FROM labels")
    abstract suspend fun allLabels(): List<LabelEntity>

    @Query("SELECT COUNT(*) FROM attachments WHERE id = :id")
    abstract suspend fun attachmentCount(id: String): Int

    @Query("SELECT COUNT(*) FROM notes")
    abstract suspend fun noteCount(): Int

    @Query("SELECT id FROM notes")
    abstract suspend fun allIds(): List<String>

    @Query("SELECT COALESCE(MAX(updatedAt), 0) FROM notes")
    abstract suspend fun lastChange(): Long

    // ---- version history
    @Query("SELECT * FROM note_versions WHERE noteId = :noteId ORDER BY savedAt DESC")
    abstract suspend fun versions(noteId: String): List<NoteVersionEntity>

    @Query("SELECT * FROM note_versions WHERE id = :id")
    abstract suspend fun version(id: Long): NoteVersionEntity?

    @Query("SELECT COALESCE(MAX(savedAt), 0) FROM note_versions WHERE noteId = :noteId")
    abstract suspend fun lastVersionAt(noteId: String): Long

    @Insert abstract suspend fun insertVersion(v: NoteVersionEntity)

    @Query("DELETE FROM note_versions WHERE noteId = :noteId AND id NOT IN (SELECT id FROM note_versions WHERE noteId = :noteId ORDER BY savedAt DESC LIMIT :keep)")
    abstract suspend fun trimVersions(noteId: String, keep: Int)

    // ---- writing
    // Upsert, never REPLACE: REPLACE deletes the row first, which would cascade-delete a note's items and files.
    @Upsert abstract suspend fun upsert(note: NoteEntity)

    // Plain insert: a duplicate name must fail loudly. (@Upsert would swallow the conflict and store nothing.)
    @Insert abstract suspend fun insert(label: LabelEntity)

    /** How many labels other than [exceptId] already use [name] (case-insensitive). */
    @Query("SELECT COUNT(*) FROM labels WHERE name = :name AND id != :exceptId")
    abstract suspend fun labelNameCount(name: String, exceptId: String = ""): Int

    @Insert abstract suspend fun insertItems(items: List<ChecklistItemEntity>)

    @Insert abstract suspend fun insert(attachment: AttachmentEntity)

    @Insert abstract suspend fun insertNoteLabels(refs: List<NoteLabelEntity>)

    @Query("DELETE FROM checklist_items WHERE noteId = :noteId")
    abstract suspend fun deleteItems(noteId: String)

    @Query("DELETE FROM note_labels WHERE noteId = :noteId")
    abstract suspend fun deleteNoteLabels(noteId: String)

    @Query("DELETE FROM attachments WHERE id = :id")
    abstract suspend fun deleteAttachment(id: String)

    @Query("DELETE FROM notes WHERE id = :id")
    abstract suspend fun deleteNote(id: String)

    @Query("DELETE FROM labels WHERE id = :id")
    abstract suspend fun deleteLabel(id: String)

    @Query("UPDATE labels SET name = :name WHERE id = :id")
    abstract suspend fun renameLabel(id: String, name: String)

    @Query("UPDATE notes SET pinned = :pinned WHERE id = :id")
    abstract suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE notes SET color = :color WHERE id = :id")
    abstract suspend fun setColor(id: String, color: Int)

    @Query("UPDATE notes SET archived = :archived WHERE id = :id")
    abstract suspend fun setArchived(id: String, archived: Boolean)

    @Query("UPDATE notes SET trashedAt = :trashedAt WHERE id = :id")
    abstract suspend fun setTrashedAt(id: String, trashedAt: Long?)

    @Query("UPDATE notes SET updatedAt = :at WHERE id = :id")
    abstract suspend fun touch(id: String, at: Long)

    @Transaction
    open suspend fun replaceItems(noteId: String, items: List<ChecklistItemEntity>, at: Long) {
        deleteItems(noteId)
        if (items.isNotEmpty()) insertItems(items)
        touch(noteId, at)
    }

    @Transaction
    open suspend fun replaceNoteLabels(noteId: String, labelIds: List<String>) {
        deleteNoteLabels(noteId)
        if (labelIds.isNotEmpty()) insertNoteLabels(labelIds.distinct().map { NoteLabelEntity(noteId, it) })
    }
}
