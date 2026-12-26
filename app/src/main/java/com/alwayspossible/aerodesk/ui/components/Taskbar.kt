// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.foundation.border
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.hostbridge.TelemetrySnapshot
import com.alwayspossible.aerodesk.state.ClockFormat
import com.alwayspossible.aerodesk.state.DesktopWindow
import com.alwayspossible.aerodesk.state.NetworkStatus
import com.alwayspossible.aerodesk.state.NetworkTransport
import com.alwayspossible.aerodesk.state.PersonalizationState
import com.alwayspossible.aerodesk.state.TaskbarAlignment
import com.alwayspossible.aerodesk.state.TaskbarSearchMode
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.x11.X11WindowInfo
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Taskbar(
    personalization: PersonalizationState,
    windows: List<DesktopWindow>,
    startMenuOpen: Boolean,
    taskViewOpen: Boolean,
    telemetry: TelemetrySnapshot?,
    networkStatus: NetworkStatus,
    onToggleStartMenu: (Boolean) -> Unit,
    onToggleTaskView: () -> Unit,
    onClickTaskbarApp: (WindowKind) -> Unit,
    onClickWindowId: (String) -> Unit,
    onToggleHiddenTray: () -> Unit,
    onToggleQuickSettings: () -> Unit,
    onToggleCalendar: () -> Unit,
    onShowDesktop: () -> Unit,
    x11Windows: List<X11WindowInfo> = emptyList(),
    focusedX11WindowId: String? = null,
    onFocusX11Window: (String) -> Unit = {},
    onCloseX11Window: (String) -> Unit = {},
    onToggleX11Keyboard: () -> Unit = {},
    wineSessionActive: Boolean = false,
    activeWineLabel: String? = null,
    x11ForceShowSurface: Boolean = false,
    onToggleX11Surface: () -> Unit = {},
    onStopWineSession: () -> Unit = {},
    hasUpdateAvailable: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalAeroPalette.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val timePattern = if (personalization.clockFormat == ClockFormat.H24) "HH:mm" else "h:mm a"
    val timeText = remember(nowMillis, timePattern) {
        SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(nowMillis))
    }
    val dateText = remember(nowMillis) {
        SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date(nowMillis))
    }

    val focusedWindowId = windows.filterNot { it.minimized }.maxByOrNull { it.zIndex }?.id
    val pinnedKinds = listOf(
        WindowKind.EXPLORER,
        WindowKind.BROWSER,
        WindowKind.VS_CODE,
        WindowKind.TERMINAL,
        WindowKind.TASK_MANAGER,
        WindowKind.SETTINGS
    )
    val dynamicKinds = listOf(
        WindowKind.WINE_APP,
        WindowKind.NOTEPAD,
        WindowKind.MUSIC,
        WindowKind.APPS_RUNTIMES,
        WindowKind.ABOUT
    ).filter { kind -> windows.any { it.kind == kind } }
    val embeddedWindows = windows.filter { it.kind == WindowKind.ANDROID_EMBEDDED }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(palette.taskbarBg)
    ) {
        HorizontalDivider(thickness = 1.dp, color = palette.taskbarBorder)
        HorizontalDivider(thickness = 0.5.dp, color = palette.glassTopRim.copy(alpha = 0.45f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (personalization.showWidgets) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(onClick = onToggleCalendar)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DashboardCustomize,
                        contentDescription = "Widgets",
                        tint = palette.accent,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Horizontally scrollable app strip so unlimited concurrent windows never overflow
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Row(
                    modifier = Modifier
                        .align(
                            if (personalization.taskbarAlignment == TaskbarAlignment.CENTER) {
                                Alignment.Center
                            } else {
                                Alignment.CenterStart
                            }
                        )
                        .horizontalScroll(rememberScrollState())
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TaskbarButton(
                        active = startMenuOpen,
                        hasIndicator = false,
                        accent = palette.accent,
                        hoverBg = palette.hoverBg,
                        onClick = { onToggleStartMenu(false) }
                    ) {
                        AeroStartEmblem(accent = palette.accent, size = 18.dp)
                    }

                    when (personalization.taskbarSearchMode) {
                        TaskbarSearchMode.HIDE -> Unit
                        TaskbarSearchMode.ICON_ONLY -> {
                            TaskbarButton(
                                active = false,
                                hasIndicator = false,
                                accent = palette.accent,
                                hoverBg = palette.hoverBg,
                                onClick = { onToggleStartMenu(true) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        TaskbarSearchMode.ICON_AND_LABEL -> {
                            Row(
                                modifier = Modifier
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(palette.hoverBg)
                                    .clickable { onToggleStartMenu(true) }
                                    .padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Search",
                                    color = palette.textPrimary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        TaskbarSearchMode.SEARCH_BOX -> {
                            Row(
                                modifier = Modifier
                                    .width(140.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.cardBg)
                                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                                    .clickable { onToggleStartMenu(true) }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Search...",
                                    color = palette.textSecondary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    TaskbarButton(
                        active = taskViewOpen,
                        hasIndicator = taskViewOpen,
                        accent = palette.accent,
                        hoverBg = palette.hoverBg,
                        onClick = onToggleTaskView
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ViewCarousel,
                            contentDescription = "Task View",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    (pinnedKinds + dynamicKinds).forEach { kind ->
                        val matching = windows.firstOrNull { it.kind == kind }
                        val isOpen = matching != null
                        val isFocused = matching != null && matching.id == focusedWindowId
                        TaskbarButton(
                            active = isFocused,
                            hasIndicator = isOpen,
                            accent = palette.accent,
                            hoverBg = palette.hoverBg,
                            onClick = { onClickTaskbarApp(kind) }
                        ) {
                            Box {
                                AeroGlyphIcon(
                                    glyph = kind.glyph,
                                    size = 19.dp,
                                    accent = palette.accent
                                )
                                if (kind == WindowKind.SETTINGS && hasUpdateAvailable) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(6.dp)
                                            .background(palette.accent, androidx.compose.foundation.shape.CircleShape)
                                    )
                                }
                            }
                        }
                    }

                    embeddedWindows.forEach { win ->
                        val isFocused = win.id == focusedWindowId
                        TaskbarButton(
                            active = isFocused,
                            hasIndicator = true,
                            accent = palette.green,
                            hoverBg = palette.hoverBg,
                            onClick = { onClickWindowId(win.id) }
                        ) {
                            AeroGlyphIcon(
                                glyph = WindowKind.ANDROID_EMBEDDED.glyph,
                                size = 18.dp,
                                accent = palette.green
                            )
                        }
                    }

                    // Mapped rootless native X11 Win32 windows
                    x11Windows.forEach { xWin ->
                        val isFocused = xWin.id == focusedX11WindowId
                        TaskbarButton(
                            active = isFocused,
                            hasIndicator = true,
                            accent = Color(0xFF7C3AED),
                            hoverBg = palette.hoverBg,
                            onClick = { onFocusX11Window(xWin.id) }
                        ) {
                            AeroGlyphIcon(
                                glyph = WindowKind.WINE_APP.glyph,
                                size = 18.dp,
                                accent = Color(0xFF7C3AED)
                            )
                        }
                    }

                    if (wineSessionActive) {
                        Row(
                            modifier = Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (x11ForceShowSurface) Color(0xFF7C3AED).copy(alpha = 0.28f)
                                    else palette.cardBg
                                )
                                .border(
                                    1.dp,
                                    if (x11ForceShowSurface) Color(0xFF7C3AED) else palette.border,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable(onClick = onToggleX11Surface)
                                .padding(start = 7.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            AeroGlyphIcon(
                                glyph = WindowKind.WINE_APP.glyph,
                                size = 14.dp,
                                accent = Color(0xFF7C3AED)
                            )
                            Text(
                                text = (activeWineLabel ?: "Wine X11").take(14),
                                color = palette.textPrimary,
                                fontFamily = AeroSansFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .clickable(onClick = onStopWineSession),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Stop Wine",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }

                    if (x11Windows.isNotEmpty() || x11ForceShowSurface) {
                        TaskbarButton(
                            active = false,
                            hasIndicator = false,
                            accent = palette.accent,
                            hoverBg = palette.hoverBg,
                            onClick = onToggleX11Keyboard
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Keyboard,
                                contentDescription = "Toggle Keyboard for Windows App",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Right System Tray
            Row(
                modifier = Modifier.fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Hidden Icons Chevron (^)
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onToggleHiddenTray),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Show hidden icons",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Quick Settings Pill (Network, Sound, Battery + %)
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(onClick = onToggleQuickSettings)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val (netIcon, netTint) = when (networkStatus.transport) {
                        NetworkTransport.WIFI -> Icons.Rounded.Wifi to palette.textPrimary
                        NetworkTransport.CELLULAR -> Icons.Rounded.SignalCellularAlt to palette.textPrimary
                        NetworkTransport.ETHERNET -> Icons.Rounded.Lan to palette.textPrimary
                        NetworkTransport.OFFLINE -> Icons.Rounded.WifiOff to palette.amber
                    }
                    Icon(
                        imageVector = netIcon,
                        contentDescription = networkStatus.label,
                        tint = netTint,
                        modifier = Modifier.size(14.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "Sound",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    val bat = telemetry?.batteryPercent ?: -1
                    val charging = telemetry?.isCharging == true
                    Icon(
                        imageVector = if (charging) {
                            Icons.Rounded.BatteryChargingFull
                        } else {
                            Icons.Rounded.BatteryStd
                        },
                        contentDescription = "Battery",
                        tint = if (charging) palette.green else palette.textPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    if (bat >= 0) {
                        Text(
                            text = "$bat%",
                            color = palette.textPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Clock + Date -> Calendar & Notifications Flyout
                Column(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(onClick = onToggleCalendar)
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = timeText,
                        color = palette.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 12.sp
                    )
                    Text(
                        text = dateText,
                        color = palette.textSecondary,
                        fontSize = 10.sp,
                        lineHeight = 11.sp
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))
                VerticalDivider(
                    modifier = Modifier.height(18.dp),
                    thickness = 1.dp,
                    color = palette.border
                )
                // Show Desktop far-right sliver
                Box(
                    modifier = Modifier
                        .width(10.dp)
                        .fillMaxHeight()
                        .clickable(onClick = onShowDesktop)
                )
            }
        }
    }
}

@Composable
private fun TaskbarButton(
    active: Boolean,
    hasIndicator: Boolean,
    accent: Color,
    hoverBg: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 36.dp, height = 34.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) hoverBg else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon()
        if (hasIndicator) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
                    .width(if (active) 16.dp else 6.dp)
                    .height(2.5.dp)
                    .background(
                        color = if (active) accent else Color(0xFF9CA3AF),
                        shape = RoundedCornerShape(2.dp)
                    )
            )
        }
    }
}
