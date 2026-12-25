// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The six interface styles. The user switches between them in Settings > Appearance. */
enum class StashioStyle(val label: String, val blurb: String) {
    CARDS("Cards", "Pastel cards in two columns, in the colour you give each note"),
    SCRAPBOOK("Scrapbook", "Outlined tiles with uneven corners, a little crooked"),
    MOSAIC("Mosaic", "Tiles of different sizes, each led by a big count"),
    TONAL("Tonal", "Plain Material 3 tonal cards, the most familiar"),
    PEBBLE("Pebble", "A big shape cropped into every tile's corner"),
    DRAWER("Drawer", "One column of notes stacked like folders in a drawer"),
}

data class Appearance(
    val style: StashioStyle = StashioStyle.CARDS,
    val accent: Accent = Accent.OCEAN,
    val mode: ThemeMode = ThemeMode.SYSTEM,
) {
    companion object {
        /** Reads stored names. Anything missing or unknown (an older or newer app version) falls back to the default. */
        fun decode(style: String?, accent: String?, mode: String?): Appearance {
            val d = Appearance()
            return Appearance(
                style = StashioStyle.entries.firstOrNull { it.name == style } ?: d.style,
                accent = Accent.entries.firstOrNull { it.name == accent } ?: d.accent,
                mode = ThemeMode.entries.firstOrNull { it.name == mode } ?: d.mode,
            )
        }
    }
}

/**
 * Remembers the appearance choice. It is not secret, so it lives in plain preferences rather than in the vault,
 * which also lets the lock screen use the user's theme.
 */
class AppearanceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        Appearance.decode(prefs.getString(KEY_STYLE, null), prefs.getString(KEY_ACCENT, null), prefs.getString(KEY_MODE, null)),
    )
    val state: StateFlow<Appearance> = _state.asStateFlow()

    fun update(change: (Appearance) -> Appearance) {
        val next = change(_state.value)
        _state.value = next
        prefs.edit().putString(KEY_STYLE, next.style.name).putString(KEY_ACCENT, next.accent.name).putString(KEY_MODE, next.mode.name).apply()
    }

    private companion object {
        const val KEY_STYLE = "style"
        const val KEY_ACCENT = "accent"
        const val KEY_MODE = "mode"
    }
}
