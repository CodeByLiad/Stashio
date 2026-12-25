// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalPalette = staticCompositionLocalOf<Palette> { Accent.OCEAN.light }
val LocalStyle = staticCompositionLocalOf { StashioStyle.CARDS }

/** Pursio's type scale. */
private val StashioType = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
)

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
        error = p.warn, secondary = p.acc, onSecondary = p.onAcc,
        surfaceContainer = p.surface, surfaceContainerLow = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface,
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
        MaterialTheme(colorScheme = scheme, typography = StashioType, content = content)
    }
}
