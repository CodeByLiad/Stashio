// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The encrypted vault database (SQLCipher). Schema is exported to app/schemas and reviewed as a diff.
 * Before the first public release the schema may change freely; after it, changes need migrations.
 */
@Database(
    entities = [
        NoteEntity::class,
        ChecklistItemEntity::class,
        LabelEntity::class,
        NoteLabelEntity::class,
        AttachmentEntity::class,
        NoteVersionEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class StashioDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
}
