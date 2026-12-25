// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.LocalStyle
import com.aevonex.stashio.ui.theme.NoteSwatches
import com.aevonex.stashio.ui.theme.StashioStyle

/** A big count shown on a tile: "12" over "words, hidden". Derived from the note, never typed in. */
data class Figure(val big: String, val small: String)

data class ChecklistLine(val text: String, val done: Boolean)

/** What a tile needs. Built from a real note by a mapper, or from sample data in the appearance preview. */
data class NoteTileModel(
    val id: String,
    val title: String,
    val type: NoteType,
    val color: Int,
    val pinned: Boolean,
    val locked: Boolean,
    val categories: List<String>,
    /** Plain-text preview. Empty for secret notes, which never show content on the list. */
    val preview: String,
    val checklist: List<ChecklistLine> = emptyList(),
    val figure: Figure? = null,
    /** How many files the note holds, and the first of them that is a picture. */
    val files: Int = 0,
    val photo: String? = null,
) {
    val isSecret get() = type == NoteType.WALLET_PASSPHRASE || type == NoteType.WALLET_PRIVATE_KEY || type == NoteType.RECOVERY_CODES
}

private fun tileShape(style: StashioStyle, position: Int) = when (style) {
    StashioStyle.CARDS -> RoundedCornerShape(20.dp)
    StashioStyle.SCRAPBOOK ->
        if (position % 2 == 0) RoundedCornerShape(30.dp, 10.dp, 30.dp, 10.dp) else RoundedCornerShape(10.dp, 30.dp, 10.dp, 30.dp)
    StashioStyle.MOSAIC -> RoundedCornerShape(26.dp)
    StashioStyle.TONAL -> RoundedCornerShape(16.dp)
    StashioStyle.PEBBLE -> RoundedCornerShape(32.dp)
    // Square bottom: the next folder in the stack slides up over it.
    StashioStyle.DRAWER -> RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomEnd = 0.dp, bottomStart = 0.dp)
}

