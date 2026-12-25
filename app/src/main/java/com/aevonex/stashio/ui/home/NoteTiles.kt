// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.home

import com.aevonex.stashio.data.NoteDetails
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.data.secretCount
import com.aevonex.stashio.richtext.RichDoc
import com.aevonex.stashio.ui.components.ChecklistLine
import com.aevonex.stashio.ui.components.Figure
import com.aevonex.stashio.ui.components.NoteTileModel

/** Turns a stored note into what a tile shows. Secret kinds never put their content on the list. */
fun NoteDetails.toTile(): NoteTileModel {
    val n = note
    val searchable = n.type.contentIsSearchable
    val files = attachments.size
    val secret = secretCount(n.type, n.fields)
    val figure = when {
        secret != null -> Figure(secret.first, secret.second)
        n.type == NoteType.CHECKLIST && items.isNotEmpty() -> Figure("${items.count { it.checked }}/${items.size}", "done")
        files > 0 -> Figure(files.toString(), if (files == 1) "file" else "files")
        else -> null
    }
    return NoteTileModel(
        id = n.id,
        title = n.title.ifBlank { "Untitled" },
        type = n.type,
        color = n.color,
        pinned = n.pinned,
        locked = n.type == NoteType.LOCKED_NOTE,
        categories = labels.map { it.name },
        preview = if (searchable && n.type == NoteType.TEXT) RichDoc.plainTextOf(n.body) else "",
        checklist = if (n.type == NoteType.CHECKLIST) items.map { ChecklistLine(it.text, it.checked) } else emptyList(),
        figure = figure,
        files = files,
        photo = if (n.type == NoteType.TEXT || n.type == NoteType.CHECKLIST) attachments.filter { it.mime.startsWith("image/") }.minByOrNull { it.position }?.id else null,
    )
}

/** Whole days left before a trashed note is deleted for good; never below 0. */
fun trashDaysLeft(trashedAt: Long, now: Long): Int {
    val left = trashedAt + NoteRepository.TRASH_RETENTION_MS - now
    return if (left <= 0) 0 else ((left + DAY_MS - 1) / DAY_MS).toInt()
}

private const val DAY_MS = 24L * 60 * 60 * 1000
