// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import android.Manifest
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.diagnostics.AeroDiagnostics
import com.alwayspossible.aerodesk.state.AccentPreset
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.state.AndroidAppLaunchMode
import com.alwayspossible.aerodesk.state.ClockFormat
import com.alwayspossible.aerodesk.state.DesktopIconSize
import com.alwayspossible.aerodesk.state.DisplayOrientationMode
import com.alwayspossible.aerodesk.state.ExplorerLocation
import com.alwayspossible.aerodesk.state.IconPackMode
import com.alwayspossible.aerodesk.state.NetworkTransport
import com.alwayspossible.aerodesk.state.SettingsCategory
import com.alwayspossible.aerodesk.state.StartLayoutMode
import com.alwayspossible.aerodesk.state.StatusbarMode
import com.alwayspossible.aerodesk.state.TaskbarAlignment
import com.alwayspossible.aerodesk.state.TaskbarSearchMode
import com.alwayspossible.aerodesk.state.ThemeMode
import com.alwayspossible.aerodesk.state.WallpaperFit
import com.alwayspossible.aerodesk.state.WallpaperPreset
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.components.Win11Card
import com.alwayspossible.aerodesk.ui.components.Win11Slider
import com.alwayspossible.aerodesk.ui.components.Win11Switch
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.workspace.StorageFormatter
import org.json.JSONObject
import java.io.File

