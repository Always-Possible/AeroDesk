// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.components.StartMenuDrawer
import com.alwayspossible.aerodesk.ui.components.SystemTrayPopup
import com.alwayspossible.aerodesk.ui.components.Taskbar
import com.alwayspossible.aerodesk.ui.components.WindowFrame
import com.alwayspossible.aerodesk.ui.screens.AboutScreen
import com.alwayspossible.aerodesk.ui.screens.BackendsAndPacksScreen
import com.alwayspossible.aerodesk.ui.screens.DeviceProfilerScreen
import com.alwayspossible.aerodesk.ui.screens.FileExplorerScreen
import com.alwayspossible.aerodesk.ui.screens.SettingsScreen
import com.alwayspossible.aerodesk.ui.theme.AeroColors

@Composable
fun AeroDeskShell(controller: AeroDeskController) {
    val state by controller.uiState.collectAsState()
    val focusedWindowId = state.windows
        .filterNot { it.minimized }
        .maxByOrNull { it.zIndex }
        ?.id

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AeroColors.AmoledBlack)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0x1F38BDF8),
                        Color.Transparent
                    ),
                    radius = 900f
                )
            )
            .systemBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Desktop Workspace Canvas
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { controller.dismissOverlays() }
                    )
            ) {
                val desktopWidthDp = maxWidth.value
                val desktopHeightDp = maxHeight.value

                // Desktop Icons column
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DesktopShortcutIcon(
                        label = "Device Profiler",
                        icon = Icons.Rounded.Memory,
                        onClick = { controller.openWindow(WindowKind.PROFILER) }
                    )
                    DesktopShortcutIcon(
                        label = "Explorer (Z:\\)",
                        icon = Icons.Rounded.Folder,
                        onClick = { controller.openWindow(WindowKind.EXPLORER) }
                    )
                    DesktopShortcutIcon(
                        label = "Runtimes & Packs",
                        icon = Icons.Rounded.Terminal,
                        onClick = { controller.openWindow(WindowKind.BACKENDS) }
                    )
                    DesktopShortcutIcon(
                        label = "Settings",
                        icon = Icons.Rounded.Settings,
                        onClick = { controller.openWindow(WindowKind.SETTINGS) }
                    )
                }

                // Watermark label in bottom-right of desktop canvas
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "AeroDesk",
                        color = Color.White.copy(alpha = 0.22f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Powered by Always Possible · v${BuildConfig.VERSION_NAME}",
                        color = Color.White.copy(alpha = 0.14f),
                        fontSize = 11.sp
                    )
                }

                // Floating draggable & resizable windows sorted by zIndex
                state.windows.sortedBy { it.zIndex }.forEach { window ->
                    WindowFrame(
                        window = window,
                        isFocused = window.id == focusedWindowId,
                        desktopWidthDp = desktopWidthDp,
                        desktopHeightDp = desktopHeightDp,
                        onFocus = { controller.focusWindow(window.id) },
                        onClose = { controller.closeWindow(window.id) },
                        onMinimize = { controller.toggleMinimize(window.id) },
                        onMaximize = { controller.toggleMaximize(window.id) },
                        onMove = { dx, dy ->
                            controller.moveWindow(window.id, dx, dy, desktopWidthDp, desktopHeightDp)
                        },
                        onResize = { dw, dh ->
                            controller.resizeWindow(window.id, dw, dh, desktopWidthDp, desktopHeightDp)
                        }
                    ) {
                        when (window.kind) {
                            WindowKind.PROFILER -> DeviceProfilerScreen(
                                isProfiling = state.isProfiling,
                                profile = state.profile,
                                privilegeSnapshot = state.privilegeSnapshot,
                                onRefresh = { controller.refreshProfile() }
                            )
                            WindowKind.EXPLORER -> FileExplorerScreen(
                                currentRelativePath = state.explorerCurrentRelativePath,
                                entries = state.explorerEntries,
                                error = state.explorerError,
                                onNavigate = { path -> controller.refreshExplorer(path) }
                            )
                            WindowKind.BACKENDS -> BackendsAndPacksScreen(
                                backendCards = state.backendCards,
                                packManifest = state.packManifest,
                                manifestError = state.manifestError,
                                onPrepareBackend = { id -> controller.prepareBackend(id) },
                                onLaunchBackendStub = { id -> controller.launchBackendStub(id) }
                            )
                            WindowKind.SETTINGS -> SettingsScreen(
                                forceUnrootedTestMode = state.forceUnrootedTestMode,
                                shellExecEnabled = state.hostBridgeShellExecEnabled,
                                hostBridgeRunning = state.hostBridgeRunning,
                                hostBridgeSocketPath = state.hostBridgeSocketPath,
                                hostBridgeTokenPreview = state.hostBridgeTokenPreview,
                                hostBridgeLog = state.hostBridgeLog,
                                phantomProcessGuide = state.phantomProcessGuide,
                                onToggleForceUnrooted = { controller.setForceUnrootedTestMode(it) },
                                onToggleShellExec = { controller.setHostBridgeShellExecEnabled(it) },
                                onTestRpc = { method, params ->
                                    controller.runHostBridgeRpcTest(method, params)
                                },
                                onOpenAbout = { controller.openWindow(WindowKind.ABOUT) }
                            )
                            WindowKind.ABOUT -> AboutScreen()
                        }
                    }
                }
            }

            // Bottom Windows 11-inspired Taskbar
            Taskbar(
                windows = state.windows,
                startMenuOpen = state.startMenuOpen,
                telemetry = state.telemetry,
                onToggleStartMenu = { controller.toggleStartMenu() },
                onOpenOrFocusKind = { kind -> controller.openWindow(kind) },
                onToggleTray = { controller.toggleTrayExpanded() }
            )
        }

        if (state.startMenuOpen) {
            StartMenuDrawer(
                profile = state.profile,
                onSelectWindow = { kind -> controller.openWindow(kind) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        if (state.trayExpanded) {
            SystemTrayPopup(
                telemetry = state.telemetry,
                hostBridgeRunning = state.hostBridgeRunning,
                onClose = { controller.dismissOverlays() },
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }
}

@Composable
private fun DesktopShortcutIcon(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = AeroColors.AccentCyanSoft,
            modifier = Modifier.size(26.dp)
        )
        Text(
            text = label,
            color = AeroColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
