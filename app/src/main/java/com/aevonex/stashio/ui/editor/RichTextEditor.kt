// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    val selection get() = value.selection

    fun onValueChange(new: TextFieldValue) {
        val old = value
        if (new.text == doc.text) {
            if (new.selection != old.selection) typing = null
            value = new
            return
        }
        val at = minOf(old.selection.start, old.selection.end)
        val inherit = typing ?: doc.stylesBefore(at)
        val edit = doc.applyTextChange(new.text, new.selection.end, inherit)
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
            doc = doc.toggleInline(style, s.min, s.max)
        }
    }

    fun lineType(): LineType = doc.lineType(doc.lineOf(selection.min))

    fun setLine(type: LineType) {
        val e = doc.setLineType(type, selection.start, selection.end)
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
            val size = when (doc.lineType(line)) { LineType.H1 -> 26.sp; LineType.H2 -> 21.sp; else -> continue }
            out.addStyle(SpanStyle(fontSize = size, fontWeight = FontWeight.Bold), doc.lineStart(line), doc.lineEnd(line))
        }
        return TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
fun RichTextField(state: RichEditorState, ink: Color, cursor: Color, modifier: Modifier = Modifier, placeholder: String = "Note") {
    val doc = state.doc
    val transformation = remember(doc) { RichTransformation(doc) }
    Box(modifier) {
        BasicTextField(
            value = state.value,
            onValueChange = state::onValueChange,
            textStyle = TextStyle(color = ink, fontSize = 17.sp, lineHeight = 25.sp),
            cursorBrush = SolidColor(cursor),
            visualTransformation = transformation,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 200.dp),
        )
        if (state.value.text.isEmpty()) Text(placeholder, color = ink.copy(alpha = 0.55f), fontSize = 17.sp)
    }
}

/** One scrolling row of formatting buttons. Each shows its state and is announced as a toggle. */
@Composable
fun FormatToolbar(state: RichEditorState, bg: Color, ink: Color, accent: Color, onAccent: Color, modifier: Modifier = Modifier) {
    val line = state.lineType()
    Row(
        modifier.fillMaxWidth().background(bg).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        FormatButton("B", "Bold", state.isActive(InlineStyle.BOLD), ink, accent, onAccent, FontWeight.Bold) { state.toggle(InlineStyle.BOLD) }
        FormatButton("I", "Italic", state.isActive(InlineStyle.ITALIC), ink, accent, onAccent, italic = true) { state.toggle(InlineStyle.ITALIC) }
        FormatButton("S", "Strikethrough", state.isActive(InlineStyle.STRIKE), ink, accent, onAccent, strike = true) { state.toggle(InlineStyle.STRIKE) }
        FormatButton("H1", "Large heading", line == LineType.H1, ink, accent, onAccent, FontWeight.Bold) { state.setLine(LineType.H1) }
        FormatButton("H2", "Small heading", line == LineType.H2, ink, accent, onAccent, FontWeight.Bold) { state.setLine(LineType.H2) }
        FormatButton("•", "Bulleted list", line == LineType.BULLET, ink, accent, onAccent) { state.setLine(LineType.BULLET) }
        FormatButton("1.", "Numbered list", line == LineType.NUMBERED, ink, accent, onAccent) { state.setLine(LineType.NUMBERED) }
    }
}

@Composable
private fun FormatButton(
    label: String, description: String, active: Boolean, ink: Color, accent: Color, onAccent: Color,
    weight: FontWeight = FontWeight.Medium, italic: Boolean = false, strike: Boolean = false, onClick: () -> Unit,
) {
    Box(
        Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .background(if (active) accent else Color.Transparent, RoundedCornerShape(12.dp))
            .semantics { contentDescription = description; role = Role.Checkbox; selected = active }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (active) onAccent else ink, fontSize = 17.sp, fontWeight = weight,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = if (strike) TextDecoration.LineThrough else TextDecoration.None,
        )
    }
}
