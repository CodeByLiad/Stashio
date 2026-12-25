// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import com.aevonex.stashio.ui.components.CardShape
import com.aevonex.stashio.ui.components.SmallShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.richtext.EditHistory
import com.aevonex.stashio.richtext.EditKind
import com.aevonex.stashio.richtext.InlineStyle
import com.aevonex.stashio.richtext.LineType
import com.aevonex.stashio.richtext.RichDoc

/**
 * Editing state for one rich text body. The text field holds the plain text; [RichDoc] holds the styles, and a
 * [VisualTransformation] paints them, so the keyboard, selection and IME composing all behave like a normal field.
 */
@Stable
class RichEditorState(initial: RichDoc) {
    var doc by mutableStateOf(initial)
        private set
    var value by mutableStateOf(TextFieldValue(initial.text))
        private set

    /** Styles chosen with the caret collapsed ("bold on, then type"); null means follow the text before the caret. */
    var typing by mutableStateOf<Set<InlineStyle>?>(null)
        private set

    val markdown: String get() = doc.toMarkdown()

    private data class Snapshot(val doc: RichDoc, val selection: TextRange)
    private val history = EditHistory<Snapshot>()

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private fun remember(kind: EditKind? = null) {
        history.record(Snapshot(doc, value.selection), kind)
        refreshHistory()
    }

    private fun refreshHistory() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    fun undo() = restore(history.undo(Snapshot(doc, value.selection)))

    fun redo() = restore(history.redo(Snapshot(doc, value.selection)))

    private fun restore(s: Snapshot?) {
        if (s == null) return
        doc = s.doc
        value = TextFieldValue(s.doc.text, s.selection)
        typing = null
        refreshHistory()
    }

    val selection get() = value.selection

    fun onValueChange(new: TextFieldValue) {
        val old = value
        if (new.text == doc.text) {
            if (new.selection != old.selection) {
                typing = null
                history.breakRun()
            }
            value = new
            return
        }
        val at = minOf(old.selection.start, old.selection.end)
        val inherit = typing ?: doc.stylesBefore(at)
        val edit = doc.applyTextChange(new.text, new.selection.end, inherit)
        remember(EditHistory.kindOf(doc.text, edit.doc.text, edit.selEnd))
        doc = edit.doc
        typing = null
        // Keep the keyboard's composing region unless we rewrote the text (list marker, renumbering).
        val same = edit.doc.text == new.text
        value = TextFieldValue(edit.doc.text, TextRange(edit.selStart, edit.selEnd), if (same) new.composition else null)
    }

    fun isActive(style: InlineStyle): Boolean {
        val s = selection
        return if (s.collapsed) (typing ?: doc.stylesBefore(s.start)).contains(style)
        else doc.isCovered(style, s.min, s.max)
    }

    fun toggle(style: InlineStyle) {
        val s = selection
        if (s.collapsed) {
            val now = typing ?: doc.stylesBefore(s.start)
            typing = if (style in now) now - style else now + style
        } else {
            remember()
            doc = doc.toggleInline(style, s.min, s.max)
        }
    }

    fun lineType(): LineType = doc.lineType(doc.lineOf(selection.min))

    /** The text size of the line holding the caret: a heading level, or BODY for normal text (lists included). */
    fun textSize(): LineType = lineType().takeIf { it == LineType.H1 || it == LineType.H2 || it == LineType.H3 } ?: LineType.BODY

    fun setLine(type: LineType) {
        val e = if (type == LineType.BODY) doc.clearHeadings(selection.start, selection.end) else doc.setLineType(type, selection.start, selection.end)
        if (e.doc.toMarkdown() != doc.toMarkdown()) remember()
        doc = e.doc
        value = TextFieldValue(e.doc.text, TextRange(e.selStart, e.selEnd))
        typing = null
    }
}

@Composable
fun rememberRichEditorState(markdown: String): RichEditorState = remember { RichEditorState(RichDoc.fromMarkdown(markdown)) }

