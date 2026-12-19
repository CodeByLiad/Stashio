// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.data.NoteDetails
import com.aevonex.stashio.ui.settings.Header
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.NoteSwatches

/** One row of an archive or trash list, with up to two actions. */
private data class BinAction(val label: String, val destructive: Boolean, val run: (NoteDetails) -> Unit)

@Composable
private fun BinList(
    title: String, empty: String, notes: List<NoteDetails>, detail: (NoteDetails) -> String,
    actions: List<BinAction>, onBack: () -> Unit, headerAction: (@Composable () -> Unit)? = null,
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Header(title, onBack) }
            headerAction?.invoke()
        }
        if (notes.isEmpty()) Text(empty, color = p.muted, modifier = Modifier.padding(24.dp))
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(notes, key = { it.note.id }) { d ->
                val (bg, ink) = NoteSwatches.resolve(d.note.color, p)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg).padding(16.dp)) {
                    Text(d.note.title.ifBlank { "Untitled" }, color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(detail(d), color = ink.copy(alpha = 0.75f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        actions.forEach { a ->
                            TextButton(onClick = { a.run(d) }) { Text(a.label, color = if (a.destructive) p.warn else ink) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ArchiveScreen(notes: List<NoteDetails>, onUnarchive: (String) -> Unit, onTrash: (String) -> Unit, onBack: () -> Unit) {
    BinList(
        "Archive", "Nothing archived. Archive a note from the menu on its card to put it away without deleting it.", notes,
        detail = { it.preview() },
        actions = listOf(BinAction("Move to trash", true) { onTrash(it.note.id) }, BinAction("Unarchive", false) { onUnarchive(it.note.id) }),
        onBack = onBack,
    )
}

@Composable
fun TrashScreen(notes: List<NoteDetails>, now: Long, onRestore: (String) -> Unit, onDeleteForever: (String) -> Unit, onEmpty: () -> Unit, onBack: () -> Unit) {
    val p = LocalPalette.current
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmOne by remember { mutableStateOf<String?>(null) }
    BinList(
        "Trash", "Trash is empty. Deleted notes stay here for 30 days.", notes,
        detail = { d ->
            val days = trashDaysLeft(d.note.trashedAt ?: now, now)
            (if (days == 1) "1 day left. " else "$days days left. ") + d.preview()
        },
        actions = listOf(BinAction("Delete forever", true) { confirmOne = it.note.id }, BinAction("Restore", false) { onRestore(it.note.id) }),
        onBack = onBack,
        headerAction = if (notes.isNotEmpty()) ({ TextButton(onClick = { confirmEmpty = true }) { Text("Empty trash", color = p.warn) } }) else null,
    )
    if (confirmEmpty) ConfirmDialog("Empty the trash?", "${notes.size} note${if (notes.size == 1) "" else "s"} and their photos and files will be deleted for good. This cannot be undone.", "Delete all", { confirmEmpty = false; onEmpty() }) { confirmEmpty = false }
    confirmOne?.let { id -> ConfirmDialog("Delete this note forever?", "The note and its photos and files will be deleted for good. This cannot be undone.", "Delete", { confirmOne = null; onDeleteForever(id) }) { confirmOne = null } }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.surface,
        title = { Text(title, color = p.ink) }, text = { Text(text, color = p.muted) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = p.warn) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = p.muted) } },
    )
}

/** Short text for a row: the plain text of the note, or a count for list and secret notes. */
private fun NoteDetails.preview(): String = toTile().let { t -> t.preview.ifBlank { t.figure?.let { "${it.big} ${it.small}" } ?: "" } }
