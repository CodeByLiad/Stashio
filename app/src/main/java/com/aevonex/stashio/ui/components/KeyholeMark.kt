// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.aevonex.stashio.ui.theme.LocalPalette

/** The Stashio mark: a folded treasure map with an X, drawn in code so it follows the accent colour. */
@Composable
fun KeyholeMark(modifier: Modifier = Modifier.size(24.dp)) {
    val c = LocalPalette.current.primary
    val bg = LocalPalette.current.bg
    Canvas(modifier) {
        val k = size.width / 60f
        fun o(x: Float, y: Float) = Offset((x - 18f) * k, (y - 22f) * k)
        drawPath(Path().apply {
            moveTo(o(18f, 28f).x, o(18f, 28f).y); lineTo(o(38f, 22f).x, o(38f, 22f).y); lineTo(o(58f, 28f).x, o(58f, 28f).y)
            lineTo(o(78f, 22f).x, o(78f, 22f).y); lineTo(o(78f, 68f).x, o(78f, 68f).y); lineTo(o(58f, 74f).x, o(58f, 74f).y)
            lineTo(o(38f, 68f).x, o(38f, 68f).y); lineTo(o(18f, 74f).x, o(18f, 74f).y); close()
        }, c)
        val w = 4.5f * k
        drawLine(bg, o(50f, 40f), o(62f, 52f), w, StrokeCap.Round)
        drawLine(bg, o(62f, 40f), o(50f, 52f), w, StrokeCap.Round)
    }
}
