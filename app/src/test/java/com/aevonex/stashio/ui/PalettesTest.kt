// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.aevonex.stashio.ui.theme.Accent
import com.aevonex.stashio.ui.theme.Appearance
import com.aevonex.stashio.ui.theme.NoteSwatches
import com.aevonex.stashio.ui.theme.StashioStyle
import com.aevonex.stashio.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class PalettesTest {
    private fun lin(c: Float) = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun luminance(c: Color) = 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = luminance(a).let { x -> luminance(b).let { y -> if (x > y) x to y else y to x } }
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun check(what: String, fg: Color, bg: Color, min: Double) {
        val c = contrast(fg, bg)
        assertTrue("$what has contrast %.2f, needs $min".format(c), c >= min)
    }

    @Test fun textIsReadableInEveryAccentLightAndDark() {
        for (accent in Accent.entries) for (dark in listOf(false, true)) {
            val p = accent.palette(dark)
            val n = "${accent.label} ${if (dark) "dark" else "light"}"
            check("$n ink on background", p.ink, p.bg, 4.5)
            check("$n muted on background", p.muted, p.bg, 4.5)
            check("$n muted on surface", p.muted, p.surface, 4.5)
            check("$n ink on default tile", p.ink, p.tile, 4.5)
            check("$n muted on default tile", p.muted, p.tile, 4.5)
            check("$n button label", p.onPrimary, p.primary, 4.5)
            check("$n accent against background", p.primary, p.bg, 3.0)
            check("$n warning on background", p.warn, p.bg, 4.5)
        }
    }

    @Test fun everyNoteColourIsReadableWithItsFooterText() {
        for (accent in Accent.entries) for (dark in listOf(false, true)) {
            val p = accent.palette(dark)
            for (index in 0 until NoteSwatches.COUNT) {
                val (bg, ink) = NoteSwatches.resolve(index, p)
                val n = "${accent.label} ${if (dark) "dark" else "light"} swatch $index"
                check("$n title", ink, bg, 4.5)
                // Footers and previews are drawn at SECONDARY_ALPHA of the ink.
                check("$n footer", ink.copy(alpha = NoteSwatches.SECONDARY_ALPHA).compositeOver(bg), bg, 4.5)
            }
        }
    }

    @Test fun noteColourBordersStayDistinctFromTheirBackground() {
        // The Sticker style outlines tiles in the palette line colour; it must show against the page.
        for (accent in Accent.entries) for (dark in listOf(false, true)) {
            val p = accent.palette(dark)
            check("${accent.label} outline on background", p.line, p.bg, 3.0)
        }
    }

    @Test fun unknownNoteColourFallsBackToDefault() {
        val p = Accent.OCEAN.light
        assertEquals(p.tile to p.ink, NoteSwatches.resolve(0, p))
        assertEquals(p.tile to p.ink, NoteSwatches.resolve(99, p))
        assertEquals(p.tile to p.ink, NoteSwatches.resolve(-3, p))
    }

    @Test fun lightAndDarkSwatchListsMatch() {
        assertEquals(NoteSwatches.COUNT - 1, NoteSwatches.swatches(false).size)
        assertEquals(NoteSwatches.swatches(false).map { it.label }, NoteSwatches.swatches(true).map { it.label })
    }

    @Test fun sixAccentsAndFiveStyles() {
        assertEquals(6, Accent.entries.size)
        assertEquals(5, StashioStyle.entries.size)
        assertEquals(5, StashioStyle.entries.map { it.label }.toSet().size)
    }

    @Test fun appearanceDecodeKeepsKnownValues() {
        val a = Appearance.decode("PEBBLE", "ROSE", "DARK")
        assertEquals(StashioStyle.PEBBLE, a.style)
        assertEquals(Accent.ROSE, a.accent)
        assertEquals(ThemeMode.DARK, a.mode)
    }

    @Test fun appearanceDecodeFallsBackOnUnknownOrMissing() {
        assertEquals(Appearance(), Appearance.decode(null, null, null))
        assertEquals(Appearance(), Appearance.decode("HOLOGRAM", "NEON", "AUTO"))
        // One bad value does not discard the good ones.
        val a = Appearance.decode("SCRAPBOOK", "nope", "LIGHT")
        assertEquals(StashioStyle.SCRAPBOOK, a.style)
        assertEquals(Appearance().accent, a.accent)
        assertEquals(ThemeMode.LIGHT, a.mode)
    }
}
