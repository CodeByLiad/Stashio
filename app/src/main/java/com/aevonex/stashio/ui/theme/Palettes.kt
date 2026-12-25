// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Everything a screen needs to colour itself. One instance per accent and light/dark. */
@Immutable
class Palette(
    val isDark: Boolean,
    val bg: Color,
    /** Fields, panels and sheets. */
    val surface: Color,
    /** Background of a note whose colour is "default". */
    val tile: Color,
    val ink: Color,
    val muted: Color,
    /** Outlines (Scrapbook style) and hairlines. */
    val line: Color,
    val primary: Color,
    val onPrimary: Color,
    val warn: Color,
    /** The second colour: the add button and banner actions. */
    val acc: Color,
    val onAcc: Color,
    val ok: Color,
    /** Unchecked tracks, quiet borders and disabled fills. */
    val track: Color,
    /** The dark notice bar. */
    val snack: Color,
    val onSnack: Color,
)

// The colour system of Pursio, Stashio's sister app: every light theme sits on the same warm beige and every dark
// theme on the same charcoal. A theme only changes its main colour and its accent.
private fun light(ink: Long, muted: Long, primary: Long, acc: Long, ok: Long) = Palette(
    isDark = false, bg = Color(0xFFF4F3EE), surface = Color(0xFFFFFFFF), tile = Color(0xFFFFFFFF),
    ink = Color(ink), muted = Color(muted), line = Color(ink),
    primary = Color(primary), onPrimary = Color(0xFFFFFFFF), warn = Color(0xFFB43A1C),
    acc = Color(acc), onAcc = Color(0xFFFFFFFF), ok = Color(ok), track = Color(0xFFE4E0D4),
    snack = Color(ink), onSnack = Color(0xFFFFFFFF),
)

private fun dark(primary: Long, acc: Long) = Palette(
    isDark = true, bg = Color(0xFF121214), surface = Color(0xFF1B1B1E), tile = Color(0xFF1B1B1E),
    ink = Color(0xFFF2F2F3), muted = Color(0xFF9C9CA4), line = Color(0xFFC9CCD6),
    primary = Color(primary), onPrimary = Color(0xFF0A0B10), warn = Color(0xFFF5A070),
    acc = Color(acc), onAcc = Color(0xFF1A0A00), ok = Color(0xFF4FD0A0), track = Color(0xFF2E2E33),
    snack = Color(0xFF26262A), onSnack = Color(0xFFF2F2F3),
)

/** The six colour themes. Each has a light and a dark palette, tuned for contrast (see PalettesTest). */
enum class Accent(val label: String, val light: Palette, val dark: Palette) {
    OCEAN("Porcelain", light(0xFF14161F, 0xFF5B6275, 0xFF2A44E0, 0xFFFF5A36, 0xFF0A7650), dark(0xFF6F86FF, 0xFFFF6B45)),
    MEADOW("Matcha", light(0xFF14201A, 0xFF5C665D, 0xFF256A30, 0xFFF0701F, 0xFF256A30), dark(0xFF6DB36A, 0xFFF2822E)),
    APRICOT("Saffron", light(0xFF231710, 0xFF6E5A4C, 0xFFB04607, 0xFFE8590C, 0xFF1E7A46), dark(0xFFF59A4D, 0xFFF2822E)),
    ROSE("Blush", light(0xFF2B0F1E, 0xFF7A4C62, 0xFFB8104F, 0xFF7B2CBF, 0xFF1E7A46), dark(0xFFFF5FA2, 0xFFB27CF0)),
    SUNBEAM("Honey", light(0xFF2A2008, 0xFF6F6030, 0xFF8A5F00, 0xFFE2531F, 0xFF1E7A46), dark(0xFFE8B52E, 0xFFF07A3A)),
    GRAPHITE("Graphite", light(0xFF141414, 0xFF5E5E62, 0xFF1F1F23, 0xFFFF4D2E, 0xFF1E7A46), dark(0xFFE6E6E8, 0xFFFF6B45));

    fun palette(isDark: Boolean): Palette = if (isDark) dark else light
}

class NoteSwatch(val label: String, val bg: Color, val ink: Color)

/**
 * The per-note background colours. A note stores an index: 0 means "default" (the accent's tile colour),
 * 1..9 are these pastel swatches. Storing an index keeps a note readable when the user changes the theme
 * or switches to dark mode.
 */
object NoteSwatches {
    private val INK = Color(0xFF14161F)
    private val PAPER = Color(0xFFF2F2F3)
    private val LIGHT = listOf(
        NoteSwatch("Sky", Color(0xFFD8EBFF), INK),
        NoteSwatch("Mint", Color(0xFFD6F2DF), INK),
        NoteSwatch("Peach", Color(0xFFFFDFD0), INK),
        NoteSwatch("Pink", Color(0xFFFBDDE9), INK),
        NoteSwatch("Butter", Color(0xFFFFF0B8), INK),
        NoteSwatch("Lilac", Color(0xFFE9E0FB), INK),
        NoteSwatch("Aqua", Color(0xFFD0F0EE), INK),
        NoteSwatch("Sand", Color(0xFFEFE5D8), INK),
        NoteSwatch("Sage", Color(0xFFE6ECD2), INK),
    )
    private val DARK = listOf(
        NoteSwatch("Sky", Color(0xFF1E3146), PAPER),
        NoteSwatch("Mint", Color(0xFF1F3A2A), PAPER),
        NoteSwatch("Peach", Color(0xFF412B24), PAPER),
        NoteSwatch("Pink", Color(0xFF432A36), PAPER),
        NoteSwatch("Butter", Color(0xFF3D3519), PAPER),
        NoteSwatch("Lilac", Color(0xFF2F2846), PAPER),
        NoteSwatch("Aqua", Color(0xFF1A3A39), PAPER),
        NoteSwatch("Sand", Color(0xFF363029), PAPER),
        NoteSwatch("Sage", Color(0xFF30361F), PAPER),
    )

    const val COUNT = 10 // default + 9

    /** Footers and previews are drawn at this share of the ink so they read as secondary and still pass contrast. */
    const val SECONDARY_ALPHA = 0.85f

    fun swatches(isDark: Boolean): List<NoteSwatch> = if (isDark) DARK else LIGHT

    /** Background and ink for a stored colour index. Unknown indexes fall back to the default tile. */
    fun resolve(index: Int, palette: Palette): Pair<Color, Color> {
        val s = swatches(palette.isDark).getOrNull(index - 1)
        return if (s == null) palette.tile to palette.ink else s.bg to s.ink
    }
}
