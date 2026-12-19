// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.data.NoteVersionEntity
import com.aevonex.stashio.richtext.RichDoc
import java.text.DateFormat
import java.util.Date

/** Earlier versions of a plain text note. Choosing one asks first, then puts it back and closes the editor. */
@Composable
fun HistoryDialog(
    repo: NoteRepository,
    noteId: String,
    saveCurrent: suspend () -> Unit,
    onRestored: () -> Unit,
    onDismiss: () -> Unit,
) {
    var versions by remember { mutableStateOf<List<NoteVersionEntity>?>(null) }
    var chosen by remember { mutableStateOf<NoteVersionEntity?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(noteId) {
        saveCurrent() // so the newest edit is in the list too
        versions = repo.versions(noteId)
    }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val pick = chosen
    if (pick != null) {
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text("Go back to this version?") },
            text = {
                Column {
                    Text("From ${fmt.format(Date(pick.savedAt))}. What is written now stays in the history, so you can come back to it.")
                    if (failed) Text("Could not restore it.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { repo.restoreVersion(pick.id) }.onSuccess { onRestored() }.onFailure { failed = true }
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { chosen = null }) { Text("Cancel") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Earlier versions") },
        text = {
            val list = versions
            when {
                list == null -> Text("Loading")
                list.isEmpty() -> Text("No earlier versions yet. One is kept when you change a note after ten minutes or more.")
                else -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(list, key = { it.id }) { v ->
                        Column(Modifier.fillMaxWidth().clickable { chosen = v }.padding(vertical = 10.dp)) {
                            Text(fmt.format(Date(v.savedAt)), style = MaterialTheme.typography.labelLarge)
                            val preview = (v.title.ifBlank { RichDoc.plainTextOf(v.body) }).lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(80)
                            Text(preview.ifEmpty { "(empty)" }, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
