// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.ui.components.NoteTile
import com.aevonex.stashio.ui.home.SampleNotes
import com.aevonex.stashio.ui.theme.Accent
import com.aevonex.stashio.ui.theme.Appearance
import com.aevonex.stashio.ui.theme.LocalPalette
import com.aevonex.stashio.ui.theme.LocalStyle
import com.aevonex.stashio.ui.theme.StashioStyle
import com.aevonex.stashio.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceScreen(appearance: Appearance, onChange: ((Appearance) -> Appearance) -> Unit, onBack: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = p.ink) }
            Text("Appearance", color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Style")
            Text("Each style shows your notes differently. Switch any time; your notes stay the same.", color = p.muted, fontSize = 13.sp)
            StashioStyle.entries.forEach { s ->
                StyleCard(s, selected = s == appearance.style, onClick = { onChange { it.copy(style = s) } })
            }

            SectionTitle("Colour theme", Modifier.padding(top = 12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Accent.entries.forEach { a ->
                    AccentDot(a, selected = a == appearance.accent, isDark = p.isDark, onClick = { onChange { it.copy(accent = a) } })
                }
            }

            SectionTitle("Light or dark", Modifier.padding(top = 12.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val modes = listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                modes.forEachIndexed { i, (m, label) ->
                    SegmentedButton(
                        selected = appearance.mode == m, onClick = { onChange { it.copy(mode = m) } },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = p.primary, activeContentColor = p.onPrimary, activeBorderColor = p.primary,
                            inactiveContainerColor = p.surface, inactiveContentColor = p.ink, inactiveBorderColor = p.muted.copy(alpha = 0.5f),
                        ),
                        label = { Text(label) },
                    )
                }
            }

            SectionTitle("Note colours", Modifier.padding(top = 12.dp))
            Text("Press and hold a note on the list, or use Colour inside the note, to give it its own background. There are nine, and they adapt to dark mode.", color = p.muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = LocalPalette.current.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

@Composable
private fun StyleCard(style: StashioStyle, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(p.surface, shape)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) p.primary else p.muted.copy(alpha = 0.4f), shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // The preview is the real tile in that style, so it cannot drift from what the app shows.
        CompositionLocalProvider(LocalStyle provides style) {
            val a = SampleNotes.notes[1]; val b = SampleNotes.notes[3]
            if (style == StashioStyle.DRAWER) {
                // Two folders, the second sliding up over the first, as in the real list.
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy((-30).dp)) {
                    NoteTile(a, position = 0, modifier = Modifier.fillMaxWidth().padding(end = 10.dp))
                    NoteTile(b, position = 1, modifier = Modifier.fillMaxWidth().padding(start = 10.dp))
                }
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val previewHeight = if (style == StashioStyle.MOSAIC || style == StashioStyle.PEBBLE) 176.dp else 132.dp
                NoteTile(a, position = 0, modifier = Modifier.weight(1f).height(previewHeight))
                NoteTile(b, position = 1, modifier = Modifier.weight(1f).height(previewHeight))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(style.label, color = p.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(style.blurb, color = p.muted, fontSize = 13.sp)
            }
            if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = p.primary)
        }
    }
}

@Composable
private fun AccentDot(accent: Accent, selected: Boolean, isDark: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val colour = accent.palette(isDark).primary
    val onColour = accent.palette(isDark).onPrimary
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(colour, CircleShape)
                .border(if (selected) 3.dp else 1.dp, if (selected) p.ink else p.muted.copy(alpha = 0.4f), CircleShape)
                .semantics { contentDescription = accent.label }
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = onColour) }
        Text(accent.label, color = if (selected) p.ink else p.muted, fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}
