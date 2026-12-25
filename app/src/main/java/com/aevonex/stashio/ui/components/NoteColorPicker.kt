// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.NoteSwatches

/** "Default" plus the nine pastel note colours, named, in a bottom sheet. Picking one applies it straight away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteColorPicker(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val names = listOf("Default") + NoteSwatches.swatches(p.isDark).map { it.label }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.bg, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text("Note colour", color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Changes this note only.", color = p.muted, fontSize = 13.sp)
            }
            (0 until NoteSwatches.COUNT).chunked(5).forEach { rowIndexes ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    rowIndexes.forEach { i ->
                        val (bg, ink) = NoteSwatches.resolve(i, p)
                        val selected = i == current
                        Column(
                            Modifier.width(60.dp).selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(i) }),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val shape = RoundedCornerShape(17.dp)
                            Box(
                                Modifier.size(52.dp).clip(shape).background(bg)
                                    .border(if (selected) 3.dp else 1.dp, if (selected) p.primary else p.muted.copy(alpha = 0.3f), shape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = ink)
                            }
                            Text(names[i], color = p.muted, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