/** One line of what is inside, for styles that show a single line. */
fun NoteTileModel.summary(): String = figure?.let { "${it.big} ${it.small}" } ?: preview

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteTile(
    note: NoteTileModel,
    position: Int,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /** Draws the note's first picture across the top of a card. Only the Cards style shows one. */
    photo: (@Composable (String) -> Unit)? = null,
) {
    val style = LocalStyle.current
    val palette = LocalPalette.current
    val (bg, ink) = NoteSwatches.resolve(note.color, palette)
    val secondary = ink.copy(alpha = NoteSwatches.SECONDARY_ALPHA)
    val shape = tileShape(style, position)

    var m = modifier
    if (style == StashioStyle.SCRAPBOOK) {
        m = m.graphicsLayer { rotationZ = if (position % 2 == 0) -1f else 1.2f }
    }
    m = m.clip(shape).background(bg, shape)
    if (style == StashioStyle.SCRAPBOOK) m = m.border(2.dp, palette.line, shape)
    if (style == StashioStyle.PEBBLE) m = m.drawBehind { drawTileShape(position, ink.copy(alpha = 0.13f)) }
    if (onClick != null || onLongClick != null) m = m.combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongClick)

    if (style == StashioStyle.CARDS) {
        CardBody(note, ink, m, photo)
        return
    }

    val inset = when (style) {
        StashioStyle.TONAL -> PaddingValues(14.dp)
        // Extra room at the foot: the next folder covers the bottom 30dp of this one.
        StashioStyle.DRAWER -> PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 42.dp)
        else -> PaddingValues(16.dp)
    }
    Column(m.padding(inset), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val figure = note.figure
        when (style) {
            StashioStyle.DRAWER -> {
                Text(note.title, color = ink, fontSize = 21.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = note.summary()
                if (line.isNotEmpty()) Text(line, color = secondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            StashioStyle.MOSAIC, StashioStyle.PEBBLE -> {
                Text(
                    note.title, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    fontSize = if (style == StashioStyle.PEBBLE) 17.sp else 13.5.sp,
                    fontWeight = if (style == StashioStyle.PEBBLE) FontWeight.ExtraBold else FontWeight.SemiBold,
                    lineHeight = if (style == StashioStyle.PEBBLE) 18.sp else 17.sp,
                    modifier = Modifier.padding(end = if (style == StashioStyle.PEBBLE) 28.dp else 0.dp),
                )
                Spacer(Modifier.heightIn(min = if (wide) 10.dp else 18.dp))
                if (figure != null) {
                    Text(figure.big, color = ink, fontSize = if (wide) 48.sp else 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp, lineHeight = if (wide) 50.sp else 34.sp)
                    Text(figure.small, color = secondary, fontSize = 12.sp)
                } else if (note.preview.isNotEmpty()) {
                    Text(note.preview, color = secondary, fontSize = 12.5.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            else -> {
                Text(note.title, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
                TileBody(note, ink, secondary)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                note.categories.firstOrNull() ?: note.type.label(), color = secondary, fontSize = 11.5.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            if (note.isSecret || note.locked) {
                Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = secondary, modifier = Modifier.size(13.dp))
            }
        }
    }
}

/** A Keep-like card: the picture if there is one, the title, then what is inside. Secrets show only a count. */
@Composable
private fun CardBody(note: NoteTileModel, ink: Color, modifier: Modifier, photo: (@Composable (String) -> Unit)?) {
    val soft = ink.copy(alpha = NoteSwatches.SECONDARY_ALPHA)
    Column(modifier.fillMaxWidth()) {
        if (note.photo != null && photo != null) Box(Modifier.fillMaxWidth().height(104.dp)) { photo(note.photo) }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(note.title, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val figure = note.figure
            when {
                note.isSecret && figure != null -> Column {
                    Text(figure.big, color = ink, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 33.sp)
                    Text(figure.small, color = soft, fontSize = 12.sp)
                }
                note.isSecret || note.locked -> Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(1f, 0.78f, 0.52f).forEach { w ->
                        Box(Modifier.fillMaxWidth(w).height(9.dp).clip(RoundedCornerShape(5.dp)).background(ink.copy(alpha = 0.16f)))
                    }
                }
                note.checklist.isNotEmpty() -> {
                    // Open items first: they are what the list is for.
                    val ordered = note.checklist.sortedBy { it.done }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        ordered.take(3).forEach { line ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    Modifier.size(14.dp).clip(RoundedCornerShape(4.dp))
                                        .background(if (line.done) soft else Color.Transparent)
                                        .border(1.5.dp, soft, RoundedCornerShape(4.dp)),
                                )
                                Text(
                                    line.text, color = if (line.done) soft else ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    textDecoration = if (line.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                )
                            }
                        }
                        if (ordered.size > 3) Text("+${ordered.size - 3} more", color = soft, fontSize = 12.sp)
                    }
                }
                note.preview.isNotEmpty() -> Text(note.preview, color = soft, fontSize = 13.sp, lineHeight = 19.sp, maxLines = 7, overflow = TextOverflow.Ellipsis)
            }
            val category = note.categories.firstOrNull()
            val hidden = note.isSecret || note.locked
            if (category != null || hidden || note.files > 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f)) {
                    if (category != null) Text(
                        category, color = ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(ink.copy(alpha = 0.08f)).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                if (note.files > 0) {
                    Icon(Icons.Filled.AttachFile, contentDescription = "Files", tint = soft, modifier = Modifier.size(13.dp))
                    Text(note.files.toString(), color = soft, fontSize = 11.sp)
                }
                if (hidden) Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = soft, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
private fun TileBody(note: NoteTileModel, ink: Color, secondary: Color) {
    when {
        note.isSecret -> Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(vertical = 2.dp)) {
            // Secrets never preview on the list: three soft bars say "there is something here, hidden".
            listOf(1f, 0.78f, 0.5f).forEach { w ->
                Box(Modifier.fillMaxWidth(w).height(8.dp).clip(RoundedCornerShape(4.dp)).background(ink.copy(alpha = 0.22f)))
            }
        }
        note.checklist.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            note.checklist.take(4).forEach { line ->
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(
                        Modifier.size(12.dp).border(1.5.dp, secondary, RoundedCornerShape(3.dp))
                            .background(if (line.done) secondary else Color.Transparent, RoundedCornerShape(3.dp)),
                    )
                    Text(
                        line.text, color = if (line.done) secondary.copy(alpha = 0.7f) else ink, fontSize = 12.5.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (line.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    )
                }
            }
        }
        note.preview.isNotEmpty() -> Text(note.preview, color = secondary, fontSize = 12.5.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

fun NoteType.label() = when (this) {
    NoteType.TEXT -> "Note"
    NoteType.CHECKLIST -> "List"
    NoteType.WALLET_PASSPHRASE -> "Wallet"
    NoteType.WALLET_PRIVATE_KEY -> "Wallet"
    NoteType.RECOVERY_CODES -> "Codes"
    NoteType.LOCKED_NOTE -> "Locked"
}

/** The Shape-tiles mark: six different shapes, chosen by position so neighbouring tiles differ. */
private fun DrawScope.drawTileShape(position: Int, color: Color) {
    val w = size.width
    when (position % 6) {
        0 -> { // arch, rising from the bottom edge
            val aw = 62.dp.toPx(); val ah = 64.dp.toPx()
            val p = Path().apply {
                addRoundRect(RoundRect(w - aw - 14.dp.toPx(), size.height - ah + 6.dp.toPx(), w - 14.dp.toPx(), size.height + 6.dp.toPx(), CornerRadius(aw / 2), CornerRadius(aw / 2), CornerRadius.Zero, CornerRadius.Zero))
            }
            drawPath(p, color)
        }
        1 -> drawCircle(color, radius = 40.dp.toPx(), center = Offset(w + 4.dp.toPx(), 4.dp.toPx()))
        2 -> { // quarter disc in the corner
            val r = 78.dp.toPx()
            drawArc(color, 90f, 90f, true, Offset(w - r, -r), Size(r * 2, r * 2))
        }
        3 -> rotate(18f, Offset(w - 20.dp.toPx(), 22.dp.toPx())) {
            drawRoundRect(color, Offset(w - 52.dp.toPx(), -6.dp.toPx()), Size(64.dp.toPx(), 64.dp.toPx()), CornerRadius(20.dp.toPx()))
        }
        4 -> drawRoundRect(color, Offset(w - 52.dp.toPx(), -22.dp.toPx()), Size(70.dp.toPx(), 70.dp.toPx()), CornerRadius(35.dp.toPx(), 35.dp.toPx()))
        else -> rotate(-30f, Offset(w - 34.dp.toPx(), 22.dp.toPx())) {
            drawRoundRect(color, Offset(w - 80.dp.toPx(), 4.dp.toPx()), Size(90.dp.toPx(), 38.dp.toPx()), CornerRadius(19.dp.toPx()))
        }
    }
}
