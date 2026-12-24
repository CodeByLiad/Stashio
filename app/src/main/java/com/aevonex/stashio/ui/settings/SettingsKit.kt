// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.ui.theme.LocalPalette

/** Hues for the small icon tiles. Each reads on both the light and the dark surfaces. */
object Hue {
    val Blue = Color(0xFF3B7DDD)
    val Green = Color(0xFF2E9D5B)
    val Orange = Color(0xFFE0762B)
    val Rose = Color(0xFFD6457C)
    val Purple = Color(0xFF7C5CD6)
    val Teal = Color(0xFF1B9C94)
}

/** A rounded card that holds a run of [SettingsRow]s, the way grouped settings look in most polished apps. */
@Composable
internal fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(p.surface),
        content = content,
    )
}

/**
 * One row: a tinted icon tile, a title with a quieter line under it, and on the right the current value or a chevron.
 * [divider] draws a hairline above the row (set it on every row but the first in a group).
 */
@Composable
internal fun SettingsRow(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    tint: Color? = null,
    value: String? = null,
    divider: Boolean = false,
    danger: Boolean = false,
) {
    val p = LocalPalette.current
    val hue = if (danger) p.warn else tint ?: p.primary
    if (divider) {
        Box(Modifier.fillMaxWidth().padding(start = if (icon != null) 70.dp else 16.dp).height(1.dp).background(p.muted.copy(alpha = 0.18f)))
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(hue.copy(alpha = if (p.isDark) 0.22f else 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = hue, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = if (danger) p.warn else p.ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            Text(value, color = p.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 110.dp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = p.muted.copy(alpha = 0.7f), modifier = Modifier.padding(start = 4.dp).size(20.dp))
    }
}

/** Small muted heading above a group. */
@Composable
internal fun GroupCaption(text: String) {
    val p = LocalPalette.current
    Text(
        text, color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp),
    )
}