@Composable
fun SettingsScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    val diagSnap by AeroDiagnostics.state.collectAsState()
    var showShellExecConfirm by remember { mutableStateOf(false) }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            controller.importCustomWallpaper(uri)
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            controller.importAvatar(uri)
        }
    }

    val legacyStoragePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        controller.refreshPhoneStorageStatus()
    }

    if (showShellExecConfirm) {
        AlertDialog(
            onDismissRequest = { showShellExecConfirm = false },
            title = { Text("Enable Host Bridge shell.exec?") },
            text = {
                Text(
                    "Enabling shell.exec allows authenticated local Unix socket clients (with the per-session 256-bit token) to execute commands through the active privilege provider. Keep OFF unless debugging."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showShellExecConfirm = false
                        controller.setHostBridgeShellExecEnabled(true)
                    }
                ) { Text("Enable", color = palette.amber) }
            },
            dismissButton = {
                TextButton(onClick = { showShellExecConfirm = false }) { Text("Cancel") }
            }
        )
    }

    val filteredCategories = remember(state.settingsSearchQuery) {
        val q = state.settingsSearchQuery.trim()
        if (q.isEmpty()) SettingsCategory.entries else SettingsCategory.entries.filter {
            it.label.contains(q, ignoreCase = true)
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        // Scrollable Left Sidebar so bottom categories never clip on landscape phones
        Column(
            modifier = Modifier
                .width(182.dp)
                .fillMaxHeight()
                .background(palette.sidebarBg)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(palette.accent.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("AP", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("Always Possible", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("AeroDesk Local", color = palette.textSecondary, fontSize = 10.sp)
                }
            }

            OutlinedTextField(
                value = state.settingsSearchQuery,
                onValueChange = { controller.setSettingsSearchQuery(it) },
                singleLine = true,
                placeholder = { Text("Find a setting", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(14.dp)) },
                modifier = Modifier.fillMaxWidth()
            )

            filteredCategories.forEach { cat ->
                val selected = state.settingsCategory == cat
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (selected) palette.accent.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { controller.setSettingsCategory(cat) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 3.dp, height = 14.dp)
                            .background(
                                if (selected) palette.accent else Color.Transparent,
                                RoundedCornerShape(2.dp)
                            )
                    )
                    Text(
                        text = cat.label,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                    if (cat == SettingsCategory.UPDATE && state.updateState.hasAnyUpdate) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(palette.accent, CircleShape)
                        )
                    }
                    if (cat == SettingsCategory.DIAGNOSTICS && diagSnap.hasRecentErrors) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(palette.red, CircleShape)
                        )
                    }
                }
            }
        }

        VerticalDivider(color = palette.border)

        // Diagnostics & Logs renders outside verticalScroll so Screenshot View fits cleanly on 1 screen
        if (state.settingsCategory == SettingsCategory.DIAGNOSTICS) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                DiagnosticsScreen(controller = controller)
            }
            return@Row
        }

        // Right Content Pane
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = state.settingsCategory.label,
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

            when (state.settingsCategory) {
                SettingsCategory.SYSTEM -> SystemSettingsPane(state, controller)
                SettingsCategory.BLUETOOTH_DEVICES -> {
                    val p = state.personalization
                    GlassCard {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Mouse, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text("Input & Pointer Mode", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        SettingSwitchRow(
                            title = "Touch-Friendly Click Behavior",
                            subtitle = "Single-tap desktop shortcuts; turn off for classic double-click",
                            checked = p.singleTapOpen,
                            onCheckedChange = { checked ->
                                controller.updatePersonalization {
                                    it.copy(singleTapOpen = checked, touchMode = checked)
                                }
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mouse Pointer Speed", color = palette.textSecondary, fontSize = 12.sp)
                            Text("${p.mousePointerSpeed}", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Win11Slider(
                            value = p.mousePointerSpeed.toFloat(),
                            onValueChange = { raw ->
                                controller.updatePersonalization {
                                    it.copy(mousePointerSpeed = raw.toInt().coerceIn(1, 10))
                                }
                            },
                            valueRange = 1f..10f
                        )
                    }
                    Win11Card(
                        title = "Secondary Click & Touch Gestures",
                        subtitle = "Mouse right-click or touch long-press opens Desktop & Start context menus.",
                        icon = Icons.Rounded.Keyboard
                    )
                    Win11Card(
                        title = "Window Management Shortcuts",
                        subtitle = "Drag window titlebar to move; drag bottom-right corner handle to resize; long-press Maximize for Snap Layouts.",
                        icon = Icons.Rounded.Keyboard
                    )
                }
                SettingsCategory.NETWORK_INTERNET -> {
                    val net = state.networkStatus
                    val (netIcon, netTint) = when (net.transport) {
                        NetworkTransport.WIFI -> Icons.Rounded.Wifi to palette.accent
                        NetworkTransport.CELLULAR -> Icons.Rounded.SignalCellularAlt to palette.green
                        NetworkTransport.ETHERNET -> Icons.Rounded.Lan to palette.accent
                        NetworkTransport.OFFLINE -> Icons.Rounded.WifiOff to palette.amber
                    }
                    Win11Card(
                        title = net.label,
                        subtitle = if (net.validated) "Internet validated · ${if (net.metered) "Metered" else "Unmetered"}" else "No validated internet route",
                        icon = netIcon,
                        iconTint = netTint,
                        trailing = {
                            AeroOutlinedButton(
                                text = "Refresh",
                                onClick = { controller.refreshNetworkStatus() }
                            )
                        }
                    )
                    GlassCard {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Dns, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text("Active IP & DNS Configuration", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        KeyValueRow(
                            "Interface IP(s)",
                            if (net.interfaceAddresses.isEmpty()) "None assigned" else net.interfaceAddresses.joinToString(", "),
                            monospaceValue = true
                        )
                        KeyValueRow(
                            "DNS Servers",
                            if (net.dnsServers.isEmpty()) "System default" else net.dnsServers.joinToString(", "),
                            monospaceValue = true
                        )
                        KeyValueRow("Host Bridge Socket", if (state.hostBridgeRunning) "Active (Unix Domain Socket)" else "Stopped")
                        KeyValueRow("Local Dev Loopback", "Cleartext permitted only for localhost / 127.0.0.1")
                        KeyValueRow("TCP 0.0.0.0 Binds", "Disabled by security policy")
                    }
                }
                SettingsCategory.PERSONALIZATION -> {
                    val p = state.personalization
                    GlassCard {
                        Text("Colors & Theme", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                ChoiceChip(
                                    label = mode.label,
                                    selected = p.themeMode == mode,
                                    onClick = { controller.updatePersonalization { it.copy(themeMode = mode) } }
                                )
                            }
                        }

                        SettingSwitchRow(
                            title = "Transparency / Blur Effect",
                            subtitle = "Translucent Acrylic taskbar and flyouts (windows remain high-opacity for crisp text)",
                            checked = p.transparencyEffect,
                            onCheckedChange = { enabled ->
                                controller.updatePersonalization { it.copy(transparencyEffect = enabled) }
                            }
                        )

                        Text("Accent Color", color = palette.textSecondary, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AccentPreset.entries.forEach { preset ->
                                val selected = p.accentPreset == preset
                                Surface(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clickable {
                                            controller.updatePersonalization { it.copy(accentPreset = preset) }
                                        },
                                    shape = CircleShape,
                                    color = Color(preset.colorLong),
                                    border = if (selected) BorderStroke(2.dp, Color.White) else null
                                ) {}
                            }
                        }
                    }

                    GlassCard {
                        Text("Background Wallpaper", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WallpaperPreset.entries.filter { it != WallpaperPreset.CUSTOM_IMAGE }.forEach { preset ->
                                ChoiceChip(
                                    label = preset.label,
                                    selected = p.wallpaperPreset == preset,
                                    onClick = {
                                        controller.updatePersonalization { it.copy(wallpaperPreset = preset) }
                                    }
                                )
                            }
                        }
                        Text("Custom Photo Fit", color = palette.textSecondary, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WallpaperFit.entries.forEach { fit ->
                                ChoiceChip(
                                    label = fit.label,
                                    selected = p.wallpaperFit == fit,
                                    onClick = { controller.updatePersonalization { it.copy(wallpaperFit = fit) } }
                                )
                            }
                        }
                        AeroOutlinedButton(
                            text = "Browse Phone Photo...",
                            onClick = { wallpaperPicker.launch(arrayOf("image/*")) }
                        )
                    }

                    GlassCard {
                        Text("Taskbar", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Search Button Mode", color = palette.textSecondary, fontSize = 12.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TaskbarSearchMode.entries.forEach { mode ->
                                ChoiceChip(
                                    label = mode.label,
                                    selected = p.taskbarSearchMode == mode,
                                    onClick = { controller.updatePersonalization { it.copy(taskbarSearchMode = mode) } }
                                )
                            }
                        }
                        SettingSwitchRow(
                            title = "Widgets Button",
                            subtitle = "Show left Widgets / Weather shortcut on taskbar",
                            checked = p.showWidgets,
                            onCheckedChange = { show ->
                                controller.updatePersonalization { it.copy(showWidgets = show) }
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("Taskbar: Center", p.taskbarAlignment == TaskbarAlignment.CENTER) {
                                controller.updatePersonalization { it.copy(taskbarAlignment = TaskbarAlignment.CENTER) }
                            }
                            ChoiceChip("Taskbar: Left", p.taskbarAlignment == TaskbarAlignment.LEFT) {
                                controller.updatePersonalization { it.copy(taskbarAlignment = TaskbarAlignment.LEFT) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("Clock: 12H", p.clockFormat == ClockFormat.H12) {
                                controller.updatePersonalization { it.copy(clockFormat = ClockFormat.H12) }
                            }
                            ChoiceChip("Clock: 24H", p.clockFormat == ClockFormat.H24) {
                                controller.updatePersonalization { it.copy(clockFormat = ClockFormat.H24) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DesktopIconSize.entries.forEach { sz ->
                                ChoiceChip(sz.label, p.desktopIconSize == sz) {
                                    controller.updatePersonalization { it.copy(desktopIconSize = sz) }
                                }
                            }
                        }
                        SettingSwitchRow(
                            title = "Show Desktop Icons",
                            subtitle = "Toggle icons on the AeroDesk desktop canvas",
                            checked = p.showDesktopIcons,
                            onCheckedChange = { show ->
                                controller.updatePersonalization { it.copy(showDesktopIcons = show) }
                            }
                        )
                    }

                    GlassCard {
                        Text("Start Menu Layout", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StartLayoutMode.entries.forEach { layout ->
                                ChoiceChip(
                                    label = layout.label,
                                    selected = p.startLayoutMode == layout,
                                    onClick = { controller.updatePersonalization { it.copy(startLayoutMode = layout) } }
                                )
                            }
                        }
                        SettingSwitchRow(
                            title = "Search Layout Focus",
                            subtitle = "Automatically focus the Start search field whenever Start opens",
                            checked = p.startSearchFocus,
                            onCheckedChange = { focus ->
                                controller.updatePersonalization { it.copy(startSearchFocus = focus) }
                            }
                        )
                    }
                }
                SettingsCategory.APPS -> {
                    val p = state.personalization
                    val freeform = state.freeformReadiness

                    GlassCard {
                        Text("Android App Launch Mode", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AndroidAppLaunchMode.entries.forEach { mode ->
                                ChoiceChip(
                                    label = mode.label,
                                    selected = p.androidAppLaunchMode == mode,
                                    onClick = { controller.setAndroidAppLaunchMode(mode) }
                                )
                            }
                        }
                        Text(
                            text = when (p.androidAppLaunchMode) {
                                AndroidAppLaunchMode.PC_FREEFORM ->
                                    if (freeform?.privilegeAvailable == true) {
                                        "Unlimited concurrent Freeform windows via 'am start --windowingMode 5 --bounds'."
                                    } else {
                                        "Unrooted fallback via ActivityOptions; true multi-window Freeform requires Root or Shizuku."
                                    }
                                AndroidAppLaunchMode.EMBEDDED_VIRTUAL_DISPLAY ->
                                    "Each app opens in a dedicated VirtualDisplay window with dynamic 5/30/60 fps throttling and automatic HW H.264 -> SW H.264 -> JPEG fallback."
                                AndroidAppLaunchMode.STANDARD_FULLSCREEN ->
                                    "Standard full-screen Android activity launch."
                            },
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                        if (state.androidLaunchNotice != null) {
                            Text(state.androidLaunchNotice, color = palette.accent, fontSize = 11.sp)
                        }
                    }

                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Max Embedded Windows", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            StatusPill(
                                text = if (p.maxEmbeddedWindows == 0) "Unlimited" else "${p.maxEmbeddedWindows} Max",
                                color = palette.green
                            )
                        }
                        Text(
                            text = "Default is Unlimited (0) with zero RAM-tier hard cap. Optional user cap applies only if explicitly chosen.",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0 to "Unlimited", 2 to "2", 4 to "4", 6 to "6", 8 to "8").forEach { (cap, label) ->
                                ChoiceChip(
                                    label = label,
                                    selected = p.maxEmbeddedWindows == cap,
                                    onClick = { controller.setMaxEmbeddedWindows(cap) }
                                )
                            }
                        }

                        Text("Focused Target FPS", color = palette.textSecondary, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 60).forEach { fps ->
                                ChoiceChip(
                                    label = "$fps fps",
                                    selected = p.embeddedTargetFps == fps,
                                    onClick = { controller.setEmbeddedTargetFps(fps) }
                                )
                            }
                        }
                    }

                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("System Freeform Window Policy", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            StatusPill(
                                text = if (freeform?.enableFreeformSupport == true) "Enabled" else "Off / Unverified",
                                color = if (freeform?.enableFreeformSupport == true) palette.green else palette.amber
                            )
                        }
                        SettingSwitchRow(
                            title = "Enable Android Freeform Flags",
                            subtitle = "Reversible toggle setting enable_freeform_support=1 & force_resizable_activities=1 (requires Root/Shizuku)",
                            checked = freeform?.enableFreeformSupport == true && freeform.forceResizableActivities,
                            enabled = freeform?.privilegeAvailable == true,
                            onCheckedChange = { enabled ->
                                controller.setFreeformPolicyEnabled(enabled)
                            }
                        )
                        KeyValueRow("Policy Detail", freeform?.detail ?: "Checking...")
                    }

                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Embedded VirtualDisplay Engine", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            StatusPill(text = "${state.embeddedSessions.size} Active", color = palette.accent)
                        }
                        Text(
                            text = "Unfocused windows throttle to 5 fps; minimized windows pause frame encoding. Hardware encoder exhaustion falls back cleanly to SW H.264 and ImageReader JPEG. Note: DRM-protected video apps may block VirtualDisplay capture.",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                    }

                    GlassCard {
                        Text("Web App Installer & Icon Pack", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Install websites as standalone desktop windows, configure File Explorer options, or choose an icon theme.",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AeroButton(
                                text = "Install Web App...",
                                onClick = { controller.setWebAppInstallerOpen(true) }
                            )
                            AeroOutlinedButton(
                                text = "Open Apps & Runtimes",
                                onClick = { controller.openWindow(WindowKind.APPS_RUNTIMES) }
                            )
                        }
                        if (p.webApps.isNotEmpty()) {
                            p.webApps.forEach { wa ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(wa.name, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Text(wa.url, color = palette.textSecondary, fontSize = 10.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AeroOutlinedButton(text = "Open", onClick = { controller.openWebApp(wa) })
                                        AeroOutlinedButton(text = "Remove", onClick = { controller.removeWebApp(wa.id) })
                                    }
                                }
                            }
                        }
                        Text("Icon Pack Hook", color = palette.textSecondary, fontSize = 12.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconPackMode.entries.forEach { pack ->
                                ChoiceChip(
                                    label = pack.label,
                                    selected = p.iconPackMode == pack,
                                    onClick = { controller.updatePersonalization { it.copy(iconPackMode = pack) } }
                                )
                            }
                        }
                        SettingSwitchRow(
                            title = "File Explorer: Show File Extensions",
                            subtitle = "Display extensions like .txt, .json, and .apk",
                            checked = p.explorerShowExtensions,
                            onCheckedChange = { show ->
                                controller.updatePersonalization { it.copy(explorerShowExtensions = show) }
                            }
                        )
                        SettingSwitchRow(
                            title = "File Explorer: Show Hidden Files",
                            subtitle = "Show dotfiles inside workspace and Phone Storage (D:)",
                            checked = p.explorerShowHidden,
                            onCheckedChange = { show ->
                                controller.updatePersonalization { it.copy(explorerShowHidden = show) }
                            }
                        )
                    }
                }
                SettingsCategory.ACCOUNTS -> {
                    val p = state.personalization
                    var nameDraft by remember(p.profileName) { mutableStateOf(p.profileName) }
                    val avatarBitmap = remember(p.avatarPath) {
                        p.avatarPath?.let { path ->
                            runCatching {
                                val f = File(path)
                                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
                            }.getOrNull()
                        }
                    }

                    GlassCard {
                        Text("Local Profile", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (avatarBitmap != null) {
                                Image(
                                    bitmap = avatarBitmap,
                                    contentDescription = p.profileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp).clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(palette.accent.copy(alpha = 0.24f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = p.profileName.take(2).uppercase(),
                                        color = palette.accent,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(p.profileName, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AeroOutlinedButton(
                                        text = "Choose Avatar...",
                                        onClick = { avatarPicker.launch(arrayOf("image/*")) }
                                    )
                                    if (p.avatarPath != null) {
                                        AeroOutlinedButton(
                                            text = "Reset",
                                            onClick = { controller.updatePersonalization { it.copy(avatarPath = null) } }
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            singleLine = true,
                            label = { Text("Display Name", fontSize = 11.sp) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AeroButton(
                                text = "Save Profile Name",
                                onClick = {
                                    val clean = nameDraft.trim().ifBlank { "Administrator" }
                                    controller.updatePersonalization { it.copy(profileName = clean) }
                                }
                            )
                        }
                        KeyValueRow("Privilege Mode", state.profile?.privilegeMode?.name ?: "STANDARD")
                    }
                }
                SettingsCategory.TIME_LANGUAGE -> {
                    GlassCard {
                        Text("Date & Time", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("12-hour", state.personalization.clockFormat == ClockFormat.H12) {
                                controller.updatePersonalization { it.copy(clockFormat = ClockFormat.H12) }
                            }
                            ChoiceChip("24-hour", state.personalization.clockFormat == ClockFormat.H24) {
                                controller.updatePersonalization { it.copy(clockFormat = ClockFormat.H24) }
                            }
                        }
                    }
                }
                SettingsCategory.PRIVACY_SECURITY -> {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Phone Storage (D:)", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            StatusPill(
                                text = if (state.hasPhoneStoragePermission) "Granted" else "Not Granted",
                                color = if (state.hasPhoneStoragePermission) palette.green else palette.amber
                            )
                        }
                        Text(
                            text = "Allows File Explorer to browse and manage shared folders (Download, Documents, Pictures, DCIM) on Phone Storage (D:).",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AeroButton(
                                text = if (state.hasPhoneStoragePermission) "Manage Access" else "Grant Access",
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        controller.openPhoneStorageSettings()
                                    } else {
                                        legacyStoragePermLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                                Manifest.permission.WRITE_EXTERNAL_STORAGE
                                            )
                                        )
                                    }
                                }
                            )
                            AeroOutlinedButton(
                                text = "Re-check",
                                onClick = { controller.refreshPhoneStorageStatus() }
                            )
                        }
                    }

                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Privilege & Root Bridge", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            StatusPill(
                                text = state.profile?.privilegeMode?.name ?: "STANDARD",
                                color = if (state.profile?.rootGrantVerified == true) palette.green else palette.amber
                            )
                        }
                        KeyValueRow("Diagnostic Detail", state.privilegeSnapshot?.statusDetail ?: "Pending...")
                        KeyValueRow("Root Binary", state.profile?.suBinaryPath ?: "Not visible in sandbox")
                        AeroOutlinedButton(
                            text = "Re-check Root",
                            onClick = { controller.recheckPrivilege() }
                        )
                    }

                    GlassCard {
                        Text("Host Bridge Security", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        SettingSwitchRow(
                            title = "Host Bridge shell.exec",
                            subtitle = "OFF by default. Enables authenticated Unix socket shell commands.",
                            checked = state.hostBridgeShellExecEnabled,
                            onCheckedChange = { want ->
                                if (want) showShellExecConfirm = true else controller.setHostBridgeShellExecEnabled(false)
                            }
                        )
                        KeyValueRow("Socket Path", state.hostBridgeSocketPath, monospaceValue = true)
                        KeyValueRow("Session Auth", state.hostBridgeTokenPreview, monospaceValue = true)
                    }

                    GlassCard {
                        Text("Phantom Process Killer Guide", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = state.phantomProcessGuide.ifEmpty {
                                "adb shell \"/system/bin/device_config put activity_manager max_phantom_processes 2147483647\""
                            },
                            color = palette.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = AeroMonoFamily
                        )
                    }
                }
                SettingsCategory.DEVELOPER -> {
                    GlassCard {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.DeveloperMode, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text("Developer Diagnostics", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        SettingSwitchRow(
                            title = "Force Unrooted Test Mode",
                            subtitle = "Simulates unrooted SHIZUKU/STANDARD + WINE_PROOT fallback safely",
                            checked = state.forceUnrootedTestMode,
                            onCheckedChange = { controller.setForceUnrootedTestMode(it) }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AeroOutlinedButton(
                                text = "Reset Window Layout",
                                onClick = { controller.resetWindowLayout() }
                            )
                            AeroOutlinedButton(
                                text = "Test RPC telemetry.get",
                                onClick = { controller.runHostBridgeRpcTest("telemetry.get", JSONObject()) }
                            )
                        }
                    }

                    GlassCard {
                        Text("VirtualDisplay & Codec Fallback Telemetry", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        KeyValueRow("Active Embedded Sessions", "${state.embeddedSessions.size} (Cap: ${if (state.personalization.maxEmbeddedWindows == 0) "Unlimited" else state.personalization.maxEmbeddedWindows})")
                        KeyValueRow("Encoder Hierarchy", "HW H.264 -> SW H.264 -> ImageReader JPEG (0x03)")
                        KeyValueRow("Focus Throttling", "Focused ${state.personalization.embeddedTargetFps} fps · Background 5 fps · Minimized Paused")
                        KeyValueRow("Memory Guard", if (state.isLowMemoryWarning) "LOW RAM (< 1 GiB)" else "Nominal")
                    }

                    GlassCard {
                        Text("Host Bridge Event Log", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (state.hostBridgeLog.isEmpty()) "No RPC events recorded yet." else state.hostBridgeLog.takeLast(8).joinToString("\n"),
                            color = if (state.hostBridgeLog.isEmpty()) palette.textSecondary else palette.accent,
                            fontSize = 10.sp,
                            fontFamily = AeroMonoFamily
                        )
                    }
                }
                SettingsCategory.UPDATE -> UpdateCenterScreen(state = state, controller = controller)
                SettingsCategory.DIAGNOSTICS -> Unit
            }
        }
    }
}

