// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.theme

import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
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
import java.io.File

private fun loadSafeSystemTypeface(fontPaths: List<String>, fallback: Typeface): Typeface {
    for (path in fontPaths) {
        val file = File(path)
        if (file.exists() && file.canRead()) {
            val loaded = runCatching { Typeface.createFromFile(file) }.getOrNull()
            if (loaded != null) return loaded
        }
    }
    return fallback
}

val AeroSansFamily: FontFamily = FontFamily(
    loadSafeSystemTypeface(
        listOf("/system/fonts/Roboto-Regular.ttf", "/system/fonts/NotoSans-Regular.ttf"),
        Typeface.create("sans-serif", Typeface.NORMAL)
    )
)

val AeroMonoFamily: FontFamily = FontFamily(
    loadSafeSystemTypeface(
        listOf("/system/fonts/DroidSansMono.ttf", "/system/fonts/RobotoMono-Regular.ttf"),
        Typeface.create("monospace", Typeface.NORMAL)
    )
)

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

fun buildAeroPalette(
    personalization: PersonalizationState,
    systemInDark: Boolean = true
): AeroPalette {
    val accent = Color(personalization.accentPreset.colorLong)
    val accentSoft = accent.copy(alpha = 0.78f)
    val isDark = when (personalization.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemInDark
    }
    val transparent = personalization.transparencyEffect

    return if (isDark) {
        AeroPalette(
            isDark = true,
            accent = accent,
            accentSoft = accentSoft,
            desktopFallback = Color(0xFF0D1117),
            taskbarBg = if (transparent) Color(0xE818181B) else Color(0xFF18181B),
            taskbarBorder = Color(0x2EFFFFFF),
            windowBg = if (transparent) Color(0xFA1C1C20) else Color(0xFF1C1C20),
            titleBarBg = Color(0xFF17171B),
            titleBarFocusedBg = Color(0xFF222228),
            sidebarBg = if (transparent) Color(0xF516161A) else Color(0xFF16161A),
            cardBg = Color(0xFF25252B),
            flyoutBg = if (transparent) Color(0xF01E1E24) else Color(0xFF1E1E24),
            border = Color(0x2AFFFFFF),
            borderFocused = accent.copy(alpha = 0.80f),
            hoverBg = Color(0x1CFFFFFF),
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
            taskbarBg = if (transparent) Color(0xEBF1F5F9) else Color(0xFFF1F5F9),
            taskbarBorder = Color(0x220F172A),
            windowBg = if (transparent) Color(0xFAF3F3F3) else Color(0xFFF3F3F3),
            titleBarBg = Color(0xFFE9EDF2),
            titleBarFocusedBg = Color(0xFFFFFFFF),
            sidebarBg = if (transparent) Color(0xF5ECEFF4) else Color(0xFFECEFF4),
            cardBg = Color(0xFFFFFFFF),
            flyoutBg = if (transparent) Color(0xF2F3F4F6) else Color(0xFFF3F4F6),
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
        fontFamily = AeroSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 22.sp
    ),
    titleMedium = TextStyle(
        fontFamily = AeroSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    titleSmall = TextStyle(
        fontFamily = AeroSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 17.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = AeroSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp
    ),
    bodySmall = TextStyle(
        fontFamily = AeroSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = AeroSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = AeroSansFamily,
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
    val palette = buildAeroPalette(personalization, systemInDark = isSystemInDarkTheme())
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

    CompositionLocalProvider(
        LocalAeroPalette provides palette,
        LocalTextStyle provides TextStyle(fontFamily = AeroSansFamily, color = palette.textPrimary)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AeroDeskTypography,
            content = content
        )
    }
}
