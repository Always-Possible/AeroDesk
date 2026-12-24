// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.state.SnapLayout
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette

/**
 * In-shell Fluent Dark/Light overlay panel that inherits AeroDesk's scaled
 * LocalDensity and FontFamily.SansSerif (unlike Android popup DropdownMenu windows).
 */
@Composable
fun FluentMenuPanel(
    width: Dp = 200.dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAeroPalette.current
    val bg = if (palette.isDark) Color(0xF71B1E28) else Color(0xF7F5F7FA)
    val borderColor = if (palette.isDark) Color(0xFF2E3446) else Color(0xFFCBD5E1)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 12.dp,
        modifier = modifier
            .width(width)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            content = content
        )
    }
}

@Composable
fun FluentMenuRow(
    label: String,
    icon: ImageVector? = null,
    trailing: String? = null,
    enabled: Boolean = true,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    val fg = when {
        !enabled -> palette.textSecondary.copy(alpha = 0.45f)
        tint != null -> tint
        else -> palette.textPrimary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(29.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) (tint ?: palette.textSecondary) else palette.textSecondary.copy(alpha = 0.35f),
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            color = fg,
            fontFamily = AeroSansFamily,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Text(
                text = trailing,
                color = palette.textSecondary,
                fontFamily = AeroSansFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun FluentMenuDivider() {
    val palette = LocalAeroPalette.current
    val dividerColor = if (palette.isDark) Color(0xFF2E3446) else Color(0xFFE2E8F0)
    HorizontalDivider(
        thickness = 1.dp,
        color = dividerColor,
        modifier = Modifier.padding(vertical = 3.dp, horizontal = 8.dp)
    )
}

/**
 * Compact visual Windows 11 Snap Layouts picker (212 dp wide):
 * Split 50/50, Split 60/40, 4-Quadrant Grid, and Fullscreen.
 */
@Composable
fun VisualSnapLayoutsCard(
    currentLayout: SnapLayout,
    onSelect: (SnapLayout) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    val bg = if (palette.isDark) Color(0xF71B1E28) else Color(0xF7F5F7FA)
    val borderColor = if (palette.isDark) Color(0xFF2E3446) else Color(0xFFCBD5E1)
    val accent = Color(0xFF4CC2FF)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 14.dp,
        modifier = modifier
            .width(214.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 50/50 Split
                SnapPreviewGroup(modifier = Modifier.weight(1f).height(46.dp)) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        SnapZone(
                            active = currentLayout == SnapLayout.LEFT_HALF,
                            accent = accent,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) { onSelect(SnapLayout.LEFT_HALF) }
                        SnapZone(
                            active = currentLayout == SnapLayout.RIGHT_HALF,
                            accent = accent,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) { onSelect(SnapLayout.RIGHT_HALF) }
                    }
                }

                // 60/40 Split
                SnapPreviewGroup(modifier = Modifier.weight(1f).height(46.dp)) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        SnapZone(
                            active = currentLayout == SnapLayout.LEFT_60,
                            accent = accent,
                            modifier = Modifier.weight(0.6f).fillMaxHeight()
                        ) { onSelect(SnapLayout.LEFT_60) }
                        SnapZone(
                            active = currentLayout == SnapLayout.RIGHT_40,
                            accent = accent,
                            modifier = Modifier.weight(0.4f).fillMaxHeight()
                        ) { onSelect(SnapLayout.RIGHT_40) }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 4-Quadrant Grid
                SnapPreviewGroup(modifier = Modifier.weight(1f).height(46.dp)) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            SnapZone(
                                active = currentLayout == SnapLayout.TOP_LEFT,
                                accent = accent,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) { onSelect(SnapLayout.TOP_LEFT) }
                            SnapZone(
                                active = currentLayout == SnapLayout.TOP_RIGHT,
                                accent = accent,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) { onSelect(SnapLayout.TOP_RIGHT) }
                        }
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            SnapZone(
                                active = currentLayout == SnapLayout.BOTTOM_LEFT,
                                accent = accent,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) { onSelect(SnapLayout.BOTTOM_LEFT) }
                            SnapZone(
                                active = currentLayout == SnapLayout.BOTTOM_RIGHT,
                                accent = accent,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) { onSelect(SnapLayout.BOTTOM_RIGHT) }
                        }
                    }
                }

                // Fullscreen
                SnapPreviewGroup(modifier = Modifier.weight(1f).height(46.dp)) {
                    SnapZone(
                        active = currentLayout == SnapLayout.FULL,
                        accent = accent,
                        modifier = Modifier.fillMaxSize()
                    ) { onSelect(SnapLayout.FULL) }
                }
            }
        }
    }
}

@Composable
private fun SnapPreviewGroup(
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalAeroPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (palette.isDark) Color(0xFF101218) else Color(0xFFE2E8F0))
            .padding(3.dp)
    ) {
        content()
    }
}

@Composable
private fun SnapZone(
    active: Boolean,
    accent: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    val fill = if (active) accent.copy(alpha = 0.72f) else if (palette.isDark) Color(0xFF282D3B) else Color(0xFFFFFFFF)
    val stroke = if (active) accent else if (palette.isDark) Color(0xFF3E465C) else Color(0xFF94A3B8)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(fill)
            .border(1.dp, stroke, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
    )
}
