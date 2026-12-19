// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.alwayspossible.aerodesk.state.DesktopWindow
import com.alwayspossible.aerodesk.ui.theme.AeroColors

@Composable
fun WindowFrame(
    window: DesktopWindow,
    isFocused: Boolean,
    desktopWidthDp: Float,
    desktopHeightDp: Float,
    onFocus: () -> Unit,
    onClose: () -> Unit,
    onMinimize: () -> Unit,
    onMaximize: () -> Unit,
    onMove: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit,
    content: @Composable () -> Unit
) {
    if (window.minimized) return

    val density = LocalDensity.current
    val effectiveX = if (window.maximized) 6f else window.xDp.coerceIn(0f, (desktopWidthDp - 120f).coerceAtLeast(0f))
    val effectiveY = if (window.maximized) 6f else window.yDp.coerceIn(0f, (desktopHeightDp - 80f).coerceAtLeast(0f))
    val effectiveW = if (window.maximized) {
        (desktopWidthDp - 12f).coerceAtLeast(260f)
    } else {
        window.widthDp.coerceIn(260f, (desktopWidthDp - effectiveX).coerceAtLeast(260f))
    }
    val effectiveH = if (window.maximized) {
        (desktopHeightDp - 12f).coerceAtLeast(220f)
    } else {
        window.heightDp.coerceIn(220f, (desktopHeightDp - effectiveY).coerceAtLeast(220f))
    }

    val xPx = with(density) { effectiveX.dp.roundToPx() }
    val yPx = with(density) { effectiveY.dp.roundToPx() }

    Surface(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .width(effectiveW.dp)
            .height(effectiveH.dp)
            .zIndex(window.zIndex.toFloat())
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFocus
            ),
        shape = RoundedCornerShape(16.dp),
        color = AeroColors.GlassSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isFocused) AeroColors.GlassBorderFocused else AeroColors.GlassBorder
        ),
        shadowElevation = if (isFocused) 18.dp else 8.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Draggable Title Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = if (isFocused) 0.06f else 0.03f))
                        .pointerInput(window.id, window.maximized) {
                            detectDragGestures(
                                onDragStart = { onFocus() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dxDp = with(density) { dragAmount.x.toDp().value }
                                    val dyDp = with(density) { dragAmount.y.toDp().value }
                                    onMove(dxDp, dyDp)
                                }
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = window.title,
                        color = AeroColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WindowCaptionButton(
                            icon = Icons.Rounded.Minimize,
                            contentDescription = "Minimize",
                            tint = AeroColors.TextSecondary,
                            onClick = onMinimize
                        )
                        WindowCaptionButton(
                            icon = if (window.maximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare,
                            contentDescription = "Maximize",
                            tint = AeroColors.TextSecondary,
                            onClick = onMaximize
                        )
                        WindowCaptionButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = AeroColors.AccentRed,
                            onClick = onClose
                        )
                    }
                }

                HorizontalDivider(color = AeroColors.GlassBorder)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                ) {
                    content()
                }
            }

            // Corner Resize Grip (when not maximized)
            if (!window.maximized) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(26.dp)
                        .pointerInput(window.id) {
                            detectDragGestures(
                                onDragStart = { onFocus() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dwDp = with(density) { dragAmount.x.toDp().value }
                                    val dhDp = with(density) { dragAmount.y.toDp().value }
                                    onResize(dwDp, dhDp)
                                }
                            )
                        }
                        .padding(6.dp),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(AeroColors.AccentCyan.copy(alpha = 0.55f), CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun WindowCaptionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .background(Color.White.copy(alpha = 0.06f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
    }
}
