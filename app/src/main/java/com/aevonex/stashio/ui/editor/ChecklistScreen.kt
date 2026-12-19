// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.data.ChecklistInput
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.NoteSwatches
import kotlinx.coroutines.flow.drop

private class Row(val id: Long, text: String, checked: Boolean) {
    var text by mutableStateOf(text)
    var checked by mutableStateOf(checked)
}

/** A list of items with check boxes. Enter adds the next item; blank items are dropped when saving. */
@Composable
fun ChecklistScreen(
    initialTitle: String, initialItems: List<ChecklistInput>, color: Int,
    onChange: (title: String, items: List<ChecklistInput>) -> Unit,
    onClose: (title: String, items: List<ChecklistInput>) -> Unit,
    onColorClick: () -> Unit, onCategoriesClick: () -> Unit,
) {
    val p = LocalPalette.current
    val (bg, ink) = NoteSwatches.resolve(color, p)
    var title by remember { mutableStateOf(initialTitle) }
    var nextId by remember { mutableStateOf(0L) }
    val rows = remember { mutableStateListOf<Row>().apply { initialItems.forEach { add(Row(nextId++, it.text, it.checked)) } } }
    var focusId by remember { mutableStateOf(-2L) }
    val titleFocus = remember { FocusRequester() }
    val isNew = remember { initialItems.isEmpty() && initialTitle.isEmpty() }
    if (rows.isEmpty()) rows.add(Row(nextId++, "", false))
    LaunchedEffect(Unit) { if (isNew) titleFocus.requestFocus() }

    fun items() = rows.filter { it.text.isNotBlank() }.map { ChecklistInput(it.text.trim(), it.checked) }
    fun addAfter(index: Int) { val r = Row(nextId++, "", false); rows.add(index + 1, r); focusId = r.id }

    val latest by rememberUpdatedState(onChange)
    LaunchedEffect(Unit) { snapshotFlow { title to items() }.drop(1).collect { (t, i) -> latest(t, i) } }
    BackHandler { onClose(title.trim(), items()) }

    Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onClose(title.trim(), items()) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Save and go back", tint = ink) }
            Text("", Modifier.weight(1f))
            TextButton(onClick = onCategoriesClick) { Text("Categories", color = ink) }
            TextButton(onClick = onColorClick) { Text("Colour", color = ink) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).windowInsetsPadding(WindowInsets.ime)) {
            BasicTextField(
                value = title, onValueChange = { title = it.replace("\n", " ") },
                textStyle = TextStyle(color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold), cursorBrush = SolidColor(ink), singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).padding(start = 8.dp, bottom = 12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { focusId = rows.first().id }),
                decorationBox = { inner -> if (title.isEmpty()) Text("Title", color = ink.copy(alpha = 0.55f), fontSize = 24.sp, fontWeight = FontWeight.Bold); inner() },
            )
            rows.forEachIndexed { i, r ->
                androidx.compose.runtime.key(r.id) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(focusId) { if (focusId == r.id) { focus.requestFocus(); focusId = -2L } }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(r.checked, { r.checked = it }, colors = CheckboxDefaults.colors(checkedColor = ink, checkmarkColor = bg, uncheckedColor = ink.copy(alpha = 0.7f)))
                        BasicTextField(
                            value = r.text, onValueChange = { r.text = it.replace("\n", " ") },
                            textStyle = TextStyle(color = if (r.checked) ink.copy(alpha = 0.55f) else ink, fontSize = 17.sp, textDecoration = if (r.checked) TextDecoration.LineThrough else null),
                            cursorBrush = SolidColor(ink), singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { if (r.text.isNotBlank()) addAfter(i) }),
                            modifier = Modifier.weight(1f).focusRequester(focus).padding(vertical = 10.dp),
                        )
                        IconButton(onClick = { rows.remove(r); if (rows.isEmpty()) { val n = Row(nextId++, "", false); rows.add(n) } }) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove item", tint = ink.copy(alpha = 0.6f))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { addAfter(rows.lastIndex) }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = ink.copy(alpha = 0.7f))
                Text("Add item", color = ink.copy(alpha = 0.7f), fontSize = 17.sp, modifier = Modifier.padding(start = 16.dp))
            }
            androidx.compose.foundation.layout.Spacer(Modifier.heightIn(min = 48.dp))
        }
    }
}
