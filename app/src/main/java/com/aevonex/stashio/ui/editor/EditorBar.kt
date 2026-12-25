// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.aevonex.stashio.ui.components.BarIcon
import com.aevonex.stashio.ui.theme.LocalPalette

/** The top bar of every editor: back on the left, the note's actions on the right, on the note's own colour. */
@Composable
internal fun EditorBar(
    backLabel: String, ink: Color, onBack: () -> Unit,
    /** Sits beside back, on the left: what you reach for while writing. */
    leading: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, backLabel, onBack, tint = ink, container = Color.Transparent)
        leading()
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** One square action on a note page. */
@Composable
internal fun EditorAction(icon: ImageVector, description: String, ink: Color, onClick: () -> Unit) =
    BarIcon(icon, description, onClick, tint = ink, container = LocalPalette.current.surface.copy(alpha = 0.6f))
