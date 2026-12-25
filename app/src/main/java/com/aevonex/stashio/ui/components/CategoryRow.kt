// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.ui.home.NoteFilter
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.LocalStyle
import com.aevonex.stashio.ui.theme.StashioStyle

/**
 * All, Wallets, Codes, Locked, then the user's categories, then "New". A LazyRow, so it slides sideways
 * and the next chip peeks in from the right edge to show there is more.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CategoryRow(
    categories: List<String>,
    selected: NoteFilter,
    onSelect: (NoteFilter) -> Unit,
    onNew: (() -> Unit)?,
    onLongPressCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filters = NoteFilter.builtIn + categories.map { NoteFilter.Category(it) }
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(filters, key = { it.label.lowercase() }) { f ->
            Chip(
                label = f.label, selected = f == selected,
                onClick = { onSelect(f) },
                onLongClick = if (f is NoteFilter.Category) ({ onLongPressCategory(f.name) }) else null,
            )
        }
        if (onNew != null) item(key = "new") {
            Row(
                Modifier.chipLook(false).combinedClickable(onClick = onNew).semantics { contentDescription = "New category"; role = Role.Button }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = LocalPalette.current.muted, modifier = Modifier.padding(end = 4.dp).heightIn(max = 16.dp))
                Text("New", color = LocalPalette.current.muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Modifier.chipLook(selected: Boolean): Modifier {
    val p = LocalPalette.current
    val style = LocalStyle.current
    val shape = when (style) {
        StashioStyle.CARDS -> RoundedCornerShape(12.dp)
        StashioStyle.TONAL -> RoundedCornerShape(10.dp)
        StashioStyle.MOSAIC -> RoundedCornerShape(16.dp)
        else -> RoundedCornerShape(50)
    }
    var m = this.clip(shape).background(if (selected) p.primary else p.surface, shape)
    if (!selected && (style == StashioStyle.SCRAPBOOK || style == StashioStyle.TONAL)) {
        m = m.border(if (style == StashioStyle.SCRAPBOOK) 2.dp else 1.dp, if (style == StashioStyle.SCRAPBOOK) p.line else p.muted.copy(alpha = 0.5f), shape)
    }
    return m
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val p = LocalPalette.current
    Text(
        label,
        color = if (selected) p.onPrimary else p.ink,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier.chipLook(selected)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { role = Role.Tab; this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}
