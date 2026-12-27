// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.alwayspossible.aerodesk.x11.NativeX11SurfaceView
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
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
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
    var x11SurfaceViewRef by remember { mutableStateOf<NativeX11SurfaceView?>(null) }

    LaunchedEffect(backHintVisible) {
        if (backHintVisible) {
            delay(2_200L)
            backHintVisible = false
        }
    }

    LaunchedEffect(state.wineStatusToast) {
        if (state.wineStatusToast != null) {
            val isLong = state.wineStatusToast!!.length > 48
            delay(if (isLong) 8_000L else 3_500L)
            controller.clearWineToast()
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
                            onLaunchWineApp = { app -> controller.launchWineApp(app) },
                            onTogglePinWineApp = { app -> controller.togglePinWineApp(app) },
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

                        // Floating / Maximized / Snapped Windows (Wine Win32 apps render rootless via Native X11 below)
                        state.windows
                            .filterNot { it.kind == WindowKind.WINE_APP }
                            .sortedBy { it.zIndex }
                            .forEach { window ->
                                val isMainBrowser = window.kind == WindowKind.BROWSER && window.standaloneWebApp == null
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
                                        WindowKind.WINE_APP -> Unit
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

                        // Pre-attach LorieView at full workspace pixel dimensions whenever libXlorie is loaded or Wine is active
                        // so surfaceChanged initializes the real framebuffer before winex11.drv starts.
                        // Hard multi-rect clip keeps it 100% invisible and non-obstructing while 0 windows are mapped.
                        val x11OverlayActive = state.x11Status.libraryLoaded ||
                            state.x11Status.serverRunning ||
                            state.x11Windows.isNotEmpty() ||
                            state.backendCards.any { it.backend.id == "wine-desktop" && it.running }
                        if (x11OverlayActive) {
                            val mappedSnapshot = state.x11Windows
                            val forceFull = state.x11ForceShowSurface
                            val x11St = state.x11Status
                            val suppressed = !state.win32Focused && !forceFull
                            val scaleX = if (x11St.surfaceWidth > 0 && x11St.xorgWidth > 0) {
                                x11St.surfaceWidth.toFloat() / x11St.xorgWidth.toFloat()
                            } else 1f
                            val scaleY = if (x11St.surfaceHeight > 0 && x11St.xorgHeight > 0) {
                                x11St.surfaceHeight.toFloat() / x11St.xorgHeight.toFloat()
                            } else 1f
                            val x11ClipShape = remember(mappedSnapshot, forceFull, suppressed, scaleX, scaleY) {
                                GenericShape { size, _ ->
                                    if (forceFull) {
                                        addRect(Rect(0f, 0f, size.width, size.height))
                                    } else if (!suppressed && mappedSnapshot.isNotEmpty()) {
                                        for (w in mappedSnapshot) {
                                            val l = (w.x * scaleX).coerceIn(0f, size.width)
                                            val t = (w.y * scaleY).coerceIn(0f, size.height)
                                            val r = ((w.x + w.width) * scaleX).coerceIn(0f, size.width)
                                            val b = ((w.y + w.height) * scaleY).coerceIn(0f, size.height)
                                            if (r > l && b > t) {
                                                addRect(Rect(l, t, r, b))
                                            }
                                        }
                                    }
                                }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    NativeX11SurfaceView(ctx, controller.nativeX11Engine).also { view ->
                                        x11SurfaceViewRef = view
                                        view.onWindowTouched = { controller.focusX11Window(it.id) }
                                        view.updateMappedWindows(state.x11Windows, forceFull, suppressed)
                                    }
                                },
                                update = { view ->
                                    x11SurfaceViewRef = view
                                    view.onWindowTouched = { controller.focusX11Window(it.id) }
                                    view.updateMappedWindows(state.x11Windows, forceFull, suppressed)
                                },
                                onRelease = {
                                    x11SurfaceViewRef = null
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val shouldShow = forceFull || (!suppressed && mappedSnapshot.isNotEmpty())
                                        alpha = if (shouldShow) 1f else 0f
                                        clip = !forceFull
                                        shape = x11ClipShape
                                    }
                            )

                            // Rootless Win32 Window Chrome:
                            // - decorated == true (standard Win32 windows/dialogs like 7-Zip): anchor sleek 28 dp Fluent dark glass titlebar
                            //   + subtle 1 dp #3A4358 border framing the client area, with drag-to-move, minimize (—), and close (×).
                            // - decorated == false (splash screens, borderless games): ZERO extra AeroDesk frame.
                            val density = LocalDensity.current
                            val palette = LocalAeroPalette.current
                            val stripHeightPx = with(density) { 28.dp.roundToPx() }
                            if (!suppressed) state.x11Windows
                                .filter { it.decorated }
                                .forEach { xWin ->
                                    var dragDxPx by remember(xWin.id, xWin.x) { mutableFloatStateOf(0f) }
                                    var dragDyPx by remember(xWin.id, xWin.y) { mutableFloatStateOf(0f) }
                                    val clientX = (xWin.x * scaleX).toInt().coerceAtLeast(0)
                                    val clientY = (xWin.y * scaleY).toInt().coerceAtLeast(0)
                                    val clientW = (xWin.width * scaleX).toInt().coerceAtLeast(120)
                                    val clientH = (xWin.height * scaleY).toInt().coerceAtLeast(40)
                                    val frameX = (clientX + dragDxPx.toInt() - 1).coerceAtLeast(0)
                                    val frameY = (clientY - stripHeightPx + dragDyPx.toInt() - 1).coerceAtLeast(0)
                                    val frameW = with(density) { (clientW + 2).toDp() }
                                    val frameH = with(density) { (stripHeightPx + clientH + 2).toDp() }
                                    val isFocusedWin = state.focusedX11WindowId == xWin.id
                                    val frameShape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(frameX, frameY) }
                                            .width(frameW)
                                            .height(frameH)
                                            .border(
                                                width = 1.dp,
                                                color = if (isFocusedWin) {
                                                    palette.accent.copy(alpha = 0.85f)
                                                } else {
                                                    Color(0xFF3A4358)
                                                },
                                                shape = frameShape
                                            )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .fillMaxWidth()
                                                .height(28.dp)
                                                .background(
                                                    color = Color(0xF01A1D26),
                                                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                                                )
                                                .pointerInput(xWin.id, xWin.x, xWin.y, scaleX, scaleY) {
                                                    detectDragGestures(
                                                        onDragEnd = {
                                                            val targetX = (xWin.x + (dragDxPx / scaleX).toInt()).coerceAtLeast(0)
                                                            val targetY = (xWin.y + (dragDyPx / scaleY).toInt()).coerceAtLeast(0)
                                                            dragDxPx = 0f
                                                            dragDyPx = 0f
                                                            if (targetX != xWin.x || targetY != xWin.y) {
                                                                controller.moveX11Window(xWin.id, targetX, targetY)
                                                            }
                                                        },
                                                        onDragCancel = {
                                                            dragDxPx = 0f
                                                            dragDyPx = 0f
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            dragDxPx += dragAmount.x
                                                            dragDyPx += dragAmount.y
                                                        }
                                                    )
                                                }
                                                .clickable { controller.focusX11Window(xWin.id) }
                                                .padding(start = 10.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = xWin.title.ifBlank { "Windows App" },
                                                color = Color(0xFFF3F4F6),
                                                fontFamily = AeroSansFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clickable { controller.minimizeX11Overlay() },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Minimize,
                                                        contentDescription = "Minimize",
                                                        tint = Color(0xFFD1D5DB),
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clickable { controller.closeX11Window(xWin.id) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Close",
                                                        tint = Color(0xFFD1D5DB),
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                        }

                        // Non-blocking Wine / X11 status toast pill
                        val toastMsg = state.wineStatusToast
                        if (toastMsg != null) {
                            val palette = LocalAeroPalette.current
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.flyoutBg,
                                border = BorderStroke(1.dp, palette.glassTopRim),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                                    .clickable { controller.clearWineToast() }
                            ) {
                                Text(
                                    text = toastMsg,
                                    color = palette.textPrimary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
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
                        x11Windows = state.x11Windows,
                        focusedX11WindowId = state.focusedX11WindowId,
                        onFocusX11Window = { id -> controller.focusX11Window(id) },
                        onCloseX11Window = { id -> controller.closeX11Window(id) },
                        onToggleX11Keyboard = { x11SurfaceViewRef?.toggleSoftKeyboard() },
                        wineSessionActive = state.backendCards.any { it.backend.id == "wine-desktop" && it.running } || state.x11Windows.isNotEmpty(),
                        activeWineLabel = state.activeWineLabel,
                        x11ForceShowSurface = state.x11ForceShowSurface,
                        onToggleX11Surface = { controller.toggleX11SurfaceVisible() },
                        onStopWineSession = { controller.stopBackend("wine-desktop") },
                        hasUpdateAvailable = state.updateState.hasAnyUpdate,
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
                        onLaunchWineApp = { app -> controller.launchWineApp(app) },
                        onTogglePinWineApp = { app -> controller.togglePinWineApp(app) },
                        onRefreshWineApps = { controller.refreshWineApps() },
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
