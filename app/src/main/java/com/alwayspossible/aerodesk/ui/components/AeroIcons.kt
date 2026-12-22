// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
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
import androidx.compose.ui.graphics.Color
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
    WEB_APP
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
        val r = CornerRadius(this.size.width * 0.08f, this.size.height * 0.08f)

        drawRoundRect(
            color = accent.copy(alpha = 0.96f),
            topLeft = Offset(0f, 0f),
            size = Size(paneW, paneH),
            cornerRadius = r
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.80f),
            topLeft = Offset(paneW + gap, 0f),
            size = Size(paneW, paneH),
            cornerRadius = r
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.72f),
            topLeft = Offset(0f, paneH + gap),
            size = Size(paneW, paneH),
            cornerRadius = r
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.90f),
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
        DesktopGlyph.FILE_EXPLORER, DesktopGlyph.FOLDER -> {
            Canvas(modifier = Modifier.size(size)) {
                val w = this.size.width
                val h = this.size.height
                // Back folder tab
                drawRoundRect(
                    color = Color(0xFFD97706),
                    topLeft = Offset(w * 0.08f, h * 0.16f),
                    size = Size(w * 0.42f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
                )
                // Main golden folder body
                drawRoundRect(
                    color = Color(0xFFFBBF24),
                    topLeft = Offset(w * 0.08f, h * 0.26f),
                    size = Size(w * 0.84f, h * 0.58f),
                    cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
                )
                if (glyph == DesktopGlyph.FILE_EXPLORER) {
                    // Subtle Explorer blue binder clip at bottom
                    drawRoundRect(
                        color = Color(0xFF2563EB),
                        topLeft = Offset(w * 0.34f, h * 0.54f),
                        size = Size(w * 0.32f, h * 0.30f),
                        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                    )
                }
            }
        }
        DesktopGlyph.THIS_PC -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Computer,
                    contentDescription = null,
                    tint = Color(0xFF60A5FA),
                    modifier = Modifier.fillMaxSize(0.92f)
                )
            }
        }
        DesktopGlyph.RECYCLE_BIN -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.fillMaxSize(0.88f)
                )
            }
        }
        DesktopGlyph.TERMINAL -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.fillMaxSize(0.90f)
                )
            }
        }
        DesktopGlyph.TASK_MANAGER -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Insights,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.fillMaxSize(0.90f)
                )
            }
        }
        DesktopGlyph.SETTINGS -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    tint = Color(0xFFCBD5E1),
                    modifier = Modifier.fillMaxSize(0.90f)
                )
            }
        }
        DesktopGlyph.APPS_RUNTIMES -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = Color(0xFFA78BFA),
                    modifier = Modifier.fillMaxSize(0.90f)
                )
            }
        }
        DesktopGlyph.ABOUT -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.fillMaxSize(0.90f)
                )
            }
        }
        DesktopGlyph.DOCUMENT -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = Color(0xFF93C5FD),
                    modifier = Modifier.fillMaxSize(0.88f)
                )
            }
        }
        DesktopGlyph.BROWSER -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.fillMaxSize(0.90f)
                )
            }
        }
        DesktopGlyph.NOTEPAD -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = Color(0xFF60A5FA),
                    modifier = Modifier.fillMaxSize(0.92f)
                )
            }
        }
        DesktopGlyph.MUSIC -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFFF472B6),
                    modifier = Modifier.fillMaxSize(0.88f)
                )
            }
        }
        DesktopGlyph.WEB_APP -> {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.fillMaxSize(0.88f)
                )
            }
        }
    }
}
