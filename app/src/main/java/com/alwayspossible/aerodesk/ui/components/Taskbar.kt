// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.hostbridge.TelemetrySnapshot
import com.alwayspossible.aerodesk.state.DesktopWindow
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.theme.AeroColors

@Composable
fun Taskbar(
    windows: List<DesktopWindow>,
    startMenuOpen: Boolean,
    telemetry: TelemetrySnapshot?,
    onToggleStartMenu: () -> Unit,
    onOpenOrFocusKind: (WindowKind) -> Unit,
    onToggleTray: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = AeroColors.GlassSurfaceElevated,
        border = BorderStroke(1.dp, AeroColors.GlassBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Centered/left-balanced Start + Pinned Desktop Icons
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TaskbarIconButton(
                    icon = Icons.Rounded.GridView,
                    label = "Start",
                    active = startMenuOpen,
                    tint = AeroColors.AccentCyan,
                    onClick = onToggleStartMenu
                )

                WindowKind.entries.filter { kind ->
                    kind != WindowKind.ABOUT || windows.any { it.kind == WindowKind.ABOUT }
                }.forEach { kind ->
                    val matching = windows.firstOrNull { it.kind == kind }
                    val isOpen = matching != null
                    val isVisible = matching != null && !matching.minimized
                    TaskbarIconButton(
                        icon = iconForKind(kind),
                        label = shortLabel(kind),
                        active = isVisible,
                        hasIndicator = isOpen,
                        onClick = { onOpenOrFocusKind(kind) }
                    )
                }
            }

            // Live System Tray
            Surface(
                modifier = Modifier.clickable(onClick = onToggleTray),
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, AeroColors.GlassBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val bat = telemetry?.batteryPercent ?: -1
                    val charging = telemetry?.isCharging == true
                    Icon(
                        imageVector = if (charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                        contentDescription = "Battery",
                        tint = if (charging) AeroColors.AccentGreen else AeroColors.AccentCyanSoft,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (bat >= 0) "$bat%" else "--%",
                        color = AeroColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )

                    val freeRamGb = telemetry?.let { "%.1fG".format(it.availableRamMb / 1024f) } ?: "--"
                    Text(
                        text = "RAM $freeRamGb",
                        color = AeroColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SystemTrayPopup(
    telemetry: TelemetrySnapshot?,
    hostBridgeRunning: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .widthIn(min = 240.dp, max = 320.dp)
            .padding(end = 12.dp, bottom = 74.dp),
        shape = RoundedCornerShape(16.dp),
        color = AeroColors.GlassSurfaceElevated,
        border = BorderStroke(1.dp, AeroColors.GlassBorder),
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "System Tray Telemetry",
                    color = AeroColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Close",
                    color = AeroColors.AccentCyan,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable(onClick = onClose)
                )
            }

            KeyValueRow(
                label = "Battery",
                value = if (telemetry != null && telemetry.batteryPercent >= 0) {
                    "${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"})"
                } else {
                    "Unavailable"
                }
            )
            KeyValueRow(
                label = "Memory",
                value = telemetry?.let { "${it.availableRamMb} / ${it.totalRamMb} MB free" } ?: "--"
            )
            KeyValueRow(
                label = "Storage",
                value = telemetry?.let { "${it.freeStorageMb} / ${it.totalStorageMb} MB free" } ?: "--"
            )
            KeyValueRow(
                label = "Thermal",
                value = telemetry?.thermalStatus ?: "UNKNOWN"
            )
            KeyValueRow(
                label = "Host Bridge",
                value = if (hostBridgeRunning) "Unix Socket Active" else "Stopped",
                valueColor = if (hostBridgeRunning) AeroColors.AccentGreen else AeroColors.AccentAmber
            )
        }
    }
}

@Composable
private fun TaskbarIconButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    hasIndicator: Boolean = active,
    tint: Color = AeroColors.TextPrimary,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .background(
                color = if (active) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) AeroColors.AccentCyan else tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = if (active) AeroColors.TextPrimary else AeroColors.TextSecondary,
            fontSize = 10.sp
        )
        if (hasIndicator) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(width = 14.dp, height = 2.dp)
                    .background(
                        color = if (active) AeroColors.AccentCyan else AeroColors.TextSecondary,
                        shape = RoundedCornerShape(1.dp)
                    )
            )
        }
    }
}

private fun iconForKind(kind: WindowKind): ImageVector = when (kind) {
    WindowKind.PROFILER -> Icons.Rounded.Memory
    WindowKind.EXPLORER -> Icons.Rounded.Folder
    WindowKind.BACKENDS -> Icons.Rounded.Terminal
    WindowKind.SETTINGS -> Icons.Rounded.Settings
    WindowKind.ABOUT -> Icons.Rounded.Info
}

private fun shortLabel(kind: WindowKind): String = when (kind) {
    WindowKind.PROFILER -> "Profiler"
    WindowKind.EXPLORER -> "Files"
    WindowKind.BACKENDS -> "Runtimes"
    WindowKind.SETTINGS -> "Settings"
    WindowKind.ABOUT -> "About"
}
