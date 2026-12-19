// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.state.PersonalizationState
import com.alwayspossible.aerodesk.state.ThemeMode

@Immutable
data class AeroPalette(
    val isDark: Boolean,
    val accent: Color,
    val accentSoft: Color,
    val desktopFallback: Color,
    val taskbarBg: Color,
    val taskbarBorder: Color,
    val windowBg: Color,
    val titleBarBg: Color,
    val titleBarFocusedBg: Color,
    val sidebarBg: Color,
    val cardBg: Color,
    val flyoutBg: Color,
    val border: Color,
    val borderFocused: Color,
    val hoverBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val green: Color,
    val amber: Color,
    val red: Color
)

object AeroColors {
    val AccentGreen = Color(0xFF34D399)
    val AccentAmber = Color(0xFFFBBF24)
    val AccentRed = Color(0xFFEF4444)
    val DriveBlue = Color(0xFF2563EB)
    val DriveRed = Color(0xFFDC2626)

    // Compat constants used by shared badges/screens
    val AccentCyan = Color(0xFF38BDF8)
    val AccentCyanSoft = Color(0xFF7DD3FC)
    val TextPrimary = Color(0xFFF3F3F3)
    val TextSecondary = Color(0xFFA1A1AA)
    val GlassBorder = Color(0x26FFFFFF)
    val GlassPanel = Color(0xFF242424)
}

val LocalAeroPalette = staticCompositionLocalOf {
    buildAeroPalette(PersonalizationState())
}

fun buildAeroPalette(personalization: PersonalizationState): AeroPalette {
    val accent = Color(personalization.accentPreset.colorLong)
    val accentSoft = accent.copy(alpha = 0.78f)
    val isDark = personalization.themeMode == ThemeMode.DARK

    return if (isDark) {
        AeroPalette(
            isDark = true,
            accent = accent,
            accentSoft = accentSoft,
            desktopFallback = Color(0xFF0D1117),
            taskbarBg = Color(0xF018181B),
            taskbarBorder = Color(0x2EFFFFFF),
            windowBg = Color(0xF51E1E22),
            titleBarBg = Color(0xFF1A1A1E),
            titleBarFocusedBg = Color(0xFF222228),
            sidebarBg = Color(0xFF18181B),
            cardBg = Color(0xFF26262B),
            flyoutBg = Color(0xF5202024),
            border = Color(0x26FFFFFF),
            borderFocused = accent.copy(alpha = 0.75f),
            hoverBg = Color(0x18FFFFFF),
            textPrimary = Color(0xFFF3F3F3),
            textSecondary = Color(0xFFA1A1AA),
            green = Color(0xFF34D399),
            amber = Color(0xFFFBBF24),
            red = Color(0xFFF87171)
        )
    } else {
        AeroPalette(
            isDark = false,
            accent = accent,
            accentSoft = accentSoft,
            desktopFallback = Color(0xFFE2E8F0),
            taskbarBg = Color(0xF0F1F5F9),
            taskbarBorder = Color(0x220F172A),
            windowBg = Color(0xF7F8FAFC),
            titleBarBg = Color(0xFFEFF2F6),
            titleBarFocusedBg = Color(0xFFFFFFFF),
            sidebarBg = Color(0xFFF1F5F9),
            cardBg = Color(0xFFFFFFFF),
            flyoutBg = Color(0xF7F3F4F6),
            border = Color(0x240F172A),
            borderFocused = accent.copy(alpha = 0.85f),
            hoverBg = Color(0x120F172A),
            textPrimary = Color(0xFF111827),
            textSecondary = Color(0xFF4B5563),
            green = Color(0xFF059669),
            amber = Color(0xFFD97706),
            red = Color(0xFFDC2626)
        )
    }
}

val AeroDeskTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 22.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 17.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp
    )
)

@Composable
fun AeroDeskTheme(
    personalization: PersonalizationState = PersonalizationState(),
    content: @Composable () -> Unit
) {
    val palette = buildAeroPalette(personalization)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            secondary = palette.accentSoft,
            background = palette.desktopFallback,
            onBackground = palette.textPrimary,
            surface = palette.windowBg,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.cardBg,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.red
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            secondary = palette.accentSoft,
            background = palette.desktopFallback,
            onBackground = palette.textPrimary,
            surface = palette.windowBg,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.cardBg,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.red
        )
    }

    CompositionLocalProvider(LocalAeroPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AeroDeskTypography,
            content = content
        )
    }
}
