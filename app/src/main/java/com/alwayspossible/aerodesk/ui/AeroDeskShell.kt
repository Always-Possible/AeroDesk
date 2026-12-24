// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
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
import com.alwayspossible.aerodesk.ui.components.WebAppInstallerDialog
import com.alwayspossible.aerodesk.ui.components.WindowFrame
import com.alwayspossible.aerodesk.ui.screens.AboutScreen
import com.alwayspossible.aerodesk.ui.screens.AeroBrowserScreen
import com.alwayspossible.aerodesk.ui.screens.AeroBrowserTabStrip
import com.alwayspossible.aerodesk.ui.screens.AeroDeskSplashScreen
import com.alwayspossible.aerodesk.ui.screens.AeroMusicScreen
import com.alwayspossible.aerodesk.ui.screens.AeroNotepadScreen
import com.alwayspossible.aerodesk.ui.screens.AppsAndRuntimesScreen
import com.alwayspossible.aerodesk.ui.screens.EmbeddedAppScreen
import com.alwayspossible.aerodesk.ui.screens.FileExplorerScreen
import com.alwayspossible.aerodesk.ui.screens.SettingsScreen
import com.alwayspossible.aerodesk.ui.screens.TaskManagerScreen
import com.alwayspossible.aerodesk.ui.screens.TerminalScreen
import com.alwayspossible.aerodesk.ui.screens.VsCodeWindowScreen
import com.alwayspossible.aerodesk.ui.screens.WineAppWindowScreen
import java.io.File

