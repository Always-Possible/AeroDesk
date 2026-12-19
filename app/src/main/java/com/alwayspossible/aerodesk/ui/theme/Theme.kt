// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AeroColors {
    val AmoledBlack = Color(0xFF000000)
    val GlassSurface = Color(0xCC0D131D)
    val GlassSurfaceElevated = Color(0xE0131C2B)
    val GlassPanel = Color(0x99121926)
    val GlassBorder = Color(0x2EFFFFFF)
    val GlassBorderFocused = Color(0x7338BDF8)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentCyanSoft = Color(0xFF7DD3FC)
    val AccentGreen = Color(0xFF34D399)
    val AccentAmber = Color(0xFFFBBF24)
    val AccentRed = Color(0xFFF87171)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
}

private val AeroDarkColorScheme = darkColorScheme(
    primary = AeroColors.AccentCyan,
    onPrimary = Color(0xFF001E2B),
    secondary = AeroColors.AccentCyanSoft,
    onSecondary = Color(0xFF04202C),
    background = AeroColors.AmoledBlack,
    onBackground = AeroColors.TextPrimary,
    surface = AeroColors.GlassSurface,
    onSurface = AeroColors.TextPrimary,
    surfaceVariant = AeroColors.GlassSurfaceElevated,
    onSurfaceVariant = AeroColors.TextSecondary,
    outline = AeroColors.GlassBorder,
    error = AeroColors.AccentRed
)

@Composable
fun AeroDeskTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AeroDarkColorScheme,
        content = content
    )
}
