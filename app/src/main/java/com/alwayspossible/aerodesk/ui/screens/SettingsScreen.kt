// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.state.AccentPreset
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.state.ClockFormat
import com.alwayspossible.aerodesk.state.DesktopIconSize
import com.alwayspossible.aerodesk.state.ExplorerLocation
import com.alwayspossible.aerodesk.state.SettingsCategory
import com.alwayspossible.aerodesk.state.TaskbarAlignment
import com.alwayspossible.aerodesk.state.ThemeMode
import com.alwayspossible.aerodesk.state.WallpaperPreset
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import org.json.JSONObject

@Composable
fun SettingsScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    var showShellExecConfirm by remember { mutableStateOf(false) }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            controller.importCustomWallpaper(uri)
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
        // Left Sidebar
        Column(
            modifier = Modifier
                .width(185.dp)
                .fillMaxHeight()
                .background(palette.sidebarBg)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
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
                leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(15.dp)) },
                modifier = Modifier.fillMaxWidth()
            )

            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                filteredCategories.forEach { cat ->
                    val selected = state.settingsCategory == cat
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (selected) palette.accent.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { controller.setSettingsCategory(cat) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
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
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        }

        VerticalDivider(color = palette.border)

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
                    GlassCard {
                        Text("Input & Pointer Mode", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        SettingSwitchRow(
                            title = "Touch-Friendly Mode",
                            subtitle = "Single-tap desktop shortcuts; turn off for desktop double-click",
                            checked = state.personalization.singleTapOpen,
                            onCheckedChange = { checked ->
                                controller.updatePersonalization {
                                    it.copy(singleTapOpen = checked, touchMode = checked)
                                }
                            }
                        )
                        KeyValueRow("Secondary Click", "Mouse right-click or touch long-press on Desktop")
                    }
                }
                SettingsCategory.NETWORK_INTERNET -> {
                    GlassCard {
                        Text("Local IPC & Connectivity", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        KeyValueRow("Host Bridge Socket", if (state.hostBridgeRunning) "Active (Unix Domain Socket)" else "Stopped")
                        KeyValueRow("TCP Loopback / LAN", "Disabled by security policy (no 0.0.0.0 binds)")
                        KeyValueRow("Remote Windows (RDP)", "Deferred to v2")
                    }
                }
                SettingsCategory.PERSONALIZATION -> {
                    val p = state.personalization
                    GlassCard {
                        Text("Theme & Accent", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                ChoiceChip(
                                    label = if (mode == ThemeMode.DARK) "Dark" else "Light",
                                    selected = p.themeMode == mode,
                                    onClick = { controller.updatePersonalization { it.copy(themeMode = mode) } }
                                )
                            }
                        }

                        Text("Accent Color", color = palette.textSecondary, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AccentPreset.entries.forEach { preset ->
                                val selected = p.accentPreset == preset
                                Surface(
                                    modifier = Modifier
                                        .size(28.dp)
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
                        OutlinedButton(onClick = { wallpaperPicker.launch(arrayOf("image/*")) }) {
                            Text("Browse Phone Photo...", fontSize = 11.sp)
                        }
                    }

                    GlassCard {
                        Text("Taskbar & Desktop Icons", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                }
                SettingsCategory.APPS -> {
                    GlassCard {
                        Text("Apps & Runtimes", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Inspect Wine, Linux Dev, and dormant AVF runtime slots plus Milestone 2 packs.",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                        Button(onClick = { controller.openWindow(WindowKind.APPS_RUNTIMES) }) {
                            Text("Open Apps & Runtimes", fontSize = 11.sp)
                        }
                    }
                }
                SettingsCategory.ACCOUNTS -> {
                    GlassCard {
                        Text("Local Profile", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        KeyValueRow("Account", "Always Possible (Local Administrator)")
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
                            Button(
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
                            ) {
                                Text(
                                    text = if (state.hasPhoneStoragePermission) "Manage Access" else "Grant Access",
                                    fontSize = 11.sp
                                )
                            }
                            OutlinedButton(onClick = { controller.refreshPhoneStorageStatus() }) {
                                Text("Re-check", fontSize = 11.sp)
                            }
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
                        OutlinedButton(onClick = { controller.recheckPrivilege() }) {
                            Text("Re-check Root", fontSize = 11.sp)
                        }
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
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                SettingsCategory.DEVELOPER -> {
                    GlassCard {
                        Text("Developer Testing", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        SettingSwitchRow(
                            title = "Force Unrooted Test Mode",
                            subtitle = "Simulates unrooted SHIZUKU/STANDARD + WINE_PROOT fallback safely",
                            checked = state.forceUnrootedTestMode,
                            onCheckedChange = { controller.setForceUnrootedTestMode(it) }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { controller.resetWindowLayout() }) {
                                Text("Reset Window Layout", fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = { controller.runHostBridgeRpcTest("telemetry.get", JSONObject()) }) {
                                Text("Test RPC telemetry.get", fontSize = 11.sp)
                            }
                        }
                        if (state.hostBridgeLog.isNotEmpty()) {
                            Text(
                                text = state.hostBridgeLog.takeLast(5).joinToString("\n"),
                                color = palette.accent,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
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
        Text("Display", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            text = "Brightness Preview (${(state.personalization.brightnessPreview * 100).toInt()}%)",
            color = palette.textSecondary,
            fontSize = 12.sp
        )
        Slider(
            value = state.personalization.brightnessPreview,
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
            t?.let { "${it.freeStorageMb / 1024} GB free of ${it.totalStorageMb / 1024} GB" } ?: "--"
        )
        KeyValueRow(
            "Battery",
            t?.let { "${it.batteryPercent}% (${if (it.isCharging) "Charging" else "Discharging"})" } ?: "--"
        )
        KeyValueRow("Thermal State", t?.thermalStatus ?: "UNKNOWN")
        OutlinedButton(onClick = { controller.openWindow(WindowKind.EXPLORER, explorerTarget = ExplorerLocation.THIS_PC) }) {
            Text("View Drives in This PC", fontSize = 11.sp)
        }
    }

    GlassCard {
        Text("About & Hardware Specs", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (p != null) {
            KeyValueRow("Device", "${p.manufacturer} ${p.deviceModel}")
            KeyValueRow("Android", "${p.androidRelease} (SDK ${p.androidSdkInt})")
            KeyValueRow("GPU / Pack", "${p.gpuRenderer} -> ${p.driverPackId}")
            KeyValueRow("RAM Soft Cap", "${p.ramCapMb} MB (${p.ramCapPercent}%)")
            KeyValueRow("Recommended Backend", p.recommendedBackend.name, monospaceValue = true)
        }
        KeyValueRow("AeroDesk Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", monospaceValue = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { controller.openWindow(WindowKind.ABOUT) }) {
                Text("About AeroDesk", fontSize = 11.sp)
            }
            OutlinedButton(onClick = { controller.refreshProfile() }) {
                Text("Refresh Hardware", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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
        shape = RoundedCornerShape(6.dp),
        color = if (selected) palette.accent.copy(alpha = 0.20f) else palette.cardBg,
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border)
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.textPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
