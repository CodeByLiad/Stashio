// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.data.NoteType
import com.aevonex.stashio.ui.theme.LocalPalette

/** The shapes shared with Pursio. */
val CardShape = RoundedCornerShape(20.dp)
val SmallShape = RoundedCornerShape(14.dp)

/** A square white button in a top bar. */
@Composable
fun BarIcon(
    icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    tint: Color = LocalPalette.current.ink, container: Color = LocalPalette.current.surface, enabled: Boolean = true,
) {
    Box(
        modifier.size(48.dp).clip(SmallShape).background(container).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = if (enabled) tint else tint.copy(alpha = 0.3f), modifier = Modifier.size(22.dp)) }
}

/** An icon on a soft tile of its own hue, the lead of every row. */
@Composable
fun IconBubble(icon: ImageVector, hue: Color, size: Int = 44) {
    val p = LocalPalette.current
    Box(
        Modifier.size(size.dp).clip(SmallShape).background(hue.copy(alpha = if (p.isDark) 0.24f else 0.13f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = if (p.isDark) hue else hue.darker(), modifier = Modifier.size((size / 2).dp)) }
}

private fun Color.darker() = Color(red * 0.72f, green * 0.72f, blue * 0.72f, alpha)

fun NoteType.icon(): ImageVector = when (this) {
    NoteType.TEXT -> Icons.Rounded.StickyNote2
    NoteType.CHECKLIST -> Icons.Rounded.Checklist
    NoteType.WALLET_PASSPHRASE -> Icons.Rounded.AccountBalanceWallet
    NoteType.WALLET_PRIVATE_KEY -> Icons.Rounded.Key
    NoteType.RECOVERY_CODES -> Icons.Rounded.Password
    NoteType.LOCKED_NOTE -> Icons.Rounded.Lock
}

fun NoteType.hue(): Color = when (this) {
    NoteType.TEXT -> Color(0xFF4A6CF7)
    NoteType.CHECKLIST -> Color(0xFF2E9D6B)
    NoteType.WALLET_PASSPHRASE -> Color(0xFFE0762B)
    NoteType.WALLET_PRIVATE_KEY -> Color(0xFF8A63E0)
    NoteType.RECOVERY_CODES -> Color(0xFF1B9C9C)
    NoteType.LOCKED_NOTE -> Color(0xFFD6457C)
}

enum class Tab(val label: String, val icon: ImageVector) {
    NOTES("Notes", Icons.Rounded.StickyNote2),
    SECRETS("Secrets", Icons.Rounded.Shield),
    MORE("More", Icons.Rounded.GridView),
}

/** The floating pill of tabs, with the square add button beside it. Leave [onAdd] out to hide the button. */
@Composable
fun BottomBar(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier, onAdd: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).shadow(10.dp, RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp)).background(p.surface).padding(horizontal = 6.dp)) {
            Tab.entries.forEach { t ->
                val on = t == current
                val tint = if (on) p.primary else p.muted
                Column(
                    Modifier.weight(1f).heightIn(min = 60.dp).clickable(role = Role.Tab) { onSelect(t) }.semantics { selected = on }.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(t.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    Text(t.label, color = tint, fontSize = 11.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        if (onAdd != null) Box(
            Modifier.padding(start = 10.dp).size(60.dp).shadow(10.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
                .background(p.acc).clickable(role = Role.Button, onClick = onAdd).semantics { contentDescription = "New note" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Add, contentDescription = null, tint = p.onAcc, modifier = Modifier.size(28.dp)) }
        // Keep the add button's room when there is none, so the tabs stay put between screens.
        else Spacer(Modifier.width(70.dp))
    }
}
