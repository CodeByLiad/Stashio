// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter

/** What kind of note this is. The secret kinds get extra protection in the UI and are never full-text searched. */
enum class NoteType {
    TEXT,
    CHECKLIST,
    WALLET_PASSPHRASE,
    WALLET_PRIVATE_KEY,
    RECOVERY_CODES,

    /** Text sealed under its own password (see crypto/NoteLock). Only the title is searchable. */
    LOCKED_NOTE,
    ;

    /** Only these kinds have their body and list items searched. Secret kinds match on title alone. */
    val contentIsSearchable: Boolean get() = this == TEXT || this == CHECKLIST
}

/**
 * [body] is the free text of a TEXT note. [fields] holds the type-specific data of the secret kinds
 * (a JSON document, defined with those screens) so secret values never land in a column that search touches.
 * [color] is an index into the app palette.
 */
@Entity(tableName = "notes", indices = [Index("trashedAt"), Index("archived"), Index("updatedAt")])
data class NoteEntity(
    @PrimaryKey val id: String,
    val type: NoteType,
    val title: String,
    val body: String,
    val fields: String,
    val color: Int,
    val pinned: Boolean,
    val archived: Boolean,
    val trashedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "checklist_items",
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("noteId")],
)
data class ChecklistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: String,
    val position: Int,
    val text: String,
    val checked: Boolean,
)

@Entity(tableName = "labels", indices = [Index("name", unique = true)])
data class LabelEntity(
    @PrimaryKey val id: String,
    // NOCASE: "Work" and "work" are the same label, and the unique index enforces it.
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
)

@Entity(
    tableName = "note_labels",
    primaryKeys = ["noteId", "labelId"],
    foreignKeys = [
        ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(LabelEntity::class, ["id"], ["labelId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("labelId")],
)
data class NoteLabelEntity(val noteId: String, val labelId: String)

/** Metadata only. The bytes live encrypted on disk under the same [id] (see AttachmentStore). */
@Entity(
    tableName = "attachments",
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("noteId")],
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val name: String,
    val mime: String,
    val sizeBytes: Long,
    val position: Int,
    val createdAt: Long,
)

/** A note with everything that belongs to it. Lists are returned in display order. */
data class NoteDetails(
    @Embedded val note: NoteEntity,
    @Relation(parentColumn = "id", entityColumn = "noteId") val items: List<ChecklistItemEntity>,
    @Relation(parentColumn = "id", entityColumn = "noteId") val attachments: List<AttachmentEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(NoteLabelEntity::class, parentColumn = "noteId", entityColumn = "labelId"),
    )
    val labels: List<LabelEntity>,
) {
    /** Relations come back unordered; callers should always go through this. */
    fun ordered(): NoteDetails = copy(
        items = items.sortedBy { it.position },
        attachments = attachments.sortedBy { it.position },
        labels = labels.sortedBy { it.name.lowercase() },
    )
}

class Converters {
    @TypeConverter fun typeToString(type: NoteType): String = type.name

    @TypeConverter fun stringToType(value: String): NoteType = NoteType.valueOf(value)
}

/**
 * An earlier state of a plain text note, kept so an edit can be undone days later. Secret notes never get
 * versions: their values must not be copied around. See NoteRepository.update for when one is taken.
 */
@Entity(
    tableName = "note_versions",
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("noteId")],
)
data class NoteVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: String,
    val savedAt: Long,
    val title: String,
    val body: String,
)
