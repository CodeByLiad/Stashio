// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.importing

import com.aevonex.stashio.backup.MiniJson
import com.aevonex.stashio.data.ChecklistInput
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.richtext.RichDoc
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/** A note read from a Google Keep export, before it is stored. */
data class KeepNote(
    val title: String,
    val text: String,
    val items: List<ChecklistInput>?,
    val pinned: Boolean,
    val archived: Boolean,
    val trashed: Boolean,
    val labels: List<String>,
    val attachments: List<KeepAttachment>,
)

data class KeepAttachment(val filePath: String, val mime: String)

object KeepParser {
    /** Null when [json] is not a Keep note (a Takeout folder holds other .json files too). */
    fun parse(json: String): KeepNote? {
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? Map<*, *> ?: return null
        if (!root.containsKey("textContent") && !root.containsKey("listContent")) return null
        val list = root["listContent"] as? List<*>
        val items = list?.mapNotNull { (it as? Map<*, *>)?.let { m -> ChecklistInput(m["text"] as? String ?: "", m["isChecked"] as? Boolean ?: false) } }
        return KeepNote(
            title = root["title"] as? String ?: "",
            text = root["textContent"] as? String ?: "",
            items = items,
            pinned = root["isPinned"] as? Boolean ?: false,
            archived = root["isArchived"] as? Boolean ?: false,
            trashed = root["isTrashed"] as? Boolean ?: false,
            labels = (root["labels"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.get("name") as? String } ?: emptyList(),
            attachments = (root["attachments"] as? List<*>)?.mapNotNull {
                val m = it as? Map<*, *> ?: return@mapNotNull null
                KeepAttachment(m["filePath"] as? String ?: return@mapNotNull null, m["mimetype"] as? String ?: "application/octet-stream")
            } ?: emptyList(),
        )
    }
}

data class ImportResult(val notes: Int, val skipped: Int)

/** If the first non-blank line is `# Title`, returns that title and the text after it; otherwise [fallback] and all the text. */
fun splitMarkdownTitle(text: String, fallback: String): Pair<String, String> {
    val lines = text.replace("\r\n", "\n").lines()
    val i = lines.indexOfFirst { it.isNotBlank() }
    if (i < 0) return fallback to ""
    val m = Regex("^#\\s+(.+?)\\s*#*\\s*$").matchEntire(lines[i].trim()) ?: return fallback to text
    return m.groupValues[1] to lines.drop(i + 1).joinToString("\n").trimStart('\n')
}

/** Brings notes in from plain text files, Markdown files, Keep JSON files and a Google Takeout zip. */
class Importers(private val repo: NoteRepository) {

    /** Plain text must not be read back as Markdown, so it is escaped into the note format first. */
    private fun body(text: String) = RichDoc.fromPlain(text).toMarkdown()

    /** A note made from something shared into Stashio from another app. Returns the new note id. */
    suspend fun createShared(title: String, text: String): String =
        repo.create(NoteType.TEXT, title = title.take(120), body = body(text))

    suspend fun importText(name: String, text: String) {
        val title = name.substringBeforeLast('.').take(120)
        repo.create(NoteType.TEXT, title = title, body = body(text))
    }

    /** A Markdown file keeps its formatting. A first line `# Title` becomes the note title, otherwise the file name does. */
    suspend fun importMarkdown(name: String, text: String) {
        val (title, rest) = splitMarkdownTitle(text, fallback = name.substringBeforeLast('.'))
        repo.create(NoteType.TEXT, title = title.take(120), body = RichDoc.fromMarkdown(rest).toMarkdown())
    }

    private suspend fun importKeep(k: KeepNote, attachment: (String) -> InputStream?) {
        val id = if (k.items != null && k.items.isNotEmpty() && k.text.isBlank()) {
            repo.create(NoteType.CHECKLIST, title = k.title).also { repo.setChecklist(it, k.items) }
        } else {
            val text = if (k.items != null && k.items.isNotEmpty()) k.text + "\n" + k.items.joinToString("\n") { (if (it.checked) "[x] " else "[ ] ") + it.text } else k.text
            repo.create(NoteType.TEXT, title = k.title, body = body(text))
        }
        if (k.labels.isNotEmpty()) {
            val existing = HashMap<String, String>()
            repo.labelList().forEach { existing[it.name.lowercase()] = it.id }
            val ids = k.labels.map { n -> existing.getOrPut(n.lowercase()) { repo.createLabel(n).id } }
            repo.setNoteLabels(id, ids)
        }
        for (a in k.attachments) {
            val stream = attachment(a.filePath) ?: continue
            stream.use { repo.addAttachment(id, a.filePath.substringAfterLast('/'), a.mime, it) }
        }
        if (k.pinned) repo.setPinned(id, true)
        if (k.archived) repo.setArchived(id, true)
        if (k.trashed) repo.moveToTrash(id)
    }

    /** [open] gives a fresh stream each call, because a zip is read more than once. */
    suspend fun importFile(name: String, open: () -> InputStream): ImportResult {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".zip") -> importZip(open)
            lower.endsWith(".json") -> {
                val k = KeepParser.parse(open().use { String(it.readBytes(), Charsets.UTF_8) })
                if (k == null) ImportResult(0, 1) else { importKeep(k) { null }; ImportResult(1, 0) }
            }
            lower.endsWith(".md") || lower.endsWith(".markdown") -> {
                importMarkdown(name, open().use { String(it.readBytes(), Charsets.UTF_8) })
                ImportResult(1, 0)
            }
            lower.endsWith(".txt") -> {
                importText(name, open().use { String(it.readBytes(), Charsets.UTF_8) })
                ImportResult(1, 0)
            }
            else -> ImportResult(0, 1)
        }
    }

    private suspend fun importZip(open: () -> InputStream): ImportResult {
        // Pass 1: the notes. Pass 2 per note: find its attachment files by name.
        val notes = ArrayList<KeepNote>()
        var skipped = 0
        ZipInputStream(open()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.isDirectory || !e.name.lowercase().endsWith(".json")) continue
                val k = KeepParser.parse(String(zip.readBytes(), Charsets.UTF_8))
                if (k == null) skipped++ else notes += k
            }
        }
        for (k in notes) {
            importKeep(k) { path ->
                val wanted = path.substringAfterLast('/')
                val zip = ZipInputStream(open())
                var found: ByteArray? = null
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (!e.isDirectory && e.name.substringAfterLast('/') == wanted) { found = zip.readBytes(); break }
                }
                zip.close()
                found?.let { ByteArrayInputStream(it) }
            }
        }
        return ImportResult(notes.size, skipped)
    }
}
