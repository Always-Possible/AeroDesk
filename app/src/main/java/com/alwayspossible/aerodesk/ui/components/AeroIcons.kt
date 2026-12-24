// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class DesktopGlyph {
    START_EMBLEM,
    THIS_PC,
    FILE_EXPLORER,
    RECYCLE_BIN,
    TERMINAL,
    TASK_MANAGER,
    SETTINGS,
    APPS_RUNTIMES,
    ABOUT,
    FOLDER,
    DOCUMENT,
    BROWSER,
    NOTEPAD,
    MUSIC,
    WEB_APP,
    VS_CODE,
    WINE_APP
}

@Composable
fun AeroStartEmblem(
    accent: Color,
    size: Dp = 20.dp
) {
    Canvas(modifier = Modifier.size(size)) {
        val gap = this.size.width * 0.08f
        val paneW = (this.size.width - gap) / 2f
        val paneH = (this.size.height - gap) / 2f
        val r = CornerRadius(this.size.width * 0.09f, this.size.height * 0.09f)

        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF60A5FA), Color(0xFF3B82F6))),
            topLeft = Offset(0f, 0f),
            size = Size(paneW, paneH),
            cornerRadius = r
        )
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF38BDF8), accent)),
            topLeft = Offset(paneW + gap, 0f),
            size = Size(paneW, paneH),
            cornerRadius = r
        )
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8))),
            topLeft = Offset(0f, paneH + gap),
            size = Size(paneW, paneH),
            cornerRadius = r
        )
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF0284C7))),
            topLeft = Offset(paneW + gap, paneH + gap),
            size = Size(paneW, paneH),
            cornerRadius = r
        )
    }
}

