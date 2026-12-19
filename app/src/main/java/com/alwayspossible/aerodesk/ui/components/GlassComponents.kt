// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import kotlin.math.roundToInt

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAeroPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, borderColor ?: palette.border)
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    val resolvedColor = color ?: palette.accent
    Box(
        modifier = modifier
            .background(resolvedColor.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = resolvedColor,
            fontFamily = AeroSansFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    monospaceValue: Boolean = false,
    valueColor: Color? = null
) {
    val palette = LocalAeroPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontFamily = AeroSansFamily,
            fontSize = 12.sp,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            color = valueColor ?: palette.textPrimary,
            fontSize = 12.sp,
            fontFamily = if (monospaceValue) AeroMonoFamily else AeroSansFamily,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
fun AeroButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color? = null
) {
    val palette = LocalAeroPalette.current
    val bg = (containerColor ?: palette.accent).let { if (enabled) it else it.copy(alpha = 0.45f) }
    Surface(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(5.dp),
        color = bg
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = Color.White,
                fontFamily = AeroSansFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun AeroOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textColor: Color? = null
) {
    val palette = LocalAeroPalette.current
    val alpha = if (enabled) 1f else 0.45f
    Surface(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(5.dp),
        color = palette.sidebarBg,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = (textColor ?: palette.textPrimary).copy(alpha = alpha),
                fontFamily = AeroSansFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun SlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    val density = LocalDensity.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + ratio * span)
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val ratio = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + ratio * span)
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val totalPx = with(density) { maxWidth.toPx() }
        val thumbSizePx = with(density) { 12.dp.toPx() }
        val thumbOffsetX = ((totalPx - thumbSizePx) * fraction).roundToInt()

        // 4 dp track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .background(palette.accent)
            )
        }

        // Small 12 dp circular thumb
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetX, 0) }
                .size(12.dp)
                .background(palette.accent, CircleShape)
                .border(1.5.dp, Color.White, CircleShape)
        )
    }
}
