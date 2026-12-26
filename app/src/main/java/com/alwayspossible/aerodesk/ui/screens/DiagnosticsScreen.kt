// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.diagnostics.AeroDiagnostics
import com.alwayspossible.aerodesk.diagnostics.HealthCheckItem
import com.alwayspossible.aerodesk.diagnostics.HealthStatus
import com.alwayspossible.aerodesk.diagnostics.LogCategory
import com.alwayspossible.aerodesk.diagnostics.LogLevel
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette

/**
 * Dedicated Settings -> Diagnostics & Logs hub.
 * Provides a 1-screenshot dense Health Summary Grid, categorized live log tabs,
 * live self-check probe, clipboard copy, and .txt report export to Downloads.
 */
@Composable
fun DiagnosticsScreen(controller: AeroDeskController) {
    val palette = LocalAeroPalette.current
    val snap by AeroDiagnostics.state.collectAsState()
    val clipboard = LocalClipboardManager.current

    var selectedTab by remember { mutableStateOf(LogCategory.ERRORS_ONLY) }
    var screenshotView by remember { mutableStateOf(false) }
    var actionNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        controller.runDiagnosticsSelfCheck()
    }

    if (screenshotView) {
        // Dense zero-scroll single-screen layout: entire Health Summary + last 10 error lines
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0D0F14))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AeroDesk Diagnostics — Screenshot View",
                    color = Color.White,
                    fontFamily = AeroMonoFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
                AeroOutlinedButton(
                    text = "Exit View",
                    onClick = { screenshotView = false }
                )
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF141821),
                border = BorderStroke(1.dp, Color(0xFF2E3446)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    snap.healthItems.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { item ->
                                CompactHealthCell(item, modifier = Modifier.weight(1f))
                            }
                            if (pair.size == 1) {
                                Box(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF0A0B0F),
                border = BorderStroke(1.dp, Color(0xFF2E3446)),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                val recentErrors = snap.entries
                    .filter { it.level == LogLevel.ERROR || it.level == LogLevel.WARN }
                    .takeLast(10)
                Column(
                    modifier = Modifier.padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = "LAST 10 ERRORS / WARNINGS:",
                        color = Color(0xFFFBBF24),
                        fontFamily = AeroMonoFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (recentErrors.isEmpty()) {
                        Text(
                            text = "(no errors recorded)",
                            color = Color(0xFF34D399),
                            fontFamily = AeroMonoFamily,
                            fontSize = 9.sp
                        )
                    } else {
                        recentErrors.forEach { e ->
                            Text(
                                text = e.formatLine(),
                                color = if (e.level == LogLevel.ERROR) Color(0xFFF87171) else Color(0xFFFBBF24),
                                fontFamily = AeroMonoFamily,
                                fontSize = 8.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Diagnostics & Logs",
                    color = palette.textPrimary,
                    fontFamily = AeroSansFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Live health checks, ELF arch verification, native X11 engine state, and structured logs",
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp
                )
            }
        }

        // 1-Tap Toolbar Actions
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AeroButton(
                text = "Screenshot View",
                onClick = { screenshotView = true }
            )
            AeroOutlinedButton(
                text = "Run Self-Check",
                onClick = {
                    controller.runDiagnosticsSelfCheck()
                    actionNotice = "Self-check updated."
                }
            )
            AeroOutlinedButton(
                text = "Copy Report",
                onClick = {
                    clipboard.setText(AnnotatedString(AeroDiagnostics.buildPlainTextReport()))
                    actionNotice = "Copied report to clipboard."
                }
            )
            AeroOutlinedButton(
                text = "Save .txt to Downloads",
                onClick = {
                    AeroDiagnostics.saveReportToDownloads(controller.appContextRef())
                        .onSuccess { actionNotice = "Saved: ${it.absolutePath}" }
                        .onFailure { actionNotice = "Save failed: ${it.message}" }
                }
            )
            AeroOutlinedButton(
                text = "Clear Logs",
                textColor = palette.red,
                onClick = {
                    controller.clearAllDiagnosticsLogs()
                    actionNotice = "Logs and crash buffer cleared."
                }
            )
        }

        actionNotice?.let { msg ->
            Text(
                text = msg,
                color = palette.accent,
                fontFamily = AeroMonoFamily,
                fontSize = 10.sp
            )
        }

        // Health Summary Grid
        GlassCard {
            Text(
                text = "Health Summary Grid",
                color = palette.textPrimary,
                fontFamily = AeroSansFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                snap.healthItems.forEach { item ->
                    val statusColor = when (item.status) {
                        HealthStatus.OK -> Color(0xFF34D399)
                        HealthStatus.WARN -> Color(0xFFFBBF24)
                        HealthStatus.FAIL -> Color(0xFFF87171)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.sidebarBg, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = statusColor.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f)),
                            modifier = Modifier.width(42.dp)
                        ) {
                            Text(
                                text = item.status.name,
                                color = statusColor,
                                fontFamily = AeroMonoFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = item.label,
                            color = palette.textPrimary,
                            fontFamily = AeroSansFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(138.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.detail,
                            color = palette.textSecondary,
                            fontFamily = AeroMonoFamily,
                            fontSize = 10.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Categorized Live Log Tabs
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LogCategory.entries.forEach { tab ->
                val active = selectedTab == tab
                val count = AeroDiagnostics.filteredEntries(tab).size
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = if (active) palette.accent.copy(alpha = 0.22f) else palette.cardBg,
                    border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                    modifier = Modifier.clickable { selectedTab = tab }
                ) {
                    Text(
                        text = "${tab.label} ($count)",
                        color = if (active) palette.textPrimary else palette.textSecondary,
                        fontFamily = AeroSansFamily,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        val visibleLogs = AeroDiagnostics.filteredEntries(selectedTab)
        GlassCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 240.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF0A0B0F))
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (visibleLogs.isEmpty()) {
                    Text(
                        text = "No entries in ${selectedTab.label}.",
                        color = Color(0xFF9CA3AF),
                        fontFamily = AeroMonoFamily,
                        fontSize = 10.sp
                    )
                } else {
                    visibleLogs.forEach { entry ->
                        val color = when (entry.level) {
                            LogLevel.ERROR -> Color(0xFFF87171)
                            LogLevel.WARN -> Color(0xFFFBBF24)
                            LogLevel.INFO -> Color(0xFFE2E8F0)
                        }
                        Text(
                            text = entry.formatLine(),
                            color = color,
                            fontFamily = AeroMonoFamily,
                            fontSize = 9.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactHealthCell(
    item: HealthCheckItem,
    modifier: Modifier = Modifier
) {
    val c = when (item.status) {
        HealthStatus.OK -> Color(0xFF34D399)
        HealthStatus.WARN -> Color(0xFFFBBF24)
        HealthStatus.FAIL -> Color(0xFFF87171)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = when (item.status) {
                HealthStatus.OK -> "OK  "
                HealthStatus.WARN -> "WARN"
                HealthStatus.FAIL -> "FAIL"
            },
            color = c,
            fontFamily = AeroMonoFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${item.label}: ${item.detail}",
            color = Color(0xFFE2E8F0),
            fontFamily = AeroMonoFamily,
            fontSize = 8.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
