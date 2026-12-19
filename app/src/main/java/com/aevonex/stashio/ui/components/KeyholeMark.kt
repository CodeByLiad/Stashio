// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import com.aevonex.stashio.ui.theme.LocalPalette

/** The Stashio keyhole mark, drawn in code so it follows the accent colour. */
@Composable
fun KeyholeMark(modifier: Modifier = Modifier.size(24.dp)) {
    val c = LocalPalette.current.primary
    Canvas(modifier) {
        val w = size.width
        drawCircle(c, radius = w * 0.36f, center = Offset(w / 2, w * 0.38f))
        drawPath(Path().apply {
            moveTo(w * 0.34f, w * 0.55f); lineTo(w * 0.66f, w * 0.55f); lineTo(w * 0.74f, w * 0.96f); lineTo(w * 0.26f, w * 0.96f); close()
        }, c)
    }
}