@Composable
private fun SystemSettingsPane(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    val p = state.profile

    GlassCard {
        val pState = state.personalization
        Text("Display", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

        Text("Desktop UI Scale", color = palette.textSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                0.75f to "75% (Recommended)",
                0.85f to "85%",
                1.00f to "100%",
                1.25f to "125%"
            ).forEach { (scaleVal, label) ->
                val selected = kotlin.math.abs(pState.uiScale - scaleVal) < 0.03f
                ChoiceChip(
                    label = label,
                    selected = selected,
                    onClick = { controller.updatePersonalization { it.copy(uiScale = scaleVal) } }
                )
            }
        }

        Text("Display Orientation & Statusbar", color = palette.textSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DisplayOrientationMode.entries.forEach { mode ->
                ChoiceChip(
                    label = mode.label,
                    selected = pState.displayOrientation == mode,
                    onClick = { controller.updatePersonalization { it.copy(displayOrientation = mode) } }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusbarMode.entries.forEach { mode ->
                ChoiceChip(
                    label = "Statusbar: ${mode.label}",
                    selected = pState.statusbarMode == mode,
                    onClick = { controller.updatePersonalization { it.copy(statusbarMode = mode) } }
                )
            }
        }
        SettingSwitchRow(
            title = "Rotation Lock",
            subtitle = "Keep current screen orientation locked when Display Orientation is Auto",
            checked = pState.rotationLock,
            onCheckedChange = { locked ->
                controller.updatePersonalization { it.copy(rotationLock = locked) }
            }
        )

        Text(
            text = "Brightness Preview (${(pState.brightnessPreview * 100).toInt()}%)",
            color = palette.textSecondary,
            fontSize = 12.sp
        )
        Win11Slider(
            value = pState.brightnessPreview,
            onValueChange = { valNext ->
                controller.updatePersonalization { it.copy(brightnessPreview = valNext) }
            },
            valueRange = 0.25f..1.0f
        )
    }

    GlassCard {
        Text("Storage & Power", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        val t = state.telemetry
        KeyValueRow(
            "Internal Storage",
            t?.let { "${StorageFormatter.formatMb(it.freeStorageMb)} free of ${StorageFormatter.formatMb(it.totalStorageMb)}" } ?: "--"
        )
        KeyValueRow(
            "Battery",
            t?.let { "${it.batteryPercent}% (${if (it.isCharging) "Charging" else "Discharging"})" } ?: "--"
        )
        KeyValueRow("Thermal State", t?.thermalStatus ?: "UNKNOWN")
        AeroOutlinedButton(
            text = "View Drives in This PC",
            onClick = { controller.openWindow(WindowKind.EXPLORER, explorerTarget = ExplorerLocation.THIS_PC) }
        )
    }

    GlassCard {
        Text("About & Hardware Specs", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (p != null) {
            KeyValueRow("Device", "${p.manufacturer} ${p.deviceModel}")
            KeyValueRow("Android", "${p.androidRelease} (SDK ${p.androidSdkInt})")
            KeyValueRow("GPU / Pack", "${p.gpuRenderer} -> ${p.driverPackId}")
            KeyValueRow("RAM Soft Cap", "${StorageFormatter.formatMb(p.ramCapMb)} (${p.ramCapPercent}%)")
            KeyValueRow("Recommended Backend", p.recommendedBackend.name, monospaceValue = true)
        }
        KeyValueRow("AeroDesk Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", monospaceValue = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AeroButton(
                text = "About AeroDesk",
                onClick = { controller.openWindow(WindowKind.ABOUT) }
            )
            AeroOutlinedButton(
                text = "Refresh Hardware",
                onClick = { controller.refreshProfile() }
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalAeroPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = palette.textSecondary, fontSize = 11.sp)
        }
        Win11Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAeroPalette.current
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(5.dp),
        color = if (selected) palette.accent.copy(alpha = 0.20f) else palette.cardBg,
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border)
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
