// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.home

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aevonex.stashio.data.ChecklistInput
import com.aevonex.stashio.data.LabelEntity
import com.aevonex.stashio.data.NoteDetails
import com.aevonex.stashio.data.NoteRepository
import com.aevonex.stashio.ui.components.MarkBadge
import com.aevonex.stashio.ui.components.NoteActionsDialog
import com.aevonex.stashio.ui.components.NoteCategoriesDialog
import com.aevonex.stashio.ui.components.NewNoteSheet
import com.aevonex.stashio.ui.components.BarIcon
import com.aevonex.stashio.ui.components.BottomBar
import com.aevonex.stashio.ui.components.CardShape
import com.aevonex.stashio.ui.components.IconBubble
import com.aevonex.stashio.ui.components.Tab
import com.aevonex.stashio.ui.components.hue
import com.aevonex.stashio.ui.editor.PictureThumb
import com.aevonex.stashio.ui.editor.EditorAction
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import java.util.Calendar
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
fun HomeScreen(
    repo: NoteRepository, registerFlush: ((suspend () -> Unit)?) -> Unit,
    tab: Tab, onTab: (Tab) -> Unit, onLock: () -> Unit,
    /** When the last backup was made (0 = never). [onBackup] is null where backup is not offered (the decoy vault). */
    lastBackupAt: Long, onBackup: (() -> Unit)?,
) {
    val p = LocalPalette.current
    val style = LocalStyle.current
    val scope = rememberCoroutineScope()
    val details by repo.active.collectSafelyOrNull(repo)
    val labels by repo.labels.collectSafely(repo, emptyList())
    val notes = remember(details) { details?.map { it.toTile() } ?: emptyList() }
    val categories = remember(labels) { labels.map { it.name } }
    var filterKey by rememberSaveable(tab) { mutableStateOf("All") }
    var query by rememberSaveable(tab) { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    // Which note's menu / colour / categories dialog is showing (by id), and which note the editor has (null = none).
    var menuFor by remember { mutableStateOf<String?>(null) }
    var colorFor by remember { mutableStateOf<String?>(null) }
    var categoriesFor by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    var choosingType by remember { mutableStateOf(false) }

    val filter: NoteFilter = NoteFilter.builtIn.firstOrNull { it.label == filterKey } ?: categories.firstOrNull { it == filterKey }?.let { NoteFilter.Category(it) } ?: NoteFilter.All
    val secretsTab = tab == Tab.SECRETS
    val pool = if (secretsTab) notes.filter { it.isSecret || it.locked } else notes
    val shown = visibleNotes(pool, filter, query)

    editor?.let { target ->
        NoteEditorHost(repo, target, labels, registerFlush, onClose = { editor = null })
        return
    }

    val openNote = { n: NoteTileModel -> editor = EditorTarget.Existing(n.id) }
    val card: @Composable (NoteTileModel, Int, Boolean) -> Unit = { n, i, wide ->
        NoteTile(
            n, position = i, wide = wide, onClick = { openNote(n) }, onLongClick = { menuFor = n.id },
            photo = { id -> PictureThumb(repo, id, null, 480, Modifier.fillMaxSize()) },
        )
    }
    val emptyText = if (details == null || shown.isNotEmpty()) null else when {
        query.isNotBlank() -> "No notes match \"${query.trim()}\"."
        secretsTab && pool.isEmpty() -> "Nothing secret yet. Tap + to add a recovery phrase, key, codes or a locked note."
        notes.isEmpty() -> "Your vault is empty. Tap + to write your first note."
        else -> "No notes in ${filter.label} yet."
    }
    val header: @Composable () -> Unit = {
        Column {
            if (secretsTab) {
                ScreenTitle("Secrets", onLock)
                SecretsNotice()
            } else {
                VaultHeader(onLock)
                if (notes.isNotEmpty()) VaultSummary(notes, lastBackupAt, showBackup = onBackup != null)
                if (notes.isNotEmpty() && lastBackupAt == 0L && onBackup != null) BackupNotice(onBackup)
                SearchField(query, { query = it })
            }
            Spacer(Modifier.height(6.dp))
            CategoryRow(
                categories = if (secretsTab) emptyList() else categories, selected = filter,
                onSelect = { filterKey = it.label }, onNew = if (secretsTab) null else ({ creating = true }),
                onLongPressCategory = { editing = it },
            )
            Spacer(Modifier.height(10.dp))
            emptyText?.let { Text(it, color = p.muted, modifier = Modifier.padding(24.dp)) }
        }
    }

    Box(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars)) {
        if (style == StashioStyle.DRAWER) LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 108.dp),
            // Negative spacing makes each folder slide up over the one above; later ones draw on top.
            verticalArrangement = Arrangement.spacedBy((-30).dp),
        ) {
            item(key = "header") { Box(Modifier.padding(bottom = 30.dp)) { header() } }
            itemsIndexed(shown, key = { _, n -> n.id }) { i, n ->
                NoteTile(n, position = i, modifier = Modifier.fillMaxWidth().padding(start = if (i % 2 == 0) 16.dp else 26.dp, end = if (i % 2 == 0) 26.dp else 16.dp), onClick = { openNote(n) }, onLongClick = { menuFor = n.id })
            }
        } else LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 108.dp),
            verticalItemSpacing = 10.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header", span = StaggeredGridItemSpan.FullLine) { Box(Modifier.bleed(20.dp)) { header() } }
            val pinned = shown.filter { it.pinned }
            val rest = shown.filterNot { it.pinned }
            // Cards group pinned notes under their own caption; the other styles keep one run.
            val groups = if (style == StashioStyle.CARDS && pinned.isNotEmpty()) listOf("Pinned" to pinned, "Others" to rest) else listOf(null to shown)
            groups.forEach { (caption, list) ->
                if (caption != null && list.isNotEmpty()) item(key = "caption-$caption", span = StaggeredGridItemSpan.FullLine) {
                    Text(caption, color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
                }
                itemsIndexed(list, key = { _, n -> n.id }, span = { i, n ->
                    if (style == StashioStyle.MOSAIC && n.pinned && i == 0) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane
                }) { i, n ->
                    card(n, i, style == StashioStyle.MOSAIC && n.pinned && i == 0)
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to p.bg.copy(alpha = 0f), 0.75f to p.bg)),
        ) { BottomBar(tab, onTab, onAdd = { choosingType = true }) }
    }

    if (choosingType) NewNoteSheet(onPick = { editor = EditorTarget.New(it); choosingType = false }, onDismiss = { choosingType = false })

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

    fun saveSoon(delayMs: Long) {
        saveJob?.cancel()
        saveJob = scope.launch { delay(delayMs); runCatching { persister.save(snap) } }
    }
    DisposableEffect(persister) {
        registerFlush { runCatching { persister.save(snap) } }
        onDispose { registerFlush(null) }
    }

    val startFields = remember(persister) { snap.fields }
    val noteInk = com.aevonex.stashio.ui.theme.NoteSwatches.resolve(snap.color, LocalPalette.current).second
    val actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        androidx.compose.foundation.layout.Box {
            EditorAction(Icons.Rounded.AttachFile, if (files.isEmpty()) "Attach" else "Files (${files.size})", noteInk) { showFiles = true }
            if (files.isNotEmpty()) Text(
                files.size.toString(), color = LocalPalette.current.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(8.dp)).background(LocalPalette.current.primary).padding(horizontal = 5.dp),
            )
        }
        androidx.compose.foundation.layout.Box {
            EditorAction(Icons.Rounded.MoreVert, "More", noteInk) { showMore = true }
            DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                DropdownMenuItem(text = { Text("Categories") }, onClick = { showMore = false; pickCategories = true })
                if (!inDecoy) DropdownMenuItem(text = { Text("Remind me") }, onClick = { showMore = false; showRemind = true })
                if (type == NoteType.TEXT) DropdownMenuItem(text = { Text("Earlier versions") }, onClick = { showMore = false; showHistory = true })
            }
        }
    }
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
        actions = actions,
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
        actions = actions,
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

