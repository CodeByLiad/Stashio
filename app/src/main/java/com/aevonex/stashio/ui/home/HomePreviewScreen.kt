// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.richtext.RichDoc
import com.aevonex.stashio.ui.components.CategoryRow
import com.aevonex.stashio.ui.editor.NoteEditorScreen
import com.aevonex.stashio.ui.components.NoteColorPicker
import com.aevonex.stashio.ui.components.NoteTile
import com.aevonex.stashio.ui.components.NoteTileModel
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.LocalStyle
import com.aevonex.stashio.ui.theme.StashioStyle

/** The Stashio keyhole mark, drawn in code so it follows the accent colour. */
@Composable
fun KeyholeMark(modifier: Modifier = Modifier.size(24.dp)) {
    val c = LocalPalette.current.primary
    Canvas(modifier) {
        val w = size.width
        drawCircle(c, radius = w * 0.36f, center = Offset(w / 2, w * 0.38f))
        drawPath(Path().apply {
            moveTo(w * 0.34f, w * 0.55f); lineTo(w * 0.66f, w * 0.55f); lineTo(w * 0.74f, w * 0.96f); lineTo(w * 0.26f, w * 0.96f); close()
        }, c)
    }
}

/**
 * Home with sample notes. Search, the category row, the note colour picker and the settings button all work;
 * they act on sample data in memory until the real vault is connected to the list.
 */
@Composable
fun HomePreviewScreen(onOpenSettings: () -> Unit) {
    val p = LocalPalette.current
    val style = LocalStyle.current
    val notes = remember { mutableStateListOf<NoteTileModel>().apply { addAll(SampleNotes.notes) } }
    val categories = remember { mutableStateListOf<String>().apply { addAll(SampleNotes.categories) } }
    var filterKey by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    var colorFor by remember { mutableStateOf<String?>(null) }
    var openNote by rememberSaveable { mutableStateOf<String?>(null) }
    // Stored Markdown per note. Only plain text notes are rich; secret notes never go through the editor.
    val bodies = remember { mutableStateMapOf<String, String>() }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }

    val filter: NoteFilter = NoteFilter.builtIn.firstOrNull { it.label == filterKey } ?: categories.firstOrNull { it == filterKey }?.let { NoteFilter.Category(it) } ?: NoteFilter.All
    val shown = visibleNotes(notes, filter, query)

    val open = notes.firstOrNull { it.id == openNote }
    if (open != null) NoteEditorScreen(
        initialTitle = open.title,
        initialMarkdown = bodies[open.id] ?: open.preview,
        color = open.color,
        onSave = { title, md ->
            bodies[open.id] = md
            val i = notes.indexOfFirst { it.id == open.id }
            if (i >= 0) notes[i] = notes[i].copy(title = title.ifBlank { notes[i].title }, preview = RichDoc.plainTextOf(md))
            openNote = null
        },
        onColorClick = { colorFor = open.id },
    ) else Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            KeyholeMark()
            Text("Stashio", color = p.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp).weight(1f))
            IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = p.ink) }
        }
        SearchField(query, { query = it })
        Spacer(Modifier.height(10.dp))
        CategoryRow(
            categories = categories, selected = filter,
            onSelect = { filterKey = it.label }, onNew = { creating = true },
            onLongPressCategory = { editing = it },
        )
        Spacer(Modifier.height(12.dp))
        if (shown.isEmpty()) {
            Text(
                if (query.isNotBlank()) "No notes match \"${query.trim()}\"." else "No notes in ${filter.label} yet.",
                color = p.muted, modifier = Modifier.padding(24.dp),
            )
        }
        if (style == StashioStyle.DRAWER) LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            // Negative spacing makes each folder slide up over the one above; later ones draw on top.
            verticalArrangement = Arrangement.spacedBy((-30).dp),
        ) {
            itemsIndexed(shown, key = { _, n -> n.id }) { i, n ->
                NoteTile(n, position = i, modifier = Modifier.fillMaxWidth().padding(start = if (i % 2 == 0) 0.dp else 10.dp, end = if (i % 2 == 0) 10.dp else 0.dp), onClick = { if (n.type == NoteType.TEXT && !n.locked) openNote = n.id else colorFor = n.id }, onLongClick = { colorFor = n.id })
            }
        } else LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalItemSpacing = 10.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(shown, key = { _, n -> n.id }, span = { i, n ->
                if (style == StashioStyle.MOSAIC && n.pinned && i == 0) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane
            }) { i, n ->
                NoteTile(n, position = i, wide = style == StashioStyle.MOSAIC && n.pinned && i == 0, onClick = { if (n.type == NoteType.TEXT && !n.locked) openNote = n.id else colorFor = n.id }, onLongClick = { colorFor = n.id })
            }
        }
    }

    colorFor?.let { id ->
        val note = notes.firstOrNull { it.id == id }
        if (note != null) NoteColorPicker(
            current = note.color,
            onPick = { c -> notes[notes.indexOf(note)] = note.copy(color = c) },
            onDismiss = { colorFor = null },
        )
    }
    if (creating) CategoryNameDialog(
        title = "New category", initial = "", existing = categories, confirmLabel = "Create",
        onConfirm = { categories.add(it.trim()); filterKey = it.trim(); creating = false }, onDismiss = { creating = false },
    )
    editing?.let { name ->
        CategoryNameDialog(
            title = "Edit category", initial = name, existing = categories, ignore = name, confirmLabel = "Rename",
            onConfirm = { new ->
                val n = new.trim()
                categories[categories.indexOf(name)] = n
                for (i in notes.indices) notes[i] = notes[i].copy(categories = notes[i].categories.map { if (it == name) n else it })
                if (filterKey == name) filterKey = n
                editing = null
            },
            onDismiss = { editing = null },
            onDelete = {
                categories.remove(name)
                for (i in notes.indices) notes[i] = notes[i].copy(categories = notes[i].categories.filterNot { it == name })
                if (filterKey == name) filterKey = "All"
                editing = null
            },
        )
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    val style = LocalStyle.current
    val shape = if (style == StashioStyle.TONAL) RoundedCornerShape(28.dp) else RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(shape).background(p.surface, shape).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = p.muted, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Search notes", color = p.muted, fontSize = 15.sp)
            BasicTextField(
                value = query, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(color = p.ink, fontSize = 15.sp),
                cursorBrush = SolidColor(p.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CategoryNameDialog(
    title: String, initial: String, existing: List<String>, confirmLabel: String,
    onConfirm: (String) -> Unit, onDismiss: () -> Unit, ignore: String? = null, onDelete: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf(initial) }
    var touched by remember { mutableStateOf(false) }
    val error = categoryNameError(text, existing, ignore)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.surface,
        title = { Text(title, color = p.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicTextField(
                    value = text, onValueChange = { text = it; touched = true }, singleLine = true,
                    textStyle = TextStyle(color = p.ink, fontSize = 16.sp), cursorBrush = SolidColor(p.primary),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.bg).padding(14.dp),
                )
                if (touched && error != null) Text(error, color = p.warn, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = error == null) { Text(confirmLabel, color = if (error == null) p.primary else p.muted) } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = p.warn) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = p.muted) }
            }
        },
    )
}
