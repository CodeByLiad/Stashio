// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.backup

import com.aevonex.stashio.data.AttachmentEntity
import com.aevonex.stashio.data.AttachmentStore
import com.aevonex.stashio.data.ChecklistItemEntity
import com.aevonex.stashio.data.LabelEntity
import com.aevonex.stashio.data.NoteDao
import com.aevonex.stashio.data.NoteEntity
import com.aevonex.stashio.data.NoteType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class RestoreResult(val notesAdded: Int, val notesUpdated: Int, val notesSkipped: Int, val files: Int)

/**
 * The plain content of a backup: one zip holding `data.json` (notes, checklists, labels, attachment records)
 * and `files/<id>` (each attachment, decrypted). It only ever exists inside the encrypted backup stream; see
 * [BackupService], which wraps it in BackupCrypto. Nothing here is written to disk unencrypted.
 */
class VaultArchive(private val dao: NoteDao, private val attachments: AttachmentStore) {

    /** Writes every note and attachment to [out]. Returns the number of notes. */
    suspend fun write(out: OutputStream, createdAt: Long): Int = withContext(Dispatchers.IO) {
        val notes = dao.allNotes().map { it.ordered() }
        val labels = dao.allLabels()
        val zip = ZipOutputStream(out)
        val json = MiniJson.write(
            mapOf(
                "format" to 1L,
                "createdAt" to createdAt,
                "labels" to labels.map { mapOf("id" to it.id, "name" to it.name) },
                "notes" to notes.map { d ->
                    val n = d.note
                    mapOf(
                        "id" to n.id, "type" to n.type.name, "title" to n.title, "body" to n.body,
                        "fields" to n.fields, "color" to n.color.toLong(), "pinned" to n.pinned,
                        "archived" to n.archived, "trashedAt" to n.trashedAt,
                        "createdAt" to n.createdAt, "updatedAt" to n.updatedAt,
                        "items" to d.items.map { mapOf("position" to it.position.toLong(), "text" to it.text, "checked" to it.checked) },
                        "labels" to d.labels.map { it.id },
                        "attachments" to d.attachments.map {
                            mapOf(
                                "id" to it.id, "name" to it.name, "mime" to it.mime, "sizeBytes" to it.sizeBytes,
                                "position" to it.position.toLong(), "createdAt" to it.createdAt,
                            )
                        },
                    )
                },
            ),
        )
        zip.putNextEntry(ZipEntry(DATA))
        zip.write(json.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        val keepOpen = object : FilterOutputStream(zip) {
            override fun write(b: ByteArray, off: Int, len: Int) = zip.write(b, off, len)
            override fun close() {}
        }
        for (d in notes) for (a in d.attachments) {
            if (!attachments.exists(a.id)) continue
            zip.putNextEntry(ZipEntry("files/${a.id}"))
            attachments.read(a.id, keepOpen)
            zip.closeEntry()
        }
        zip.finish()
        zip.flush()
        notes.size
    }

    /** Adds what is missing and replaces notes that are older than their copy in the backup. Never deletes. */
    suspend fun restore(input: InputStream, beforeCommit: suspend () -> Unit = {}): RestoreResult = withContext(Dispatchers.IO) {
        val zip = ZipInputStream(input)
        val entryOnly = object : FilterInputStream(zip) {
            override fun close() {}
        }
        var data: Map<*, *>? = null
        val stored = HashSet<String>()
        while (true) {
            val e = zip.nextEntry ?: break
            val name = e.name
            if (name == DATA) {
                val buf = ByteArrayOutputStream()
                val tmp = ByteArray(8192)
                while (true) {
                    val n = zip.read(tmp)
                    if (n < 0) break
                    buf.write(tmp, 0, n)
                    require(buf.size() <= MAX_JSON) { "data.json too large" }
                }
                data = MiniJson.parse(buf.toString("UTF-8")) as? Map<*, *>
            } else if (name.startsWith("files/")) {
                val id = name.removePrefix("files/")
                if (AttachmentStore.ID_PATTERN.matches(id) && data != null) {
                    attachments.write(id, entryOnly)
                    stored += id
                }
            }
        }
        // Drain what the zip reader leaves unread, so the sender is never left blocked on a full pipe.
        val drain = ByteArray(8192)
        while (input.read(drain) >= 0) { /* discard */ }
        beforeCommit()
        val root = data ?: throw IllegalArgumentException("backup has no data.json")
        require((root["format"] as? Long) == 1L) { "unsupported backup content version" }
        apply(root, stored)
    }

    private suspend fun apply(root: Map<*, *>, stored: Set<String>): RestoreResult {
        val backupLabels = (root["labels"] as List<*>).map { it as Map<*, *> }
        // Map each backup label id to the id of a label with the same name here (or add it).
        val existing = dao.allLabels().associateBy { it.name.lowercase() }.toMutableMap()
        val labelIdMap = HashMap<String, String>()
        for (l in backupLabels) {
            val id = l["id"] as String
            val name = l["name"] as String
            val found = existing[name.lowercase()]
            if (found != null) {
                labelIdMap[id] = found.id
            } else {
                dao.insert(LabelEntity(id, name))
                existing[name.lowercase()] = LabelEntity(id, name)
                labelIdMap[id] = id
            }
        }
        var added = 0
        var updated = 0
        var skipped = 0
        for (raw in root["notes"] as List<*>) {
            val m = raw as Map<*, *>
            val id = m["id"] as String
            val updatedAt = m["updatedAt"] as Long
            val current = dao.get(id)
            if (current != null && current.note.updatedAt >= updatedAt) {
                skipped++
                continue
            }
            dao.upsert(
                NoteEntity(
                    id, NoteType.valueOf(m["type"] as String), m["title"] as String, m["body"] as String,
                    m["fields"] as String, (m["color"] as Long).toInt(), m["pinned"] as Boolean, m["archived"] as Boolean,
                    m["trashedAt"] as Long?, m["createdAt"] as Long, updatedAt,
                ),
            )
            dao.deleteItems(id)
            val items = (m["items"] as List<*>).map {
                it as Map<*, *>
                ChecklistItemEntity(
                    noteId = id, position = (it["position"] as Long).toInt(),
                    text = it["text"] as String, checked = it["checked"] as Boolean,
                )
            }
            if (items.isNotEmpty()) dao.insertItems(items)
            dao.replaceNoteLabels(id, (m["labels"] as List<*>).mapNotNull { labelIdMap[it as String] })
            for (a in m["attachments"] as List<*>) {
                a as Map<*, *>
                val aid = a["id"] as String
                if (aid in stored && dao.attachmentCount(aid) == 0) {
                    dao.insert(
                        AttachmentEntity(
                            aid, id, a["name"] as String, a["mime"] as String, a["sizeBytes"] as Long,
                            (a["position"] as Long).toInt(), a["createdAt"] as Long,
                        ),
                    )
                }
            }
            if (current == null) added++ else updated++
        }
        // Files that belong to skipped notes have no rows now; drop them.
        attachments.sweep(dao.allAttachmentIds().toSet())
        return RestoreResult(added, updated, skipped, stored.size)
    }

    companion object {
        const val DATA = "data.json"
        private const val MAX_JSON = 64 * 1024 * 1024
    }
}
