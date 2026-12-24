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
    val glassTopRim: Color,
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
            desktopFallback = Color(0xFF070B14),
            taskbarBg = if (transparent) Color(0xDC161922) else Color(0xFF161922),
            taskbarBorder = Color(0x28FFFFFF),
            windowBg = if (transparent) Color(0xF81A1C23) else Color(0xFF1A1C23),
            titleBarBg = Color(0xFF161820),
            titleBarFocusedBg = Color(0xFF1F222C),
            sidebarBg = if (transparent) Color(0xF015171E) else Color(0xFF15171E),
            cardBg = if (transparent) Color(0xE8242732) else Color(0xFF242732),
            flyoutBg = if (transparent) Color(0xEC1B1E28) else Color(0xFF1B1E28),
            border = Color(0x1CFFFFFF),
            borderFocused = accent.copy(alpha = 0.80f),
            glassTopRim = Color(0x22FFFFFF),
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
            taskbarBg = if (transparent) Color(0xE2EFF3F8) else Color(0xFFEFF3F8),
            taskbarBorder = Color(0x1F0F172A),
            windowBg = if (transparent) Color(0xFAF3F4F7) else Color(0xFFF3F4F7),
            titleBarBg = Color(0xFFE7ECF2),
            titleBarFocusedBg = Color(0xFFFFFFFF),
            sidebarBg = if (transparent) Color(0xF0EAEEF4) else Color(0xFFEAEEF4),
            cardBg = if (transparent) Color(0xF2FFFFFF) else Color(0xFFFFFFFF),
            flyoutBg = if (transparent) Color(0xEEF5F7FA) else Color(0xFFF5F7FA),
            border = Color(0x1C0F172A),
            borderFocused = accent.copy(alpha = 0.85f),
            glassTopRim = Color(0x88FFFFFF),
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
    displayLarge = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.Normal, fontSize = 30.sp, lineHeight = 36.sp),
    displayMedium = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 30.sp),
    displaySmall = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp),
    headlineLarge = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 24.sp),
    headlineMedium = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 22.sp),
    headlineSmall = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
    titleLarge = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
    titleMedium = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    titleSmall = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp),
    bodyLarge = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    bodyMedium = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    bodySmall = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 15.sp),
    labelLarge = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
    labelSmall = TextStyle(fontFamily = AeroSansFamily, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 13.sp)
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
