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
)

private val LIGHT_INK = Color(0xFF16181D)
private val LIGHT_MUTED = Color(0xFF565B66)
private val DARK_INK = Color(0xFFECEEF3)
private val DARK_MUTED = Color(0xFFA3A8B4)

private fun light(bg: Long, tile: Long, primary: Long) = Palette(
    isDark = false, bg = Color(bg), surface = Color(0xFFFFFFFF), tile = Color(tile),
    ink = LIGHT_INK, muted = LIGHT_MUTED, line = LIGHT_INK,
    primary = Color(primary), onPrimary = Color(0xFFFFFFFF), warn = Color(0xFFB3261E),
)

private fun dark(bg: Long, surface: Long, tile: Long, primary: Long, onPrimary: Long) = Palette(
    isDark = true, bg = Color(bg), surface = Color(surface), tile = Color(tile),
    ink = DARK_INK, muted = DARK_MUTED, line = Color(0xFFC9CCD6),
    primary = Color(primary), onPrimary = Color(onPrimary), warn = Color(0xFFFFB86B),
)

/** The six colour themes. Each has a light and a dark palette, tuned for contrast (see PalettesTest). */
enum class Accent(val label: String, val light: Palette, val dark: Palette) {
    OCEAN("Ocean", light(0xFFF3F6FB, 0xFFE1EBFA, 0xFF1E63D6), dark(0xFF0F141C, 0xFF19212D, 0xFF1B2736, 0xFF8DB8FF, 0xFF0B1B33)),
    MEADOW("Meadow", light(0xFFF3F8F4, 0xFFE0F0E5, 0xFF2E7D4F), dark(0xFF0F1511, 0xFF18221B, 0xFF1B2A20, 0xFF8FD3A9, 0xFF0A2315)),
    APRICOT("Apricot", light(0xFFFBF6F1, 0xFFFBE8D8, 0xFFB8501A), dark(0xFF17120E, 0xFF241B14, 0xFF2C2118, 0xFFFFB48A, 0xFF3A1A05)),
    ROSE("Rose", light(0xFFFBF3F6, 0xFFF9E1EA, 0xFFC2306B), dark(0xFF170F13, 0xFF24171D, 0xFF2D1C24, 0xFFFF9EC4, 0xFF3D0A24)),
    SUNBEAM("Sunbeam", light(0xFFFAF8EE, 0xFFF6EFC9, 0xFF7A5C00), dark(0xFF16140C, 0xFF221F12, 0xFF2A2615, 0xFFF2CB4B, 0xFF2B2200)),
    GRAPHITE("Graphite", light(0xFFF5F5F6, 0xFFE6E7EA, 0xFF2B2E36), dark(0xFF111113, 0xFF1B1C20, 0xFF222328, 0xFFD5D8E0, 0xFF1A1C22));

    fun palette(isDark: Boolean): Palette = if (isDark) dark else light
}

class NoteSwatch(val label: String, val bg: Color, val ink: Color)

/**
 * The per-note background colours. A note stores an index: 0 means "default" (the accent's tile colour),
 * 1..8 are these swatches. Storing an index keeps a note readable when the user changes the theme
 * or switches to dark mode.
 */
object NoteSwatches {
    private val LIGHT = listOf(
        NoteSwatch("Blue", Color(0xFFDCF1FF), Color(0xFF0A3A80)),
        NoteSwatch("Green", Color(0xFFE3F5DC), Color(0xFF1C4A12)),
        NoteSwatch("Orange", Color(0xFFFFE9D6), Color(0xFF7A3A0A)),
        NoteSwatch("Pink", Color(0xFFFBE0EC), Color(0xFF7A1745)),
        NoteSwatch("Yellow", Color(0xFFFFF3C4), Color(0xFF5E4A00)),
        NoteSwatch("Lilac", Color(0xFFE9E4FA), Color(0xFF3B2A7A)),
        NoteSwatch("Mint", Color(0xFFD5F3EE), Color(0xFF0B4A44)),
        NoteSwatch("Stone", Color(0xFFE7E7E2), Color(0xFF2C2D31)),
    )
    private val DARK = listOf(
        NoteSwatch("Blue", Color(0xFF1F2F3D), Color(0xFFBFE3FF)),
        NoteSwatch("Green", Color(0xFF243628), Color(0xFFC8EBC0)),
        NoteSwatch("Orange", Color(0xFF3A2C22), Color(0xFFFFD3AE)),
        NoteSwatch("Pink", Color(0xFF3A2535), Color(0xFFFFC4DD)),
        NoteSwatch("Yellow", Color(0xFF38341D), Color(0xFFFFEB9C)),
        NoteSwatch("Lilac", Color(0xFF2D2845), Color(0xFFD6CCFF)),
        NoteSwatch("Mint", Color(0xFF1D3835), Color(0xFFBDEFE8)),
        NoteSwatch("Stone", Color(0xFF26272D), Color(0xFFD9DBE2)),
    )

    const val COUNT = 9 // default + 8

    /** Footers and previews are drawn at this share of the ink so they read as secondary and still pass contrast. */
    const val SECONDARY_ALPHA = 0.85f

    fun swatches(isDark: Boolean): List<NoteSwatch> = if (isDark) DARK else LIGHT

    /** Background and ink for a stored colour index. Unknown indexes fall back to the default tile. */
    fun resolve(index: Int, palette: Palette): Pair<Color, Color> {
        val s = swatches(palette.isDark).getOrNull(index - 1)
        return if (s == null) palette.tile to palette.ink else s.bg to s.ink
    }
}
