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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.alwayspossible.aerodesk.backend.WineBackend
import com.alwayspossible.aerodesk.backend.WineDisplayEndpoint
import com.alwayspossible.aerodesk.manifests.PackInstallState
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroGlyphIcon
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.DesktopGlyph
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.wine.NativeRfbView
import com.alwayspossible.aerodesk.ui.wine.RfbConnectionState
import com.alwayspossible.aerodesk.workspace.StorageFormatter

private val WINE_BG = Color(0xFF14151B)
private val WINE_CARD = Color(0xFF1D1F27)
private val WINE_BORDER = Color(0xFF343846)
private val WINE_ACCENT = Color(0xFF7C3AED)

/**
 * Native AeroDesk floating window for Windows apps & Wine Desktop.
 * Renders directly over loopback RFB 3.8 via [NativeRfbView] (SurfaceView) —
 * zero AeroBrowser, zero websockify, and zero noVNC chrome.
 */
@Composable
fun WineAppWindowScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController,
    windowTitle: String,
    targetExePath: String?,
    keyboardToolbarOpen: Boolean,
    logOverlayOpen: Boolean,
    onDismissLogOverlay: () -> Unit,
    onCloseKeyboardToolbar: () -> Unit
) {
    val packState = state.packStates[WineBackend.PACK_ID] ?: PackInstallState.NOT_INSTALLED
    val pack = state.packManifest?.packs?.firstOrNull { it.id == WineBackend.PACK_ID }
    val progress = state.packProgress[WineBackend.PACK_ID]
    val packMsg = state.packStatusMessages[WineBackend.PACK_ID]
    val card = state.backendCards.firstOrNull { it.backend.id == "wine-desktop" }
    val isRunning = card?.running == true

    var rfbState by remember { mutableStateOf<RfbConnectionState?>(null) }
    var rfbViewRef by remember { mutableStateOf<NativeRfbView?>(null) }
    var ctrlSticky by remember { mutableStateOf(false) }
    var altSticky by remember { mutableStateOf(false) }
    var shiftSticky by remember { mutableStateOf(false) }
    var autoLaunchedExe by remember(targetExePath) { mutableStateOf(false) }
    var dismissedAutoError by remember { mutableStateOf(false) }

    val wineErrorLines = remember(state.backendLogs) {
        state.backendLogs.filter { line ->
            (line.startsWith("[wine]") || line.startsWith("[wine-desktop]") ||
                line.startsWith("[x11vnc]") || line.startsWith("[xvfb]")) &&
                (line.contains("error", ignoreCase = true) ||
                    line.contains("cannot execute", ignoreCase = true) ||
                    line.contains("exec format", ignoreCase = true) ||
                    line.contains("not found", ignoreCase = true) ||
                    line.contains("missing", ignoreCase = true) ||
                    line.contains("segmentation fault", ignoreCase = true) ||
                    line.contains("failed", ignoreCase = true))
        }
    }
    val showDiagnosticOverlay = logOverlayOpen || (isRunning && wineErrorLines.isNotEmpty() && !dismissedAutoError)

    LaunchedEffect(packState, targetExePath) {
        if (packState == PackInstallState.INSTALLED && !autoLaunchedExe) {
            autoLaunchedExe = true
            controller.launchBackend("wine-desktop", command = targetExePath)
        }
    }

    LaunchedEffect(ctrlSticky, altSticky, shiftSticky, rfbViewRef) {
        rfbViewRef?.setStickyModifiers(ctrlSticky, altSticky, shiftSticky)
    }

    LaunchedEffect(keyboardToolbarOpen, rfbViewRef) {
        if (keyboardToolbarOpen) {
            rfbViewRef?.toggleSoftKeyboard()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            rfbViewRef?.disconnect()
            rfbViewRef = null
        }
    }

    val endpoint = controller.wineDisplayEndpoint()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WINE_BG)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when {
                packState != PackInstallState.INSTALLED -> {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WINE_CARD,
                        border = BorderStroke(1.dp, WINE_BORDER),
                        modifier = Modifier.widthIn(min = 280.dp, max = 420.dp).padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AeroGlyphIcon(DesktopGlyph.WINE_APP, size = 40.dp, accent = WINE_ACCENT)
                            Text(
                                text = windowTitle,
                                color = Color.White,
                                fontFamily = AeroSansFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Install the Adreno Turnip + Wine WoW64 + Box64 + DXVK pack to run Windows apps natively inside AeroDesk.",
                                color = Color(0xFFBDBDBD),
                                fontFamily = AeroSansFamily,
                                fontSize = 11.sp
                            )
                            if (progress != null) {
                                val ratio = if (progress.totalBytes > 0L) {
                                    (progress.bytesRead.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else 0.4f
                                Text(
                                    text = "${progress.phase}: ${StorageFormatter.formatBytes(progress.bytesRead)}" +
                                        if (progress.totalBytes > 0L) " / ${StorageFormatter.formatBytes(progress.totalBytes)}" else "",
                                    color = Color(0xFFC4B5FD),
                                    fontSize = 10.sp
                                )
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = WINE_ACCENT,
                                    trackColor = WINE_BORDER,
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(2.dp))
                                )
                            } else if (pack != null) {
                                AeroButton(
                                    text = "Install Wine Pack (${pack.approxSizeMb} MiB)",
                                    onClick = { controller.downloadAndVerifyPack(pack) }
                                )
                            }
                            if (!packMsg.isNullOrBlank()) {
                                Text(packMsg, color = Color(0xFF9CA3AF), fontSize = 10.sp)
                            }
                        }
                    }
                }

                !isRunning -> {
                    val latestLog = state.backendLogs.lastOrNull {
                        it.startsWith("[wine-desktop]") || it.startsWith("[wine]") || it.startsWith("[x11vnc]") || it.startsWith("[xvfb]")
                    }
                    Column(
                        modifier = Modifier.widthIn(max = 440.dp).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AeroGlyphIcon(DesktopGlyph.WINE_APP, size = 40.dp, accent = WINE_ACCENT)
                        CircularProgressIndicator(
                            color = WINE_ACCENT,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (targetExePath != null) "Starting $windowTitle..." else "Starting Wine Desktop...",
                            color = Color.White,
                            fontFamily = AeroSansFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = latestLog ?: card?.lastLaunchMessage ?: "Preparing Xvfb, x11vnc (127.0.0.1:5900), Wine & Box64...",
                            color = Color(0xFF9CA3AF),
                            fontFamily = AeroMonoFamily,
                            fontSize = 10.sp
                        )
                        if (card?.lastLaunchMessage != null) {
                            AeroButton(
                                text = "Retry",
                                onClick = { controller.launchBackend("wine-desktop", command = targetExePath) }
                            )
                        }
                    }
                }

                endpoint is WineDisplayEndpoint.RfbLoopback -> {
                    AndroidView(
                        factory = { ctx ->
                            NativeRfbView(ctx).apply {
                                onStatusChange = { next -> rfbState = next }
                                connect(endpoint.host, endpoint.port)
                                rfbViewRef = this
                            }
                        },
                        update = { view ->
                            rfbViewRef = view
                            view.connect(endpoint.host, endpoint.port)
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    val errState = rfbState as? RfbConnectionState.Error
                    if (errState != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = WINE_CARD.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, WINE_BORDER),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Display disconnected",
                                    color = Color.White,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = errState.message,
                                    color = Color(0xFFF59E0B),
                                    fontFamily = AeroMonoFamily,
                                    fontSize = 10.sp
                                )
                                AeroOutlinedButton(
                                    text = "Reconnect",
                                    onClick = { rfbViewRef?.connect(endpoint.host, endpoint.port) }
                                )
                            }
                        }
                    }

                    if (showDiagnosticOverlay) {
                        val fileLogs = remember(logOverlayOpen, state.backendLogs.size) {
                            controller.readWineDiagnosticLogs()
                        }
                        val lines = if (fileLogs.isNotEmpty()) fileLogs else state.backendLogs.takeLast(20)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xF512141B),
                            border = BorderStroke(1.dp, Color(0xFF4A5572)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (wineErrorLines.isNotEmpty()) "Wine Diagnostics (Error Detected)" else "Wine Runtime Log",
                                        color = if (wineErrorLines.isNotEmpty()) Color(0xFFFBBF24) else Color.White,
                                        fontFamily = AeroSansFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AeroOutlinedButton(
                                            text = "Retry",
                                            onClick = {
                                                dismissedAutoError = true
                                                controller.launchBackend("wine-desktop", command = targetExePath)
                                            }
                                        )
                                        AeroOutlinedButton(
                                            text = "Dismiss",
                                            onClick = {
                                                dismissedAutoError = true
                                                onDismissLogOverlay()
                                            }
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(104.dp)
                                        .background(Color(0xFF0A0B0F), RoundedCornerShape(4.dp))
                                        .verticalScroll(rememberScrollState())
                                        .padding(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (lines.isEmpty()) {
                                        Text(
                                            text = "No log lines yet.",
                                            color = Color(0xFF9CA3AF),
                                            fontFamily = AeroMonoFamily,
                                            fontSize = 9.5.sp
                                        )
                                    } else {
                                        lines.forEach { l ->
                                            Text(
                                                text = l,
                                                color = Color(0xFFE2E8F0),
                                                fontFamily = AeroMonoFamily,
                                                fontSize = 9.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Text(
                        text = "Native X11 socket renderer will be attached in Phase 2.",
                        color = Color(0xFF9CA3AF),
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Compact optional keyboard/modifier bar (hidden until title-bar Keyboard button is tapped)
        if (keyboardToolbarOpen && isRunning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(Color(0xFF1A1C24))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RfbKeyChip("Keyboard", active = false) { rfbViewRef?.toggleSoftKeyboard() }
                RfbKeyChip("Esc", active = false) { rfbViewRef?.sendSpecialKey(NativeRfbView.KEYSYM_ESCAPE) }
                RfbKeyChip("Tab", active = false) { rfbViewRef?.sendSpecialKey(NativeRfbView.KEYSYM_TAB) }
                RfbKeyChip("Ctrl", active = ctrlSticky) { ctrlSticky = !ctrlSticky }
                RfbKeyChip("Alt", active = altSticky) { altSticky = !altSticky }
                RfbKeyChip("Shift", active = shiftSticky) { shiftSticky = !shiftSticky }
                RfbKeyChip("Enter", active = false) { rfbViewRef?.sendSpecialKey(NativeRfbView.KEYSYM_RETURN) }
                RfbKeyChip("←", active = false) { rfbViewRef?.sendSpecialKey(NativeRfbView.KEYSYM_LEFT) }
                RfbKeyChip("↑", active = false) { rfbViewRef?.sendSpecialKey(NativeRfbView.KEYSYM_UP) }
                RfbKeyChip("↓", active = false) { rfbViewRef?.sendSpecialKey(NativeRfbView.KEYSYM_DOWN) }
                RfbKeyChip("→", active = false) { rfbViewRef?.sendSpecialKey(NativeRfbView.KEYSYM_RIGHT) }
                RfbKeyChip("Hide", active = false) { onCloseKeyboardToolbar() }
            }
        }
    }
}

@Composable
private fun RfbKeyChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (active) WINE_ACCENT else WINE_CARD,
        border = BorderStroke(1.dp, if (active) Color(0xFFA78BFA) else WINE_BORDER),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontFamily = AeroSansFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