private class RichTransformation(private val doc: RichDoc) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        // The text can briefly differ from the document (one frame during an edit): paint nothing then.
        if (text.text != doc.text) return TransformedText(text, OffsetMapping.Identity)
        val out = AnnotatedString.Builder(text.text)
        for (s in doc.spans) {
            out.addStyle(
                when (s.style) {
                    InlineStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                    InlineStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                    InlineStyle.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                }, s.start, s.end,
            )
        }
        for (line in 0 until doc.lineCount) {
            val size = when (doc.lineType(line)) { LineType.H1 -> 28.sp; LineType.H2 -> 23.sp; LineType.H3 -> 19.sp; else -> continue }
            out.addStyle(SpanStyle(fontSize = size, fontWeight = FontWeight.Bold), doc.lineStart(line), doc.lineEnd(line))
        }
        return TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
fun RichTextField(state: RichEditorState, ink: Color, cursor: Color, modifier: Modifier = Modifier, placeholder: String = "Note") {
    val doc = state.doc
    val transformation = remember(doc) { RichTransformation(doc) }
    // A fixed line height applies to every line, so it would squash headings: let the font decide once there is one.
    val headings = (0 until doc.lineCount).any { doc.lineType(it).let { t -> t == LineType.H1 || t == LineType.H2 || t == LineType.H3 } }
    Box(modifier) {
        BasicTextField(
            value = state.value,
            onValueChange = state::onValueChange,
            textStyle = TextStyle(color = ink, fontSize = 17.sp, lineHeight = if (headings) TextUnit.Unspecified else 25.sp),
            cursorBrush = SolidColor(cursor),
            visualTransformation = transformation,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 200.dp),
        )
        if (state.value.text.isEmpty()) Text(placeholder, color = ink.copy(alpha = 0.55f), fontSize = 17.sp)
    }
}

/**
 * Two floating rows: the text size (Normal, H1, H2, H3) and, under it, the styles and lists.
 * Each button shows its state and is announced as a toggle.
 */
@Composable
fun FormatToolbar(state: RichEditorState, bg: Color, ink: Color, accent: Color, onAccent: Color, modifier: Modifier = Modifier) {
    val line = state.lineType()
    val size = state.textSize()
    Column(
        modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).shadow(8.dp, CardShape).clip(CardShape).background(bg).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(LineType.BODY to "Normal", LineType.H1 to "H1", LineType.H2 to "H2", LineType.H3 to "H3").forEach { (type, label) ->
                val description = if (type == LineType.BODY) "Normal text" else "Heading ${label.last()}"
                FormatButton(label, description, size == type, ink, accent, onAccent, FontWeight.Bold, modifier = Modifier.weight(if (type == LineType.BODY) 1.6f else 1f)) { state.setLine(type) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val w = Modifier.weight(1f)
            FormatButton("B", "Bold", state.isActive(InlineStyle.BOLD), ink, accent, onAccent, FontWeight.Bold, modifier = w) { state.toggle(InlineStyle.BOLD) }
            FormatButton("I", "Italic", state.isActive(InlineStyle.ITALIC), ink, accent, onAccent, italic = true, modifier = w) { state.toggle(InlineStyle.ITALIC) }
            FormatButton("S", "Strikethrough", state.isActive(InlineStyle.STRIKE), ink, accent, onAccent, strike = true, modifier = w) { state.toggle(InlineStyle.STRIKE) }
            FormatButton("•", "Bulleted list", line == LineType.BULLET, ink, accent, onAccent, modifier = w) { state.setLine(LineType.BULLET) }
            FormatButton("1.", "Numbered list", line == LineType.NUMBERED, ink, accent, onAccent, modifier = w) { state.setLine(LineType.NUMBERED) }
        }
    }
}

@Composable
private fun FormatButton(
    label: String, description: String, active: Boolean, ink: Color, accent: Color, onAccent: Color,
    weight: FontWeight = FontWeight.Medium, italic: Boolean = false, strike: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Box(
        modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(SmallShape)
            .background(if (active) accent else Color.Transparent)
            .semantics { contentDescription = description; role = Role.Checkbox; selected = active }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (active) onAccent else ink, fontSize = 16.sp, fontWeight = weight,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = if (strike) TextDecoration.LineThrough else TextDecoration.None,
        )
    }
}