/** Lets one item of a padded grid run the full width of the screen. */
private fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra * 2, maxWidth = constraints.maxWidth + extra * 2))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    val style = LocalStyle.current
    val shape = if (style == StashioStyle.TONAL) RoundedCornerShape(28.dp) else RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp).clip(shape).background(p.surface, shape).padding(horizontal = 16.dp, vertical = 13.dp),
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
private fun VaultHeader(onLock: () -> Unit) {
    val p = LocalPalette.current
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        MarkBadge(44)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(greeting, color = p.muted, fontSize = 12.sp)
            Text("Your vault", color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        BarIcon(Icons.Rounded.Lock, "Lock now", onLock)
    }
}

@Composable
private fun ScreenTitle(title: String, onLock: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = p.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        BarIcon(Icons.Rounded.Lock, "Lock now", onLock)
    }
}

@Composable
private fun SecretsNotice() {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).clip(CardShape).background(p.surface).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(Icons.Rounded.Shield, NoteType.RECOVERY_CODES.hue())
        Column(Modifier.padding(start = 12.dp)) {
            Text("All hidden", color = p.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("Never shown on the list or in search", color = p.muted, fontSize = 12.sp)
        }
    }
}

/** How much the vault holds, by kind, and whether any of it is backed up. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultSummary(notes: List<NoteTileModel>, lastBackupAt: Long, showBackup: Boolean) {
    val p = LocalPalette.current
    val kinds = listOf(
        Triple("Notes", NoteType.TEXT, notes.count { it.type == NoteType.TEXT }),
        Triple("Lists", NoteType.CHECKLIST, notes.count { it.type == NoteType.CHECKLIST }),
        Triple("Wallets", NoteType.WALLET_PASSPHRASE, notes.count { it.type == NoteType.WALLET_PASSPHRASE || it.type == NoteType.WALLET_PRIVATE_KEY }),
        Triple("Codes", NoteType.RECOVERY_CODES, notes.count { it.type == NoteType.RECOVERY_CODES }),
        Triple("Locked", NoteType.LOCKED_NOTE, notes.count { it.type == NoteType.LOCKED_NOTE }),
    ).filter { it.third > 0 }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f)) {
                Text(notes.size.toString(), color = p.ink, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.alignByBaseline())
                Text(if (notes.size == 1) " item" else " items", color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
            }
            if (showBackup) {
                val days = ((System.currentTimeMillis() - lastBackupAt) / 86_400_000L).coerceAtLeast(0)
                Text(
                    if (lastBackupAt == 0L) "Never backed up" else if (days == 0L) "Backed up today" else if (days == 1L) "Backed up yesterday" else "Backed up $days days ago",
                    color = if (lastBackupAt == 0L) p.warn else p.ok, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            kinds.forEach { (_, type, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(type.hue())) }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            kinds.forEach { (label, type, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(3.dp)).background(type.hue()))
                    Text(" $label $n", color = p.muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun BackupNotice(onBackup: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp).clip(RoundedCornerShape(16.dp)).background(p.snack)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Make your first backup", color = p.onSnack, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("A lost phone loses everything", color = p.onSnack.copy(alpha = 0.75f), fontSize = 12.sp)
        }
        Text(
            "Back up", color = p.onAcc, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.acc).clickable(role = Role.Button, onClick = onBackup).padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
internal fun CategoryNameDialog(
    title: String, initial: String, existing: List<String>, confirmLabel: String,
    onConfirm: (String) -> Unit, onDismiss: () -> Unit, ignore: String? = null, onDelete: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    // The cursor starts after the name, so typing adds to it.
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val text = field.text
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    var touched by remember { mutableStateOf(false) }
    val error = categoryNameError(text, existing, ignore)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.surface,
        title = { Text(title, color = p.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicTextField(
                    value = field, onValueChange = { touched = touched || it.text != field.text; field = it }, singleLine = true,
                    textStyle = TextStyle(color = p.ink, fontSize = 16.sp), cursorBrush = SolidColor(p.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).clip(RoundedCornerShape(12.dp)).background(p.bg).padding(14.dp),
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
