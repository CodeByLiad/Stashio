// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalPalette = staticCompositionLocalOf<Palette> { Accent.OCEAN.light }
val LocalStyle = staticCompositionLocalOf { StashioStyle.MOSAIC }

@Composable
fun StashioTheme(appearance: Appearance, content: @Composable () -> Unit) {
    val dark = when (appearance.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val p = appearance.accent.palette(dark)
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.primary, onPrimary = p.onPrimary,
        background = p.bg, onBackground = p.ink,
        surface = p.bg, onSurface = p.ink,
        surfaceVariant = p.surface, onSurfaceVariant = p.muted,
        outline = p.line, outlineVariant = p.muted,
        error = p.warn,
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalPalette provides p, LocalStyle provides appearance.style) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
