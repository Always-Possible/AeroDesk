// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.MiscellaneousServices
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.state.TaskManagerTab
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.workspace.StorageFormatter

@Composable
fun TaskManagerScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current

    Row(modifier = Modifier.fillMaxSize()) {
        // Left Navigation Rail
        Column(
            modifier = Modifier
                .width(148.dp)
                .fillMaxHeight()
                .background(palette.sidebarBg)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TaskManagerTab.entries.forEach { tab ->
                val selected = state.taskManagerTab == tab
                val icon = when (tab) {
                    TaskManagerTab.PROCESSES -> Icons.Rounded.ListAlt
                    TaskManagerTab.PERFORMANCE -> Icons.Rounded.Insights
                    TaskManagerTab.SERVICES -> Icons.Rounded.MiscellaneousServices
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (selected) palette.accent.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { controller.setTaskManagerTab(tab) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (selected) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = tab.label,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        VerticalDivider(color = palette.border)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (state.taskManagerTab) {
                TaskManagerTab.PROCESSES -> {
                    Text("Running Apps & Processes", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

                    if (state.isLowMemoryWarning) {
                        GlassCard(borderColor = palette.amber.copy(alpha = 0.7f)) {
                            Text(
                                text = "Low Free Memory (< 1024 MiB) — Non-blocking Advisory",
                                color = palette.amber,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "New windows remain allowed; unfocused embedded VirtualDisplay sessions automatically throttle to 5 fps (paused when minimized).",
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("HostBridgeDaemon", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("Local Unix JSON-RPC service", color = palette.textSecondary, fontSize = 10.sp)
                            }
                            StatusPill(
                                text = if (state.hostBridgeRunning) "Running" else "Stopped",
                                color = if (state.hostBridgeRunning) palette.green else palette.red
                            )
                        }
                    }

                    state.backendCards.filter { it.running }.forEach { card ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(card.backend.displayName, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(card.lastLaunchMessage ?: "Active runtime service", color = palette.textSecondary, fontSize = 10.sp)
                                }
                                AeroOutlinedButton(
                                    text = "Stop Server",
                                    textColor = palette.red,
                                    onClick = { controller.stopBackend(card.backend.id) }
                                )
                            }
                        }
                    }

                    state.windows.forEach { win ->
                        val vdState = win.embeddedSessionId?.let { state.embeddedSessions[it] }
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(win.title, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    val detail = if (vdState != null) {
                                        "VD #${vdState.displayId} · ${vdState.encoderKind.label} · ${if (vdState.paused) "Paused" else "${vdState.currentFps} fps"} · ${vdState.socketName}"
                                    } else {
                                        if (win.minimized) "Minimized" else if (win.maximized) "Maximized" else "Floating"
                                    }
                                    Text(
                                        text = detail,
                                        color = palette.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                                AeroOutlinedButton(
                                    text = "End task",
                                    onClick = { controller.closeWindow(win.id) }
                                )
                            }
                        }
                    }
                }
                TaskManagerTab.PERFORMANCE -> {
                    Text("System Performance", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    val t = state.telemetry
                    val p = state.profile

                    GlassCard {
                        val usedMb = if (t != null) (t.totalRamMb - t.availableRamMb).coerceAtLeast(0L) else 0L
                        val ramRatio = if (t != null && t.totalRamMb > 0L) usedMb.toFloat() / t.totalRamMb.toFloat() else 0f

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Memory (RAM)", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (t != null) "${StorageFormatter.formatMb(usedMb)} / ${StorageFormatter.formatMb(t.totalRamMb)}" else "--",
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontFamily = AeroMonoFamily
                            )
                        }

                        // Live Canvas Sparkline
                        val samples = state.ramHistory.ifEmpty { listOf(ramRatio) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .background(palette.sidebarBg, RoundedCornerShape(6.dp))
                                .padding(6.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                // Subtle gridlines
                                listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                                    drawLine(
                                        color = palette.border,
                                        start = Offset(0f, h * frac),
                                        end = Offset(w, h * frac),
                                        strokeWidth = 1f
                                    )
                                }
                                if (samples.size >= 2) {
                                    val path = Path()
                                    val stepX = w / (samples.size - 1).coerceAtLeast(1)
                                    samples.forEachIndexed { idx, value ->
                                        val x = idx * stepX
                                        val y = h - (value.coerceIn(0f, 1f) * h)
                                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = path,
                                        color = palette.accent,
                                        style = Stroke(width = 3f)
                                    )
                                }
                            }
                        }

                        if (p != null) {
                            KeyValueRow("Runtime Soft Cap", "${StorageFormatter.formatMb(p.ramCapMb)} (${p.ramCapPercent}%)")
                        }
                    }

                    GlassCard {
                        Text("Storage, Battery & GPU", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (t != null) {
                            val storageRatio = if (t.totalStorageMb > 0L) {
                                (t.totalStorageMb - t.freeStorageMb).toFloat() / t.totalStorageMb.toFloat()
                            } else 0f
                            Text("Internal Storage (${StorageFormatter.formatMb(t.freeStorageMb)} free)", color = palette.textSecondary, fontSize = 11.sp)
                            LinearProgressIndicator(
                                progress = { storageRatio.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = palette.accent,
                                trackColor = palette.border
                            )
                            KeyValueRow("Battery", "${t.batteryPercent}% (${if (t.isCharging) "Charging" else "Discharging"})")
                            KeyValueRow("Thermal Status", t.thermalStatus)
                        }
                        if (p != null) {
                            KeyValueRow("GPU Renderer", p.gpuRenderer, monospaceValue = true)
                            KeyValueRow("GPU Family", p.gpuFamily.name, monospaceValue = true)
                        }
                    }
                }
                TaskManagerTab.SERVICES -> {
                    Text("AeroDesk Services", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    GlassCard {
                        KeyValueRow("Host Bridge Socket", state.hostBridgeSocketPath, monospaceValue = true)
                        KeyValueRow("Daemon State", if (state.hostBridgeRunning) "Active" else "Stopped")
                        KeyValueRow("shell.exec Gate", if (state.hostBridgeShellExecEnabled) "Enabled" else "Disabled (Safe Default)")
                        KeyValueRow("Privilege Provider", state.profile?.privilegeMode?.name ?: "STANDARD")
                        KeyValueRow("Privilege Detail", state.privilegeSnapshot?.statusDetail ?: "--")
                    }
                }
            }
        }
    }
}
