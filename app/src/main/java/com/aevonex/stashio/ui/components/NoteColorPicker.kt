// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.NoteSwatches

/** Nine round swatches: "Default" plus the eight note colours. Picking one applies it straight away. */
@Composable
fun NoteColorPicker(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val names = listOf("Default") + NoteSwatches.swatches(p.isDark).map { it.label }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("Note colour", color = p.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                (0 until NoteSwatches.COUNT).chunked(5).forEach { rowIndexes ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowIndexes.forEach { i ->
                            val (bg, ink) = NoteSwatches.resolve(i, p)
                            val selected = i == current
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(bg, CircleShape)
                                    .border(if (selected) 2.5.dp else 1.dp, if (selected) p.primary else p.muted.copy(alpha = 0.5f), CircleShape)
                                    .semantics { contentDescription = names[i] }
                                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(i) }),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = ink)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = p.primary) } },
    )
}