@Composable
fun AeroDeskShell(
    controller: AeroDeskController,
    onMinimizeToBackground: () -> Unit = {}
) {
    val state by controller.uiState.collectAsState()
    val focusedWindowId = state.windows
        .filterNot { it.minimized }
        .maxByOrNull { it.zIndex }
        ?.id

    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var backHintVisible by remember { mutableStateOf(false) }

    LaunchedEffect(backHintVisible) {
        if (backHintVisible) {
            delay(2_200L)
            backHintVisible = false
        }
    }

    BackHandler(enabled = !state.isBootSplashVisible) {
        if (!controller.handleSystemBack()) {
            val now = System.currentTimeMillis()
            if (now - lastBackPressMs <= 2_200L) {
                backHintVisible = false
                onMinimizeToBackground()
            } else {
                lastBackPressMs = now
                backHintVisible = true
            }
        }
    }

    val baseDensity = LocalDensity.current
    val uiScale = state.personalization.uiScale.coerceIn(0.65f, 1.5f)
    val scaledDensity = Density(
        density = baseDensity.density * uiScale,
        fontScale = baseDensity.fontScale * uiScale
    )

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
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
                            hasClipboard = state.explorerClipboard != null,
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
                            onOpenWebApp = { wa -> controller.openWebApp(wa) },
                            onOpenWebAppInstaller = { controller.setWebAppInstallerOpen(true) },
                            onOpenWorkspaceFolder = { rel -> controller.openWorkspaceFolderInExplorer(rel) },
                            onChangeIconSize = { sz ->
                                controller.updatePersonalization { it.copy(desktopIconSize = sz) }
                            },
                            onToggleShowIcons = { show ->
                                controller.updatePersonalization { it.copy(showDesktopIcons = show) }
                            },
                            onSortDesktop = { mode -> controller.setDesktopSortMode(mode) },
                            onRefreshDesktop = { controller.refreshDesktopFolders() },
                            onPasteToDesktop = { controller.pasteIntoDesktop() },
                            onCreateDesktopFolder = { name -> controller.createDesktopFolder(name) },
                            onCreateDesktopTextDoc = { controller.createDesktopTextDocument() }
                        )

                        // Floating / Maximized / Snapped Windows
                        state.windows.sortedBy { it.zIndex }.forEach { window ->
                            val isMainBrowser = window.kind == WindowKind.BROWSER && window.standaloneWebApp == null
                            val isWineApp = window.kind == WindowKind.WINE_APP
                            var wineKeyboardOpen by remember(window.id) { mutableStateOf(false) }
                            var wineLogOpen by remember(window.id) { mutableStateOf(false) }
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
                                onResize = { dw, dh -> controller.resizeWindow(window.id, dw, dh, workW, workH) },
                                titleBarHeightDp = if (isMainBrowser) 34f else 32f,
                                headerContent = if (isMainBrowser) {
                                    { AeroBrowserTabStrip(browserController = controller.browserController) }
                                } else {
                                    null
                                },
                                titleBarActions = if (isWineApp) {
                                    {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clickable { wineLogOpen = !wineLogOpen },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BugReport,
                                                contentDescription = "View Log",
                                                tint = if (wineLogOpen) {
                                                    com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette.current.amber
                                                } else {
                                                    com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette.current.textSecondary
                                                },
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clickable { wineKeyboardOpen = !wineKeyboardOpen },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Keyboard,
                                                contentDescription = "Keyboard",
                                                tint = if (wineKeyboardOpen) {
                                                    com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette.current.accent
                                                } else {
                                                    com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette.current.textPrimary
                                                },
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                } else {
                                    null
                                }
                            ) {
                                when (window.kind) {
                                    WindowKind.EXPLORER -> FileExplorerScreen(state = state, controller = controller)
                                    WindowKind.BROWSER -> AeroBrowserScreen(
                                        controller = controller,
                                        standaloneWebApp = window.standaloneWebApp
                                    )
                                    WindowKind.VS_CODE -> VsCodeWindowScreen(
                                        state = state,
                                        controller = controller
                                    )
                                    WindowKind.WINE_APP -> WineAppWindowScreen(
                                        state = state,
                                        controller = controller,
                                        windowTitle = window.title,
                                        targetExePath = window.wineExePath,
                                        keyboardToolbarOpen = wineKeyboardOpen,
                                        logOverlayOpen = wineLogOpen,
                                        onDismissLogOverlay = { wineLogOpen = false },
                                        onCloseKeyboardToolbar = { wineKeyboardOpen = false }
                                    )
                                    WindowKind.NOTEPAD -> AeroNotepadScreen(
                                        controller = controller,
                                        pendingOpenFile = state.pendingNotepadFilePath?.let { File(it) },
                                        onPendingFileConsumed = { controller.clearPendingNotepadFile() }
                                    )
                                    WindowKind.MUSIC -> AeroMusicScreen(controller = controller)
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
                        networkStatus = state.networkStatus,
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
                        onQuickLaunch = { kind, expLoc ->
                            controller.openWindow(kind = kind, explorerTarget = expLoc)
                        },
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
                        onSelectFilter = { filter -> controller.setStartMenuFilter(filter) },
                        onToggleAllApps = { controller.toggleStartAllApps() },
                        onTogglePowerMenu = { controller.toggleStartPowerMenu() },
                        onLaunchApp = { kind, expLoc, setCat ->
                            controller.openWindow(
                                kind = kind,
                                explorerTarget = expLoc,
                                settingsCategory = setCat
                            )
                        },
                        onOpenWebApp = { wa -> controller.openWebApp(wa) },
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

                if (state.webAppInstallerOpen) {
                    WebAppInstallerDialog(
                        onDismiss = { controller.setWebAppInstallerOpen(false) },
                        onInstall = { shortcut, openNow -> controller.installWebApp(shortcut, openNow) }
                    )
                }

                if (state.isLocked) {
                    LockScreenOverlay(
                        state = state,
                        onUnlock = { controller.unlockScreen() }
                    )
                }

                if (backHintVisible) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette.current.flyoutBg,
                        border = BorderStroke(1.dp, com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette.current.glassTopRim),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 54.dp)
                    ) {
                        Text(
                            text = "Swipe back again to minimize AeroDesk",
                            color = com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette.current.textPrimary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.isBootSplashVisible,
            exit = fadeOut(animationSpec = tween(durationMillis = 340))
        ) {
            AeroDeskSplashScreen(progress = state.bootProgress)
        }
    }
}
