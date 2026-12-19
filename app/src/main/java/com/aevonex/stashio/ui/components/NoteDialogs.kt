// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.clickable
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

/** What kind of note to start. */
@Composable
fun NewNoteDialog(onPick: (NoteType) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.surface,
        title = { Text("New", color = p.ink) },
        text = {
            Column {
                ActionRow("Note", p.ink) { onPick(NoteType.TEXT) }
                ActionRow("Checklist", p.ink) { onPick(NoteType.CHECKLIST) }
                ActionRow("Wallet recovery phrase", p.ink) { onPick(NoteType.WALLET_PASSPHRASE) }
                ActionRow("Wallet private key", p.ink) { onPick(NoteType.WALLET_PRIVATE_KEY) }
                ActionRow("Locked note (own password)", p.ink) { onPick(NoteType.LOCKED_NOTE) }
                ActionRow("Recovery codes", p.ink) { onPick(NoteType.RECOVERY_CODES) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = p.muted) } },
    )
}
