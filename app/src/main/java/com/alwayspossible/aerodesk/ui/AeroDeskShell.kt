// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.SettingsCategory
import com.alwayspossible.aerodesk.state.TaskbarAlignment
import com.alwayspossible.aerodesk.state.ThemeMode
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.components.CalendarNotificationFlyout
import com.alwayspossible.aerodesk.ui.components.DesktopSurface
import com.alwayspossible.aerodesk.ui.components.HiddenTrayFlyout
import com.alwayspossible.aerodesk.ui.components.LockScreenOverlay
import com.alwayspossible.aerodesk.ui.components.QuickSettingsFlyout
import com.alwayspossible.aerodesk.ui.components.StartMenuOverlay
import com.alwayspossible.aerodesk.ui.components.TaskViewOverlay
import com.alwayspossible.aerodesk.ui.components.Taskbar
import com.alwayspossible.aerodesk.ui.components.WallpaperBackground
import com.alwayspossible.aerodesk.ui.components.WindowFrame
import com.alwayspossible.aerodesk.ui.screens.AboutScreen
import com.alwayspossible.aerodesk.ui.screens.AeroDeskSplashScreen
import com.alwayspossible.aerodesk.ui.screens.AppsAndRuntimesScreen
import com.alwayspossible.aerodesk.ui.screens.EmbeddedAppScreen
import com.alwayspossible.aerodesk.ui.screens.FileExplorerScreen
import com.alwayspossible.aerodesk.ui.screens.SettingsScreen
import com.alwayspossible.aerodesk.ui.screens.TaskManagerScreen
import com.alwayspossible.aerodesk.ui.screens.TerminalScreen

