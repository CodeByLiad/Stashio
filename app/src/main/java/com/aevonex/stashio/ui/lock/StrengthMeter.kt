// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aevonex.stashio.lock.PasswordStrength
import com.aevonex.stashio.lock.Strength
import com.aevonex.stashio.ui.theme.LocalPalette

/** Four bars and a word under a password field. Advice only: it never blocks anything by itself. */
@Composable
fun StrengthMeter(password: String, modifier: Modifier = Modifier) {
    if (password.isEmpty()) return
    val p = LocalPalette.current
    val s = PasswordStrength.rate(password.toCharArray())
    val colour = when (s) {
        Strength.VERY_WEAK, Strength.WEAK -> p.warn
        Strength.FAIR -> Color(0xFFB7791F)
        else -> Color(0xFF2F855A)
    }
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Password strength: ${s.label}" }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 1..4) Bar(i <= s.bars, colour, p.muted.copy(alpha = 0.25f))
        }
        Text(s.label, color = colour, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun RowScope.Bar(on: Boolean, colour: Color, off: Color) {
    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (on) colour else off))
}
