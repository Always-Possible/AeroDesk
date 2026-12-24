// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.alwayspossible.aerodesk.state.DesktopWindow
import com.alwayspossible.aerodesk.state.SnapLayout
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WindowFrame(
    window: DesktopWindow,
    isFocused: Boolean,
    workWidthDp: Float,
    workHeightDp: Float,
    onFocus: () -> Unit,
    onClose: () -> Unit,
    onMinimize: () -> Unit,
    onMaximize: () -> Unit,
    onSnap: (SnapLayout) -> Unit,
    onMove: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit,
    titleBarHeightDp: Float = 32f,
    headerContent: (@Composable RowScope.() -> Unit)? = null,
    titleBarActions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (window.minimized) return

    val palette = LocalAeroPalette.current
    val density = LocalDensity.current
    var snapMenuOpen by remember(window.id) { mutableStateOf(false) }

    // Subtle 160 ms scale (0.96 -> 1.0) + alpha entrance animation on open/restore
    val openAnim = remember(window.id, window.minimized) { Animatable(0.96f) }
    val alphaAnim = remember(window.id, window.minimized) { Animatable(0f) }
    LaunchedEffect(window.id, window.minimized) {
        openAnim.animateTo(1f, tween(durationMillis = 160))
    }
    LaunchedEffect(window.id, window.minimized) {
        alphaAnim.animateTo(1f, tween(durationMillis = 160))
    }

    val effectiveX = if (window.maximized) 0f else window.xDp.coerceIn(0f, (workWidthDp - 120f).coerceAtLeast(0f))
    val effectiveY = if (window.maximized) 0f else window.yDp.coerceIn(0f, (workHeightDp - 48f).coerceAtLeast(0f))
    val effectiveW = if (window.maximized) {
        workWidthDp.coerceAtLeast(260f)
    } else {
        window.widthDp.coerceIn(260f, (workWidthDp - effectiveX).coerceAtLeast(260f))
    }
    val effectiveH = if (window.maximized) {
        workHeightDp.coerceAtLeast(190f)
    } else {
        window.heightDp.coerceIn(190f, (workHeightDp - effectiveY).coerceAtLeast(190f))
    }

    val xPx = with(density) { effectiveX.dp.roundToPx() }
    val yPx = with(density) { effectiveY.dp.roundToPx() }
    val shape = RoundedCornerShape(if (window.maximized) 0.dp else 10.dp)
    val borderColor = if (isFocused) {
        if (palette.isDark) Color(0xFF4A5572) else palette.accent.copy(alpha = 0.7f)
    } else {
        if (palette.isDark) Color(0xFF282E3D) else palette.border
    }

    Surface(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .width(effectiveW.dp)
            .height(effectiveH.dp)
            .zIndex(window.zIndex.toFloat())
            .graphicsLayer {
                scaleX = openAnim.value
                scaleY = openAnim.value
                alpha = alphaAnim.value
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFocus
            ),
        shape = shape,
        color = palette.windowBg,
        border = BorderStroke(width = 1.dp, color = borderColor),
        shadowElevation = if (window.maximized) 0.dp else if (isFocused) 18.dp else 6.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Slim Windows 11 Mica/Acrylic Title Bar (double-tap toggles Maximize/Restore)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(titleBarHeightDp.dp)
                        .background(if (isFocused) palette.titleBarFocusedBg else palette.titleBarBg)
                        .pointerInput(window.id) {
                            detectTapGestures(
                                onTap = { onFocus() },
                                onDoubleTap = { onMaximize() }
                            )
                        }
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
                        .padding(start = 10.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AeroGlyphIcon(
                            glyph = window.kind.glyph,
                            size = 16.dp,
                            accent = palette.accent
                        )
                        if (headerContent != null) {
                            headerContent()
                        } else {
                            Text(
                                text = window.title,
                                color = palette.textPrimary,
                                fontFamily = AeroSansFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (titleBarActions != null) {
                            titleBarActions()
                        }

                        TitleBarButton(
                            onClick = onMinimize,
                            pressedTint = palette.hoverBg
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Minimize,
                                contentDescription = "Minimize",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }

                        // Single tap = instant Maximize/Restore; Long-press or chevron = visual Snap Layouts grid
                        Row(
                            modifier = Modifier
                                .height(28.dp)
                                .combinedClickable(
                                    onClick = onMaximize,
                                    onLongClick = { snapMenuOpen = !snapMenuOpen }
                                )
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (window.maximized) {
                                    Icons.Rounded.FilterNone
                                } else {
                                    Icons.Rounded.CropSquare
                                },
                                contentDescription = "Maximize or Restore",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Snap Layouts",
                                tint = palette.textSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { snapMenuOpen = !snapMenuOpen }
                            )
                        }

                        TitleBarButton(
                            onClick = onClose,
                            pressedTint = Color(0xFFE81123)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = palette.border)

                Box(modifier = Modifier.fillMaxSize()) {
                    content()

                    // In-shell Visual Windows 11 Snap Layouts Grid overlay (zero OEM serif DropdownMenu)
                    if (snapMenuOpen) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { snapMenuOpen = false }
                        ) {
                            VisualSnapLayoutsCard(
                                currentLayout = window.snapLayout,
                                onSelect = { layout ->
                                    snapMenuOpen = false
                                    onSnap(layout)
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 4.dp, end = 26.dp)
                            )
                        }
                    }
                }
            }

            // Right-edge resize handle (floating only)
            if (!window.maximized) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(6.dp)
                        .fillMaxHeight()
                        .padding(vertical = 28.dp)
                        .pointerInput(window.id) {
                            detectDragGestures(
                                onDragStart = { onFocus() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dwDp = with(density) { dragAmount.x.toDp().value }
                                    onResize(dwDp, 0f)
                                }
                            )
                        }
                )
                // Bottom-edge resize handle
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(6.dp)
                        .padding(horizontal = 28.dp)
                        .pointerInput(window.id) {
                            detectDragGestures(
                                onDragStart = { onFocus() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dhDp = with(density) { dragAmount.y.toDp().value }
                                    onResize(0f, dhDp)
                                }
                            )
                        }
                )
                // Visible tactile bottom-right resize grip
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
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
                        },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Canvas(modifier = Modifier.size(12.dp).padding(2.dp)) {
                        val c = palette.textSecondary.copy(alpha = 0.45f)
                        drawLine(c, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = 1.5f)
                        drawLine(c, Offset(size.width, size.height * 0.45f), Offset(size.width * 0.45f, size.height), strokeWidth = 1.5f)
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleBarButton(
    onClick: () -> Unit,
    pressedTint: Color,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 28.dp)
            .background(if (pressed) pressedTint else Color.Transparent, RoundedCornerShape(4.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