@Composable
fun AeroDeskShell(controller: AeroDeskController) {
    val state by controller.uiState.collectAsState()
    val focusedWindowId = state.windows
        .filterNot { it.minimized }
        .maxByOrNull { it.zIndex }
        ?.id

    Box(modifier = Modifier.fillMaxSize()) {
        WallpaperBackground(personalization = state.personalization)

        Column(modifier = Modifier.fillMaxSize()) {
            // Desktop Work Area (cleanly above the 44 dp taskbar)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val workW = maxWidth.value
                val workH = maxHeight.value

                LaunchedEffect(workW, workH) {
                    controller.updateViewportSize(workW, workH)
                }

                DesktopSurface(
                    personalization = state.personalization,
                    desktopFolders = state.desktopFolders,
                    selectedId = state.selectedDesktopId,
                    onSelect = { controller.selectDesktopItem(it) },
                    onDismissOverlays = { controller.dismissOverlays() },
                    onOpenWindow = { kind, expLoc, setCat ->
                        controller.openWindow(
                            kind = kind,
                            explorerTarget = expLoc,
                            settingsCategory = setCat
                        )
                    },
                    onOpenWorkspaceFolder = { rel -> controller.openWorkspaceFolderInExplorer(rel) },
                    onChangeIconSize = { sz ->
                        controller.updatePersonalization { it.copy(desktopIconSize = sz) }
                    },
                    onToggleShowIcons = { show ->
                        controller.updatePersonalization { it.copy(showDesktopIcons = show) }
                    },
                    onSortDesktop = { mode -> controller.setDesktopSortMode(mode) },
                    onRefreshDesktop = { controller.refreshDesktopFolders() },
                    onCreateDesktopFolder = { name -> controller.createDesktopFolder(name) }
                )

                // Floating / Maximized / Snapped Windows
                state.windows.sortedBy { it.zIndex }.forEach { window ->
                    WindowFrame(
                        window = window,
                        isFocused = window.id == focusedWindowId,
                        workWidthDp = workW,
                        workHeightDp = workH,
                        onFocus = { controller.focusWindow(window.id) },
                        onClose = { controller.closeWindow(window.id) },
                        onMinimize = { controller.toggleMinimize(window.id) },
                        onMaximize = { controller.toggleMaximize(window.id) },
                        onSnap = { layout -> controller.snapWindow(window.id, layout, workW, workH) },
                        onMove = { dx, dy -> controller.moveWindow(window.id, dx, dy, workW, workH) },
                        onResize = { dw, dh -> controller.resizeWindow(window.id, dw, dh, workW, workH) }
                    ) {
                        when (window.kind) {
                            WindowKind.EXPLORER -> FileExplorerScreen(state = state, controller = controller)
                            WindowKind.TERMINAL -> TerminalScreen(state = state, controller = controller)
                            WindowKind.TASK_MANAGER -> TaskManagerScreen(state = state, controller = controller)
                            WindowKind.SETTINGS -> SettingsScreen(state = state, controller = controller)
                            WindowKind.APPS_RUNTIMES -> AppsAndRuntimesScreen(state = state, controller = controller)
                            WindowKind.ABOUT -> AboutScreen()
                            WindowKind.ANDROID_EMBEDDED -> EmbeddedAppScreen(
                                session = controller.getEmbeddedSession(window.embeddedSessionId),
                                controller = controller
                            )
                        }
                    }
                }
            }

            // Authentic 44 dp Windows 11 Taskbar
            Taskbar(
                personalization = state.personalization,
                windows = state.windows,
                startMenuOpen = state.startMenuOpen,
                taskViewOpen = state.taskViewOpen,
                telemetry = state.telemetry,
                onToggleStartMenu = { focusSearch -> controller.toggleStartMenu(focusSearch) },
                onToggleTaskView = { controller.toggleTaskView() },
                onClickTaskbarApp = { kind -> controller.focusOrToggleWindowFromTaskbar(kind) },
                onClickWindowId = { id -> controller.focusWindow(id) },
                onToggleHiddenTray = { controller.toggleHiddenTray() },
                onToggleQuickSettings = { controller.toggleQuickSettings() },
                onToggleCalendar = { controller.toggleCalendarFlyout() },
                onShowDesktop = { controller.toggleShowDesktop() }
            )
        }

        // Overlays anchored cleanly above taskbar
        if (state.taskViewOpen) {
            TaskViewOverlay(
                state = state,
                onSelectWindow = { id -> controller.focusWindow(id) },
                onCloseWindow = { id -> controller.closeWindow(id) },
                onCloseAll = { controller.closeAllWindows() },
                onDismiss = { controller.dismissOverlays() }
            )
        }

        if (state.startMenuOpen) {
            val startAlignment = if (state.personalization.taskbarAlignment == TaskbarAlignment.CENTER) {
                Alignment.BottomCenter
            } else {
                Alignment.BottomStart
            }
            StartMenuOverlay(
                state = state,
                onSearchChange = { controller.setStartSearchQuery(it) },
                onSelectTab = { tab -> controller.setStartMenuTab(tab) },
                onToggleAllApps = { controller.toggleStartAllApps() },
                onTogglePowerMenu = { controller.toggleStartPowerMenu() },
                onLaunchApp = { kind, expLoc, setCat ->
                    controller.openWindow(
                        kind = kind,
                        explorerTarget = expLoc,
                        settingsCategory = setCat
                    )
                },
                onOpenWorkspaceFolder = { rel -> controller.openWorkspaceFolderInExplorer(rel) },
                onLoadAndroidIcon = { pkg -> controller.loadAndroidAppIcon(pkg) },
                onLaunchAndroidApp = { pkg, act -> controller.launchAndroidApp(pkg, act) },
                onOpenAndroidAppInfo = { pkg -> controller.openAndroidAppInfo(pkg) },
                onTogglePinAndroidApp = { pkg -> controller.togglePinAndroidApp(pkg) },
                onSetAndroidLaunchMode = { mode -> controller.setAndroidAppLaunchMode(mode) },
                onLock = { controller.lockScreen() },
                onRestartShell = { controller.restartShell() },
                onExit = { controller.exitAeroDesk() },
                modifier = Modifier.align(startAlignment)
            )
        }

        if (state.hiddenTrayOpen) {
            HiddenTrayFlyout(
                state = state,
                onOpenSecuritySettings = {
                    controller.openWindow(WindowKind.SETTINGS, settingsCategory = SettingsCategory.PRIVACY_SECURITY)
                },
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }

        if (state.quickSettingsOpen) {
            QuickSettingsFlyout(
                state = state,
                onToggleTouchMode = {
                    controller.updatePersonalization {
                        val next = !it.touchMode
                        it.copy(touchMode = next, singleTapOpen = next)
                    }
                },
                onToggleTheme = {
                    controller.updatePersonalization {
                        val next = if (it.themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                        it.copy(themeMode = next)
                    }
                },
                onToggleForceUnrooted = {
                    controller.setForceUnrootedTestMode(!state.forceUnrootedTestMode)
                },
                onBrightnessChange = { value ->
                    controller.updatePersonalization { it.copy(brightnessPreview = value) }
                },
                onOpenSettings = {
                    controller.openWindow(WindowKind.SETTINGS, settingsCategory = SettingsCategory.PRIVACY_SECURITY)
                },
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }

        if (state.calendarFlyoutOpen) {
            CalendarNotificationFlyout(
                state = state,
                onOpenSecuritySettings = {
                    controller.openWindow(WindowKind.SETTINGS, settingsCategory = SettingsCategory.PRIVACY_SECURITY)
                },
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }

        if (state.isLocked) {
            LockScreenOverlay(
                state = state,
                onUnlock = { controller.unlockScreen() }
            )
        }

        AnimatedVisibility(
            visible = state.isBootSplashVisible,
            exit = fadeOut(animationSpec = tween(durationMillis = 340))
        ) {
            AeroDeskSplashScreen(progress = state.bootProgress)
        }
    }
}
