// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.draw.clip
import com.aevonex.stashio.ui.components.CardShape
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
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
        EditorBar("Save and go back", ink, { onClose(title.trim(), items()) }) {
            actions()
            EditorAction(Icons.Rounded.Palette, "Colour", ink, onColorClick)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).windowInsetsPadding(WindowInsets.ime)) {
            BasicTextField(
                value = title, onValueChange = { title = it.replace("\n", " ") },
                textStyle = TextStyle(color = ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold), cursorBrush = SolidColor(ink), singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).padding(start = 8.dp, bottom = 12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { focusId = rows.first().id }),
                decorationBox = { inner -> if (title.isEmpty()) Text("Title", color = ink.copy(alpha = 0.55f), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold); inner() },
            )
            val total = items().size
            val done = items().count { it.checked }
            if (total > 0) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(ink.copy(alpha = 0.12f))) {
                    Box(Modifier.fillMaxWidth(done.toFloat() / total).fillMaxHeight().background(p.ok))
                }
                Text("$done of $total done", color = ink.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 12.dp))
            }

            @Composable
            fun ItemRow(r: Row) {
                androidx.compose.runtime.key(r.id) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(focusId) { if (focusId == r.id) { focus.requestFocus(); focusId = -2L } }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(r.checked, { r.checked = it }, colors = CheckboxDefaults.colors(checkedColor = p.primary, checkmarkColor = p.onPrimary, uncheckedColor = ink.copy(alpha = 0.6f)))
                        BasicTextField(
                            value = r.text, onValueChange = { r.text = it.replace("\n", " ") },
                            textStyle = TextStyle(color = if (r.checked) ink.copy(alpha = 0.6f) else ink, fontSize = 16.sp, textDecoration = if (r.checked) TextDecoration.LineThrough else null),
                            cursorBrush = SolidColor(ink), singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { if (r.text.isNotBlank()) addAfter(rows.indexOf(r)) }),
                            modifier = Modifier.weight(1f).focusRequester(focus).padding(vertical = 10.dp),
                            decorationBox = { inner -> if (r.text.isEmpty()) Text("List item", color = ink.copy(alpha = 0.55f), fontSize = 16.sp); inner() },
                        )
                        IconButton(onClick = { rows.remove(r); if (rows.isEmpty()) { val n = Row(nextId++, "", false); rows.add(n) } }) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove item", tint = ink.copy(alpha = 0.6f))
                        }
                    }
                }
            }
            val card = Modifier.fillMaxWidth().clip(CardShape).background(p.surface.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 8.dp)
            // Open items on top, finished ones in their own card underneath. The stored order does not change.
            Column(card) {
                rows.filter { !it.checked }.forEach { ItemRow(it) }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { addAfter(rows.lastIndex) }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = p.primary)
                    Text("Add item", color = p.primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp))
                }
            }
            val finished = rows.filter { it.checked }
            if (finished.isNotEmpty()) {
                Text("Done", color = ink.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 8.dp))
                Column(card) { finished.forEach { ItemRow(it) } }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.heightIn(min = 48.dp))
        }
    }
}
