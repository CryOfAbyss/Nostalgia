package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Nostalgia (run 22): the in-game menu carries the same flat Midnight
// Navy identity as the XMB screens (feature/home/xmb) instead of the
// stock dynamic Lemuroid theme. Solid colors only: no glass, no blur,
// no tonal surfaces behind the rows.
internal val GameMenuNavy = Color(0xFF0C1B33)
internal val GameMenuPanel = Color(0xFF16294A)
internal val GameMenuText = Color(0xFFEEF1F6)
internal val GameMenuAccent = Color(0xFF8FB4E3)
internal val GameMenuMuted = Color(0xFF8793A8)

private val GameMenuColorScheme =
    darkColorScheme(
        primary = GameMenuAccent,
        onPrimary = GameMenuNavy,
        primaryContainer = GameMenuPanel,
        onPrimaryContainer = GameMenuText,
        secondary = GameMenuAccent,
        onSecondary = GameMenuNavy,
        secondaryContainer = GameMenuPanel,
        onSecondaryContainer = GameMenuText,
        background = GameMenuNavy,
        onBackground = GameMenuText,
        surface = GameMenuNavy,
        onSurface = GameMenuText,
        surfaceVariant = GameMenuPanel,
        onSurfaceVariant = GameMenuMuted,
        surfaceContainerLowest = GameMenuNavy,
        surfaceContainerLow = GameMenuNavy,
        surfaceContainer = GameMenuPanel,
        surfaceContainerHigh = GameMenuPanel,
        surfaceContainerHighest = GameMenuPanel,
        surfaceBright = GameMenuPanel,
        surfaceDim = GameMenuNavy,
        outline = GameMenuMuted,
        outlineVariant = Color(0xFF24365A),
    )

@Composable
internal fun GameMenuTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = GameMenuColorScheme) {
        content()
    }
}
