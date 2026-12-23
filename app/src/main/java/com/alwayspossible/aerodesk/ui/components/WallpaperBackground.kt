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
                WallpaperPreset.MIDNIGHT_RIBBON -> {
                    val base = if (isDark) {
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF040814),
                                Color(0xFF0A162D),
                                Color(0xFF050B18)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFDCEBFA),
                                Color(0xFFC3DDF8),
                                Color(0xFFEAF3FC)
                            )
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(base)
                    ) {
                        val w = size.width
                        val h = size.height
                        val cx = w * 0.50f
                        val cy = h * 0.52f
                        val span = size.maxDimension * 0.48f

                        // Ambient deep indigo/cyan depth halo
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0x662563EB),
                                    Color(0x280EA5E9),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = span * 1.15f
                            ),
                            radius = span * 1.15f,
                            center = Offset(cx, cy)
                        )

                        // Layer 1: Wide diagonal royal-indigo glass ribbon
                        val ribbonOne = Path().apply {
                            moveTo(-w * 0.08f, h * 0.92f)
                            cubicTo(w * 0.18f, h * 0.42f, w * 0.46f, h * 0.10f, w * 0.92f, h * 0.04f)
                            lineTo(w * 1.08f, h * 0.46f)
                            cubicTo(w * 0.72f, h * 0.56f, w * 0.48f, h * 0.86f, w * 0.24f, h * 1.08f)
                            close()
                        }
                        drawPath(
                            path = ribbonOne,
                            brush = Brush.linearGradient(
                                colors = if (isDark) {
                                    listOf(
                                        Color(0x220F172A),
                                        Color(0x881D4ED8),
                                        Color(0x990284C7),
                                        Color(0x331E1B4B)
                                    )
                                } else {
                                    listOf(
                                        Color(0x553B82F6),
                                        Color(0x882563EB),
                                        Color(0x770EA5E9),
                                        Color(0x446366F1)
                                    )
                                },
                                start = Offset(w * 0.10f, h * 0.90f),
                                end = Offset(w * 0.95f, h * 0.12f)
                            )
                        )

                        // Layer 2: Intersecting diagonal cyan-sapphire fold
                        val ribbonTwo = Path().apply {
                            moveTo(w * 0.06f, h * 1.08f)
                            cubicTo(w * 0.26f, h * 0.62f, w * 0.58f, h * 0.30f, w * 1.06f, h * 0.22f)
                            lineTo(w * 1.08f, h * 0.70f)
                            cubicTo(w * 0.74f, h * 0.74f, w * 0.52f, h * 0.92f, w * 0.36f, h * 1.08f)
                            close()
                        }
                        drawPath(
                            path = ribbonTwo,
                            brush = Brush.linearGradient(
                                colors = if (isDark) {
                                    listOf(
                                        Color(0x181E3A8A),
                                        Color(0xAA0284C7),
                                        Color(0x9938BDF8),
                                        Color(0x220F172A)
                                    )
                                } else {
                                    listOf(
                                        Color(0x4460A5FA),
                                        Color(0x990EA5E9),
                                        Color(0x8838BDF8),
                                        Color(0x332563EB)
                                    )
                                },
                                start = Offset(w * 0.18f, h),
                                end = Offset(w, h * 0.26f)
                            )
                        )

                        // Layer 3: Subtle bright inner highlight wave crest
                        val ribbonCrest = Path().apply {
                            moveTo(w * 0.22f, h * 0.88f)
                            cubicTo(w * 0.36f, h * 0.48f, w * 0.60f, h * 0.24f, w * 0.88f, h * 0.18f)
                            cubicTo(w * 0.72f, h * 0.34f, w * 0.54f, h * 0.58f, w * 0.40f, h * 0.92f)
                            close()
                        }
                        drawPath(
                            path = ribbonCrest,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0x887DD3FC),
                                    Color(0x553B82F6),
                                    Color.Transparent
                                ),
                                start = Offset(w * 0.35f, h * 0.65f),
                                end = Offset(w * 0.84f, h * 0.20f)
                            )
                        )
                    }
                }
                WallpaperPreset.AURORA_SLATE -> {
                    val base = if (isDark) Color(0xFF0A0F1A) else Color(0xFFD8E6F7)
                    val accent = Color(personalization.accentPreset.colorLong)
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(base)
                    ) {
                        val w = size.width
                        val h = size.height
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = if (isDark) 0.26f else 0.30f), Color.Transparent),
                                center = Offset(w * 0.26f, h * 0.34f),
                                radius = size.maxDimension * 0.52f
                            ),
                            radius = size.maxDimension * 0.52f,
                            center = Offset(w * 0.26f, h * 0.34f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF1E40AF).copy(alpha = if (isDark) 0.22f else 0.18f), Color.Transparent),
                                center = Offset(w * 0.76f, h * 0.70f),
                                radius = size.maxDimension * 0.48f
                            ),
                            radius = size.maxDimension * 0.48f,
                            center = Offset(w * 0.76f, h * 0.70f)
                        )
                    }
                }
                WallpaperPreset.DEEP_GRAPHITE -> {
                    val colors = if (isDark) {
                        listOf(Color(0xFF111319), Color(0xFF181B24), Color(0xFF0E1015))
                    } else {
                        listOf(Color(0xFFE2E8F0), Color(0xFFF1F5F9), Color(0xFFD6DEE8))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(colors))
                    )
                }
                WallpaperPreset.MINIMAL_OBSIDIAN, WallpaperPreset.CUSTOM_IMAGE -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (isDark) Color(0xFF050608) else Color(0xFFF1F5F9))
                    )
                }
            }
        }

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
