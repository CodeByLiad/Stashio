// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.ui.graphics.Color
import com.aevonex.stashio.ui.components.BarIcon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    /** Attach and More, supplied by the host, which owns their dialogs. */
    actions: @Composable RowScope.() -> Unit = {},
) {
    val p = LocalPalette.current
    val (bg, ink) = NoteSwatches.resolve(color, p)
    var title by remember { mutableStateOf(initialTitle) }
    val state = rememberRichEditorState(initialMarkdown)
    val latestOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(state) { snapshotFlow { title to state.markdown }.drop(1).collect { (t, m) -> latestOnChange(t, m) } }
    BackHandler { onClose(title.trim(), state.markdown) }

    Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.systemBars)) {
        EditorBar(
            "Save and go back", ink, { onClose(title.trim(), state.markdown) },
            leading = {
                BarIcon(Icons.AutoMirrored.Rounded.Undo, "Undo", state::undo, tint = ink, container = Color.Transparent, enabled = state.canUndo)
                BarIcon(Icons.AutoMirrored.Rounded.Redo, "Redo", state::redo, tint = ink, container = Color.Transparent, enabled = state.canRedo)
            },
        ) {
            actions()
            EditorAction(Icons.Rounded.Palette, "Colour", ink, onColorClick)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            BasicTextField(
                value = title, onValueChange = { title = it.replace("\n", " ") },
                textStyle = TextStyle(color = ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold),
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
            state, bg = p.surface, ink = p.ink, accent = p.primary, onAccent = p.onPrimary,
            modifier = Modifier.windowInsetsPadding(WindowInsets.ime),
        )
    }
}