@Composable
fun AeroGlyphIcon(
    glyph: DesktopGlyph,
    size: Dp = 28.dp,
    accent: Color = Color(0xFF38BDF8)
) {
    when (glyph) {
        DesktopGlyph.START_EMBLEM -> AeroStartEmblem(accent = accent, size = size)

        DesktopGlyph.THIS_PC -> {
            // Original Fluent-inspired 3D-layered Monitor & Chassis emblem
            Canvas(modifier = Modifier.size(size)) {
                val w = this.size.width
                val h = this.size.height
                // Screen bezel
                drawRoundRect(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(w * 0.08f, h * 0.12f),
                    size = Size(w * 0.84f, h * 0.58f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
                )
                // Bright cyan/indigo display fill
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF1E40AF))
                    ),
                    topLeft = Offset(w * 0.13f, h * 0.17f),
                    size = Size(w * 0.74f, h * 0.48f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
                // Stand neck
                drawRoundRect(
                    color = Color(0xFF94A3B8),
                    topLeft = Offset(w * 0.42f, h * 0.70f),
                    size = Size(w * 0.16f, h * 0.11f),
                    cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
                )
                // Stand base
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFF64748B), Color(0xFFCBD5E1), Color(0xFF64748B))),
                    topLeft = Offset(w * 0.26f, h * 0.80f),
                    size = Size(w * 0.48f, h * 0.08f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
                )
            }
        }

        DesktopGlyph.FILE_EXPLORER, DesktopGlyph.FOLDER -> {
            Canvas(modifier = Modifier.size(size)) {
                val w = this.size.width
                val h = this.size.height
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFF59E0B), Color(0xFFD97706))),
                    topLeft = Offset(w * 0.08f, h * 0.15f),
                    size = Size(w * 0.44f, h * 0.22f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
                )
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B))),
                    topLeft = Offset(w * 0.08f, h * 0.25f),
                    size = Size(w * 0.84f, h * 0.59f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
                )
                if (glyph == DesktopGlyph.FILE_EXPLORER) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8))),
                        topLeft = Offset(w * 0.34f, h * 0.54f),
                        size = Size(w * 0.32f, h * 0.31f),
                        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                    )
                }
            }
        }

        DesktopGlyph.RECYCLE_BIN -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF475569), Color(0xFF1E293B)),
                icon = Icons.Rounded.DeleteOutline,
                iconTint = Color(0xFFE2E8F0)
            )
        }

        DesktopGlyph.TERMINAL -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF1E293B), Color(0xFF0F172A)),
                borderColor = Color(0xFF34D399),
                icon = Icons.Rounded.Terminal,
                iconTint = Color(0xFF34D399)
            )
        }

        DesktopGlyph.TASK_MANAGER -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF0EA5E9), Color(0xFF0369A1)),
                icon = Icons.Rounded.Insights,
                iconTint = Color.White
            )
        }

        DesktopGlyph.SETTINGS -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF64748B), Color(0xFF334155)),
                icon = Icons.Rounded.Settings,
                iconTint = Color.White
            )
        }

        DesktopGlyph.APPS_RUNTIMES -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF8B5CF6), Color(0xFF5B21B6)),
                icon = Icons.Rounded.Apps,
                iconTint = Color.White
            )
        }

        DesktopGlyph.ABOUT -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(accent, Color(0xFF1D4ED8)),
                icon = Icons.Rounded.Info,
                iconTint = Color.White
            )
        }

        DesktopGlyph.DOCUMENT -> {
            Canvas(modifier = Modifier.size(size)) {
                val w = this.size.width
                val h = this.size.height
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1))),
                    topLeft = Offset(w * 0.16f, h * 0.10f),
                    size = Size(w * 0.68f, h * 0.80f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
                )
                for (i in 0..2) {
                    val y = h * (0.34f + i * 0.16f)
                    drawRoundRect(
                        color = Color(0xFF3B82F6),
                        topLeft = Offset(w * 0.28f, y),
                        size = Size(w * if (i == 2) 0.30f else 0.44f, h * 0.07f),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
            }
        }

        DesktopGlyph.BROWSER -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB)),
                icon = Icons.Rounded.Public,
                iconTint = Color.White
            )
        }

        DesktopGlyph.NOTEPAD -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF60A5FA), Color(0xFF1D4ED8)),
                icon = Icons.Rounded.EditNote,
                iconTint = Color.White
            )
        }

        DesktopGlyph.MUSIC -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFFF43F5E), Color(0xFF9333EA)),
                icon = Icons.Rounded.MusicNote,
                iconTint = Color.White
            )
        }

        DesktopGlyph.WEB_APP -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(accent, Color(0xFF0F766E)),
                icon = Icons.Rounded.Language,
                iconTint = Color.White
            )
        }

        DesktopGlyph.VS_CODE -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF0EA5E9), Color(0xFF007ACC)),
                icon = Icons.Rounded.Code,
                iconTint = Color.White
            )
        }

        DesktopGlyph.WINE_APP -> {
            FluentRoundedBadge(
                size = size,
                colors = listOf(Color(0xFF7C3AED), Color(0xFF4F46E5)),
                icon = Icons.Rounded.DesktopWindows,
                iconTint = Color.White
            )
        }
    }
}

@Composable
private fun FluentRoundedBadge(
    size: Dp,
    colors: List<Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    borderColor: Color? = null
) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = this.size.width * 0.06f
            val r = CornerRadius(this.size.width * 0.24f, this.size.height * 0.24f)
            drawRoundRect(
                brush = Brush.linearGradient(colors),
                topLeft = Offset(pad, pad),
                size = Size(this.size.width - pad * 2, this.size.height - pad * 2),
                cornerRadius = r
            )
            if (borderColor != null) {
                drawRoundRect(
                    color = borderColor.copy(alpha = 0.7f),
                    topLeft = Offset(pad, pad),
                    size = Size(this.size.width - pad * 2, this.size.height - pad * 2),
                    cornerRadius = r,
                    style = Stroke(width = 1.5f)
                )
            } else {
                // Subtle top specular highlight
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(pad, pad),
                    size = Size(this.size.width - pad * 2, this.size.height - pad * 2),
                    cornerRadius = r,
                    style = Stroke(width = 1.2f)
                )
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.fillMaxSize(0.56f)
        )
    }
}
