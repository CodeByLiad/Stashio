// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.ui.theme.LocalPalette
import kotlinx.coroutines.flow.drop
import com.aevonex.stashio.ui.theme.NoteSwatches

/**
 * Edit one text note. The note's own colour is the page, so what you edit looks like the card you will see.
 * [onChange] is called with the title and the body (stored Markdown) after every edit, so the host can save as the
 * user types; [onClose] is called when the user goes back, with the final content.
 */
@Composable
fun NoteEditorScreen(
    initialTitle: String,
    initialMarkdown: String,
    color: Int,
    onChange: (title: String, markdown: String) -> Unit,
    onClose: (title: String, markdown: String) -> Unit,
    onColorClick: () -> Unit,
    onCategoriesClick: () -> Unit,
) {
    val p = LocalPalette.current
    val (bg, ink) = NoteSwatches.resolve(color, p)
    var title by remember { mutableStateOf(initialTitle) }
    val state = rememberRichEditorState(initialMarkdown)
    val latestOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(state) { snapshotFlow { title to state.markdown }.drop(1).collect { (t, m) -> latestOnChange(t, m) } }
    BackHandler { onClose(title.trim(), state.markdown) }

    Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onClose(title.trim(), state.markdown) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Save and go back", tint = ink)
            }
            Text("", Modifier.weight(1f))
            TextButton(onClick = onCategoriesClick) { Text("Categories", color = ink) }
            TextButton(onClick = onColorClick) { Text("Colour", color = ink) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            BasicTextField(
                value = title, onValueChange = { title = it.replace("\n", " ") },
                textStyle = TextStyle(color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold),
                cursorBrush = SolidColor(ink), singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                decorationBox = { inner ->
                    if (title.isEmpty()) Text("Title", color = ink.copy(alpha = 0.55f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    inner()
                },
            )
            RichTextField(state, ink = ink, cursor = ink)
        }
        FormatToolbar(
            state, bg = bg, ink = ink, accent = p.primary, onAccent = p.onPrimary,
            modifier = Modifier.windowInsetsPadding(WindowInsets.ime),
        )
    }
}
