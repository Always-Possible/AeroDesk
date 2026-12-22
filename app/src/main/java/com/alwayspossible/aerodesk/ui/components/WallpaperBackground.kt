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
import com.alwayspossible.aerodesk.state.WallpaperFit
import com.alwayspossible.aerodesk.state.WallpaperPreset
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import java.io.File

@Composable
fun WallpaperBackground(
    personalization: PersonalizationState,
    modifier: Modifier = Modifier
) {
    val isDark = LocalAeroPalette.current.isDark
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
            val scale = when (personalization.wallpaperFit) {
                WallpaperFit.FILL -> ContentScale.Crop
                WallpaperFit.FIT -> ContentScale.Fit
                WallpaperFit.CENTER -> ContentScale.Inside
            }
            Image(
                bitmap = customBitmap,
                contentDescription = "Desktop Wallpaper",
                contentScale = scale,
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isDark) Color(0xFF090D16) else Color(0xFFE2E8F0))
            )
        } else {
            when (personalization.wallpaperPreset) {
                WallpaperPreset.BLUE_WAVE -> {
                    val baseBrush = if (isDark) {
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF0F2547), Color(0xFF071124), Color(0xFF030712)),
                            radius = 1600f
                        )
                    } else {
                        Brush.radialGradient(
                            colors = listOf(Color(0xFFD6E9FF), Color(0xFFBDD8FA), Color(0xFF9BC2F4)),
                            radius = 1600f
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(baseBrush)
                    ) {
                        val w = size.width
                        val h = size.height

                        // Original procedural folded blue-wave petals
                        val waveOuter = Path().apply {
                            moveTo(w * 0.16f, h * 0.72f)
                            cubicTo(w * 0.24f, h * 0.18f, w * 0.62f, h * 0.10f, w * 0.84f, h * 0.42f)
                            cubicTo(w * 0.94f, h * 0.68f, w * 0.68f, h * 0.96f, w * 0.34f, h * 0.86f)
                            close()
                        }
                        drawPath(
                            path = waveOuter,
                            brush = Brush.linearGradient(
                                colors = if (isDark) {
                                    listOf(Color(0xCC1D4ED8), Color(0x990284C7), Color(0x771E3A8A))
                                } else {
                                    listOf(Color(0xCC2563EB), Color(0x9938BDF8), Color(0x7760A5FA))
                                },
                                start = Offset(w * 0.2f, h * 0.15f),
                                end = Offset(w * 0.85f, h * 0.85f)
                            )
                        )

                        val waveFold = Path().apply {
                            moveTo(w * 0.28f, h * 0.68f)
                            cubicTo(w * 0.36f, h * 0.26f, w * 0.68f, h * 0.26f, w * 0.74f, h * 0.56f)
                            cubicTo(w * 0.76f, h * 0.80f, w * 0.48f, h * 0.88f, w * 0.28f, h * 0.68f)
                            close()
                        }
                        drawPath(
                            path = waveFold,
                            brush = Brush.linearGradient(
                                colors = if (isDark) {
                                    listOf(Color(0xD938BDF8), Color(0xBB1D4ED8), Color(0x880F172A))
                                } else {
                                    listOf(Color(0xCC7DD3FC), Color(0xBB3B82F6), Color(0x991D4ED8))
                                },
                                start = Offset(w * 0.32f, h * 0.24f),
                                end = Offset(w * 0.74f, h * 0.82f)
                            )
                        )

                        val waveInner = Path().apply {
                            moveTo(w * 0.40f, h * 0.54f)
                            cubicTo(w * 0.46f, h * 0.36f, w * 0.62f, h * 0.38f, w * 0.63f, h * 0.58f)
                            cubicTo(w * 0.62f, h * 0.72f, w * 0.45f, h * 0.72f, w * 0.40f, h * 0.54f)
                            close()
                        }
                        drawPath(
                            path = waveInner,
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xCC60A5FA),
                                    Color(0x881E40AF),
                                    Color.Transparent
                                ),
                                center = Offset(w * 0.52f, h * 0.54f),
                                radius = size.minDimension * 0.32f
                            )
                        )
                    }
                }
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
