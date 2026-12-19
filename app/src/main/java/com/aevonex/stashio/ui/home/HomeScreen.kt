// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.home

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aevonex.stashio.data.ChecklistInput
import com.aevonex.stashio.data.LabelEntity
import com.aevonex.stashio.data.NoteDetails
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.ui.components.KeyholeMark
import com.aevonex.stashio.ui.components.NoteActionsDialog
import com.aevonex.stashio.ui.components.NoteCategoriesDialog
import com.aevonex.stashio.ui.components.NewNoteDialog
import com.aevonex.stashio.ui.editor.AttachmentsDialog
import com.aevonex.stashio.ui.editor.ChecklistScreen
import com.aevonex.stashio.ui.editor.LockedNoteScreen
import com.aevonex.stashio.ui.editor.NotePersister
import com.aevonex.stashio.ui.editor.SecretNoteScreen
import com.aevonex.stashio.ui.editor.NoteSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.ui.components.CategoryRow
import com.aevonex.stashio.ui.editor.NoteEditorScreen
import com.aevonex.stashio.ui.components.NoteColorPicker
import com.aevonex.stashio.ui.components.NoteTile
import com.aevonex.stashio.ui.components.NoteTileModel
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.LocalStyle
import com.aevonex.stashio.ui.theme.StashioStyle

/**
 * Home, reading and writing the open vault. Everything on screen comes from the encrypted database: the notes,
 * the categories (stored as labels), the colours and the pins. [registerFlush] lets the open editor save what is
 * being typed at the moment the vault locks.
 */
@Composable
fun HomeScreen(repo: NoteRepository, registerFlush: ((suspend () -> Unit)?) -> Unit, onOpenSettings: () -> Unit) {
    val p = LocalPalette.current
    val style = LocalStyle.current
    val scope = rememberCoroutineScope()
    val details by repo.active.collectSafelyOrNull(repo)
    val labels by repo.labels.collectSafely(repo, emptyList())
    val notes = remember(details) { details?.map { it.toTile() } ?: emptyList() }
    val categories = remember(labels) { labels.map { it.name } }
    var filterKey by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    // Which note's menu / colour / categories dialog is showing (by id), and which note the editor has (null = none).
    var menuFor by remember { mutableStateOf<String?>(null) }
    var colorFor by remember { mutableStateOf<String?>(null) }
    var categoriesFor by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    var choosingType by remember { mutableStateOf(false) }

    val filter: NoteFilter = NoteFilter.builtIn.firstOrNull { it.label == filterKey } ?: categories.firstOrNull { it == filterKey }?.let { NoteFilter.Category(it) } ?: NoteFilter.All
    val shown = visibleNotes(notes, filter, query)

    editor?.let { target ->
        NoteEditorHost(repo, target, labels, registerFlush, onClose = { editor = null })
        return
    }

    Box(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Column(Modifier.fillMaxSize()) {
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
            if (details != null && shown.isEmpty()) {
                Text(
                    when {
                        query.isNotBlank() -> "No notes match \"${query.trim()}\"."
                        notes.isEmpty() -> "Your vault is empty. Tap + to write your first note."
                        else -> "No notes in ${filter.label} yet."
                    },
                    color = p.muted, modifier = Modifier.padding(24.dp),
                )
            }
            val openNote = { n: NoteTileModel -> editor = EditorTarget.Existing(n.id) }
            if (style == StashioStyle.DRAWER) LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                // Negative spacing makes each folder slide up over the one above; later ones draw on top.
                verticalArrangement = Arrangement.spacedBy((-30).dp),
            ) {
                itemsIndexed(shown, key = { _, n -> n.id }) { i, n ->
                    NoteTile(n, position = i, modifier = Modifier.fillMaxWidth().padding(start = if (i % 2 == 0) 0.dp else 10.dp, end = if (i % 2 == 0) 10.dp else 0.dp), onClick = { openNote(n) }, onLongClick = { menuFor = n.id })
                }
            } else LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(shown, key = { _, n -> n.id }, span = { i, n ->
                    if (style == StashioStyle.MOSAIC && n.pinned && i == 0) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane
                }) { i, n ->
                    NoteTile(n, position = i, wide = style == StashioStyle.MOSAIC && n.pinned && i == 0, onClick = { openNote(n) }, onLongClick = { menuFor = n.id })
                }
            }
        }
        FloatingActionButton(
            onClick = { choosingType = true }, containerColor = p.primary, contentColor = p.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "New note") }
    }

    if (choosingType) NewNoteDialog(onPick = { editor = EditorTarget.New(it); choosingType = false }, onDismiss = { choosingType = false })

    val menuNote = details?.firstOrNull { it.note.id == menuFor }
    if (menuNote != null) NoteActionsDialog(
        title = menuNote.note.title.ifBlank { "Untitled" }, pinned = menuNote.note.pinned,
        onPin = { scope.launch { repo.setPinned(menuNote.note.id, !menuNote.note.pinned) }; menuFor = null },
        onColour = { colorFor = menuNote.note.id; menuFor = null },
        onCategories = { categoriesFor = menuNote.note.id; menuFor = null },
        onArchive = { scope.launch { repo.setArchived(menuNote.note.id, true) }; menuFor = null },
        onTrash = { scope.launch { repo.moveToTrash(menuNote.note.id) }; menuFor = null },
        onDismiss = { menuFor = null },
    )
    details?.firstOrNull { it.note.id == colorFor }?.let { note ->
        NoteColorPicker(
            current = note.note.color,
            onPick = { c -> scope.launch { repo.setColor(note.note.id, c) } },
            onDismiss = { colorFor = null },
        )
    }
    details?.firstOrNull { it.note.id == categoriesFor }?.let { note ->
        NoteCategoriesDialog(
            labels = labels, selected = note.labels.map { it.id }.toSet(),
            onToggle = { label, on ->
                val ids = note.labels.map { it.id }.toMutableSet().also { if (on) it.add(label.id) else it.remove(label.id) }
                scope.launch { repo.setNoteLabels(note.note.id, ids.toList()) }
            },
            onDismiss = { categoriesFor = null },
        )
    }
    if (creating) CategoryNameDialog(
        title = "New category", initial = "", existing = categories, confirmLabel = "Create",
        onConfirm = { name ->
            val n = name.trim()
            scope.launch { if (runCatching { repo.createLabel(n) }.isSuccess) filterKey = n }
            creating = false
        },
        onDismiss = { creating = false },
    )
    editing?.let { name ->
        val label = labels.firstOrNull { it.name == name }
        if (label == null) editing = null else CategoryNameDialog(
            title = "Edit category", initial = name, existing = categories, ignore = name, confirmLabel = "Rename",
            onConfirm = { new ->
                val n = new.trim()
                scope.launch { if (runCatching { repo.renameLabel(label.id, n) }.isSuccess && filterKey == name) filterKey = n }
                editing = null
            },
            onDismiss = { editing = null },
            onDelete = {
                scope.launch { repo.deleteLabel(label.id) }
                if (filterKey == name) filterKey = "All"
                editing = null
            },
        )
    }
}

