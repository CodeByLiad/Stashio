// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.data.LabelEntity
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.ui.theme.LocalPalette

/** Tick the categories a note belongs to. Each tick applies straight away. */
@Composable
fun NoteCategoriesDialog(labels: List<LabelEntity>, selected: Set<String>, onToggle: (LabelEntity, Boolean) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.surface,
        title = { Text("Categories", color = p.ink) },
        text = {
            if (labels.isEmpty()) Text("No categories yet. Use New on the Home screen to make one.", color = p.muted)
            else Column(Modifier.heightIn(max = 360.dp)) {
                labels.forEach { l ->
                    val on = l.id in selected
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox, onValueChange = { onToggle(l, it) }),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = p.primary, checkmarkColor = p.onPrimary, uncheckedColor = p.muted))
                        Text(l.name, color = p.ink, fontSize = 16.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = p.primary) } },
    )
}

/** What a long press on a note offers. */
@Composable
fun NoteActionsDialog(
    title: String, pinned: Boolean,
    onPin: () -> Unit, onColour: () -> Unit, onCategories: () -> Unit, onArchive: () -> Unit, onTrash: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.surface,
        title = { Text(title, color = p.ink, maxLines = 1) },
        text = {
            Column {
                ActionRow(if (pinned) "Unpin" else "Pin to top", p.ink, onPin)
                ActionRow("Colour", p.ink, onColour)
                ActionRow("Categories", p.ink, onCategories)
                ActionRow("Archive", p.ink, onArchive)
                ActionRow("Move to trash", p.warn, onTrash)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = p.muted) } },
    )
}

@Composable
private fun ActionRow(label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 16.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
    )
}

private class NewKind(val type: NoteType, val label: String, val hint: String)

private val NEW_KINDS = listOf(
    NewKind(NoteType.TEXT, "Note", "Text and photos"),
    NewKind(NoteType.CHECKLIST, "Checklist", "Tick things off"),
    NewKind(NoteType.WALLET_PASSPHRASE, "Recovery phrase", "Wallet words"),
    NewKind(NoteType.WALLET_PRIVATE_KEY, "Private key", "One secret key"),
    NewKind(NoteType.RECOVERY_CODES, "Recovery codes", "For two-step login"),
    NewKind(NoteType.LOCKED_NOTE, "Locked note", "Its own password"),
)

/** What kind of note to start: a sheet of tiles from the bottom, within reach of the add button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewNoteSheet(onPick: (NoteType) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.bg, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                Text("Add to your vault", color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Everything is encrypted as it is saved.", color = p.muted, fontSize = 13.sp)
            }
            NEW_KINDS.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { k ->
                        Column(
                            Modifier.weight(1f).clip(CardShape).background(p.surface).clickable(role = Role.Button) { onPick(k.type) }.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconBubble(k.type.icon(), k.type.hue())
                            Text(k.label, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                            Text(k.hint, color = p.muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
