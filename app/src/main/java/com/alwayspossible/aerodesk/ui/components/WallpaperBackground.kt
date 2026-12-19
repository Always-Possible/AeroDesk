// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.alwayspossible.aerodesk.state.PersonalizationState
import com.alwayspossible.aerodesk.state.ThemeMode
import com.alwayspossible.aerodesk.state.WallpaperPreset
import java.io.File

@Composable
fun WallpaperBackground(
    personalization: PersonalizationState,
    modifier: Modifier = Modifier
) {
    val isDark = personalization.themeMode == ThemeMode.DARK
    val customBitmap = remember(personalization.customWallpaperPath, personalization.wallpaperPreset) {
        if (personalization.wallpaperPreset == WallpaperPreset.CUSTOM_IMAGE &&
            !personalization.customWallpaperPath.isNullOrBlank()
        ) {
            runCatching {
                val f = File(personalization.customWallpaperPath)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
            }.getOrNull()
        } else {
            null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = "Desktop Wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            when (personalization.wallpaperPreset) {
                WallpaperPreset.SLATE_DARK -> {
                    val colors = if (isDark) {
                        listOf(Color(0xFF0B1120), Color(0xFF111827), Color(0xFF090D16))
                    } else {
                        listOf(Color(0xFFDCE6F4), Color(0xFFEAF0F8), Color(0xFFCBD8EA))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(colors))
                    )
                }
                WallpaperPreset.MICA_BLUE -> {
                    val bg = if (isDark) Color(0xFF09121E) else Color(0xFFD6E4F7)
                    val glow1 = Color(personalization.accentPreset.colorLong).copy(alpha = if (isDark) 0.24f else 0.28f)
                    val glow2 = Color(0xFF1D4ED8).copy(alpha = if (isDark) 0.18f else 0.15f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(bg)
                    ) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(glow1, Color.Transparent),
                                center = Offset(size.width * 0.28f, size.height * 0.35f),
                                radius = size.maxDimension * 0.55f
                            ),
                            radius = size.maxDimension * 0.55f,
                            center = Offset(size.width * 0.28f, size.height * 0.35f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(glow2, Color.Transparent),
                                center = Offset(size.width * 0.78f, size.height * 0.68f),
                                radius = size.maxDimension * 0.50f
                            ),
                            radius = size.maxDimension * 0.50f,
                            center = Offset(size.width * 0.78f, size.height * 0.68f)
                        )
                    }
                }
                WallpaperPreset.AURORA_CYAN -> {
                    val base = if (isDark) Color(0xFF080D18) else Color(0xFFD8E8F8)
                    val accent = Color(personalization.accentPreset.colorLong)
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(base)
                    ) {
                        val w = size.width
                        val h = size.height
                        val ribbon1 = Path().apply {
                            moveTo(0f, h * 0.68f)
                            cubicTo(w * 0.28f, h * 0.24f, w * 0.64f, h * 0.85f, w, h * 0.30f)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(
                            path = ribbon1,
                            brush = Brush.linearGradient(
                                listOf(
                                    accent.copy(alpha = if (isDark) 0.22f else 0.28f),
                                    Color(0xFF0EA5E9).copy(alpha = 0.08f)
                                )
                            )
                        )
                        val ribbon2 = Path().apply {
                            moveTo(w * 0.15f, h)
                            cubicTo(w * 0.42f, h * 0.45f, w * 0.72f, h * 0.22f, w, h * 0.52f)
                            lineTo(w, h)
                            close()
                        }
                        drawPath(
                            path = ribbon2,
                            color = accent.copy(alpha = if (isDark) 0.12f else 0.16f)
                        )
                    }
                }
                WallpaperPreset.SOLID_CHARCOAL -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (isDark) Color(0xFF18181B) else Color(0xFFE5E7EB))
                    )
                }
                WallpaperPreset.SOLID_OBSIDIAN, WallpaperPreset.CUSTOM_IMAGE -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (isDark) Color(0xFF000000) else Color(0xFFF1F5F9))
                    )
                }
            }
        }

        // Brightness preview overlay (1.0f = full brightness, 0.25f = dimmed)
        val dimAlpha = (1f - personalization.brightnessPreview).coerceIn(0f, 0.75f)
        if (dimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }
    }
}