private sealed interface EditorTarget {
    data class New(val type: NoteType) : EditorTarget
    data class Existing(val id: String) : EditorTarget
}

/**
 * Runs the editor for one note and keeps it saved: half a second after the last keystroke, on every colour or
 * category change, when the user goes back, and when the vault locks. A new note appears in the list as soon as
 * it has any content.
 */
@Composable
private fun NoteEditorHost(
    repo: NoteRepository, target: EditorTarget, allLabels: List<LabelEntity>,
    registerFlush: ((suspend () -> Unit)?) -> Unit, onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var existing by remember { mutableStateOf<NoteDetails?>(null) }
    LaunchedEffect(target) { if (target is EditorTarget.Existing) existing = repo.get(target.id) }
    // An existing note must be loaded before the editor opens, so its text is the starting point.
    if (target is EditorTarget.Existing && existing == null) return
    val type = if (target is EditorTarget.New) target.type else existing?.note?.type ?: NoteType.TEXT
    val persister = remember(existing) { NotePersister(repo, existing, type) }
    val start = existing
    var snap by remember {
        mutableStateOf(NoteSnapshot(start?.note?.title ?: "", start?.note?.body ?: "", start?.note?.color ?: 0, start?.labels?.map { it.id }?.toSet() ?: emptySet(), start?.note?.fields ?: "", start?.items?.map { ChecklistInput(it.text, it.checked) } ?: emptyList()))
    }
    val startTitle = remember(persister) { snap.title }
    val startMarkdown = remember(persister) { snap.markdown }
    var saveJob by remember { mutableStateOf<Job?>(null) }
    var pickColor by remember { mutableStateOf(false) }
    var pickCategories by remember { mutableStateOf(false) }
    var showFiles by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showRemind by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    val hostContext = androidx.compose.ui.platform.LocalContext.current
    val inDecoy = remember { com.aevonex.stashio.lock.VaultSession.get(hostContext).inDecoy }
    var files by remember(persister) { mutableStateOf(start?.attachments ?: emptyList()) }
    val canAttach = type == NoteType.TEXT || type == NoteType.CHECKLIST

    fun saveSoon(delayMs: Long) {
        saveJob?.cancel()
        saveJob = scope.launch { delay(delayMs); runCatching { persister.save(snap) } }
    }
    DisposableEffect(persister) {
        registerFlush { runCatching { persister.save(snap) } }
        onDispose { registerFlush(null) }
    }

    val startFields = remember(persister) { snap.fields }
    androidx.compose.foundation.layout.Box {
    if (type == NoteType.CHECKLIST) ChecklistScreen(
        initialTitle = startTitle, initialItems = snap.items, color = snap.color,
        onChange = { t, i -> snap = snap.copy(title = t, items = i); saveSoon(500) },
        onClose = { t, i ->
            snap = snap.copy(title = t, items = i)
            saveJob?.cancel()
            scope.launch { runCatching { persister.save(snap) }; onClose() }
        },
        onColorClick = { pickColor = true },
        onCategoriesClick = { pickCategories = true },
    ) else if (type == NoteType.TEXT) NoteEditorScreen(
        initialTitle = startTitle, initialMarkdown = startMarkdown, color = snap.color,
        onChange = { t, m -> snap = snap.copy(title = t, markdown = m); saveSoon(500) },
        onClose = { t, m ->
            snap = snap.copy(title = t, markdown = m)
            saveJob?.cancel()
            scope.launch { runCatching { persister.save(snap) }; onClose() }
        },
        onColorClick = { pickColor = true },
        onCategoriesClick = { pickCategories = true },
    ) else if (type == NoteType.LOCKED_NOTE) LockedNoteScreen(
        initialTitle = startTitle, initialSealed = startFields, color = snap.color,
        onChange = { t, f -> snap = snap.copy(title = t, fields = f); saveSoon(300) },
        onClose = { t, f ->
            snap = snap.copy(title = t, fields = f)
            saveJob?.cancel()
            scope.launch { runCatching { persister.save(snap) }; onClose() }
        },
        onColorClick = { pickColor = true },
        onCategoriesClick = { pickCategories = true },
    ) else SecretNoteScreen(
        type = type, initialTitle = startTitle, initialNotes = startMarkdown, initialFields = startFields,
        color = snap.color, startInEdit = target is EditorTarget.New,
        onChange = { t, n, f -> snap = snap.copy(title = t, markdown = n, fields = f); saveSoon(500) },
        onClose = { t, n, f ->
            snap = snap.copy(title = t, markdown = n, fields = f)
            saveJob?.cancel()
            scope.launch { runCatching { persister.save(snap) }; onClose() }
        },
        onColorClick = { pickColor = true },
        onCategoriesClick = { pickCategories = true },
    )
    if (canAttach) androidx.compose.material3.TextButton(
        onClick = { showFiles = true },
        modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.systemBars).padding(start = 52.dp, top = 4.dp),
    ) { Text(if (files.isEmpty()) "Attach" else "Files (${files.size})", color = com.aevonex.stashio.ui.theme.NoteSwatches.resolve(snap.color, LocalPalette.current).second) }
    if (canAttach) androidx.compose.material3.TextButton(
        onClick = { showMore = true },
        modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.systemBars).padding(start = 150.dp, top = 4.dp),
    ) { Text("More", color = com.aevonex.stashio.ui.theme.NoteSwatches.resolve(snap.color, LocalPalette.current).second) }
    if (showMore) androidx.compose.material3.AlertDialog(
        onDismissRequest = { showMore = false },
        title = { Text("More for this note") },
        text = {
            androidx.compose.foundation.layout.Column {
                if (!inDecoy) androidx.compose.material3.TextButton(onClick = { showMore = false; showRemind = true }) { Text("Remind me") }
                if (type == NoteType.TEXT) androidx.compose.material3.TextButton(onClick = { showMore = false; showHistory = true }) { Text("Earlier versions") }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { showMore = false }) { Text("Close") } },
    )
    }
    if (showRemind) com.aevonex.stashio.ui.editor.ReminderDialog(noteId = { persister.ensureCreated(snap) }, onDismiss = { showRemind = false })
    if (showHistory) persister.noteId?.let { nid ->
        com.aevonex.stashio.ui.editor.HistoryDialog(
            repo = repo, noteId = nid,
            saveCurrent = { runCatching { persister.save(snap) }; Unit },
            onRestored = { showHistory = false; saveJob?.cancel(); onClose() },
            onDismiss = { showHistory = false },
        )
    }
    if (showFiles) AttachmentsDialog(
        repo = repo, attachments = files,
        ensureNote = { persister.ensureCreated(snap) },
        onChanged = { persister.noteId?.let { id -> files = repo.get(id)?.attachments?.sortedBy { it.position } ?: emptyList() } },
        onDismiss = { showFiles = false },
    )
    if (pickColor) NoteColorPicker(
        current = snap.color,
        onPick = { c -> snap = snap.copy(color = c); saveSoon(0) },
        onDismiss = { pickColor = false },
    )
    if (pickCategories) NoteCategoriesDialog(
        labels = allLabels, selected = snap.labelIds,
        onToggle = { label, on -> snap = snap.copy(labelIds = if (on) snap.labelIds + label.id else snap.labelIds - label.id); saveSoon(0) },
        onDismiss = { pickCategories = false },
    )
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
