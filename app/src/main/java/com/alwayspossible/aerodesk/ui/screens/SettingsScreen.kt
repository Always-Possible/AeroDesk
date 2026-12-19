// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroColors
import org.json.JSONObject

@Composable
fun SettingsScreen(
    forceUnrootedTestMode: Boolean,
    shellExecEnabled: Boolean,
    hostBridgeRunning: Boolean,
    hostBridgeSocketPath: String,
    hostBridgeTokenPreview: String,
    hostBridgeLog: List<String>,
    phantomProcessGuide: String,
    onToggleForceUnrooted: (Boolean) -> Unit,
    onToggleShellExec: (Boolean) -> Unit,
    onTestRpc: (String, JSONObject) -> Unit,
    onOpenAbout: () -> Unit
) {
    var showShellExecConfirm by remember { mutableStateOf(false) }

    if (showShellExecConfirm) {
        AlertDialog(
            onDismissRequest = { showShellExecConfirm = false },
            title = { Text("Enable Host Bridge shell.exec?") },
            text = {
                Text(
                    "Enabling shell.exec allows authenticated local Unix socket clients (presenting the per-session 256-bit token) to execute commands via the active privilege provider. Keep this OFF unless debugging."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showShellExecConfirm = false
                        onToggleShellExec(true)
                    }
                ) {
                    Text("Enable", color = AeroColors.AccentAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showShellExecConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Settings & Developer Bridge",
            color = AeroColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        GlassCard {
            Text("Developer Settings", color = AeroColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Force Unrooted Test Mode",
                        color = AeroColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Simulates unrooted SHIZUKU/STANDARD + WINE_PROOT fallback on rooted devices",
                        color = AeroColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = forceUnrootedTestMode,
                    onCheckedChange = onToggleForceUnrooted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Host Bridge shell.exec",
                        color = AeroColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Disabled by default for security. Requires explicit confirmation.",
                        color = AeroColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = shellExecEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) {
                            showShellExecConfirm = true
                        } else {
                            onToggleShellExec(false)
                        }
                    }
                )
            }
        }

        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Host Bridge Unix Socket", color = AeroColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                StatusPill(
                    text = if (hostBridgeRunning) "Listening" else "Stopped",
                    color = if (hostBridgeRunning) AeroColors.AccentGreen else AeroColors.AccentRed
                )
            }
            KeyValueRow("Socket Path", hostBridgeSocketPath, monospaceValue = true)
            KeyValueRow("Session Auth", hostBridgeTokenPreview, monospaceValue = true)
            KeyValueRow("TCP Binding", "Disabled (Local Unix socket + UID + 256-bit token)")

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onTestRpc("telemetry.get", JSONObject()) }) {
                    Text("RPC telemetry.get", fontSize = 10.sp)
                }
                Button(
                    onClick = {
                        onTestRpc("shell.exec", JSONObject().put("command", "id"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AeroColors.AccentCyan)
                ) {
                    Text("Test shell.exec", fontSize = 10.sp)
                }
            }

            if (hostBridgeLog.isNotEmpty()) {
                Text(
                    text = hostBridgeLog.takeLast(5).joinToString("\n"),
                    color = AeroColors.AccentCyanSoft,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        GlassCard {
            Text(
                text = "Phantom Process Killer Fix (process.fix_limits)",
                color = AeroColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = phantomProcessGuide.ifEmpty {
                    "adb shell \"/system/bin/device_config set_sync_disabled_for_tests persistent\"\nadb shell \"/system/bin/device_config put activity_manager max_phantom_processes 2147483647\""
                },
                color = AeroColors.TextSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        GlassCard {
            Text("About AeroDesk", color = AeroColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            KeyValueRow("Publisher", "Always Possible")
            KeyValueRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", monospaceValue = true)
            KeyValueRow("Channel", BuildConfig.RELEASE_CHANNEL.uppercase(), monospaceValue = true)
            KeyValueRow("License", "GPL-3.0-or-later OR Commercial")
            OutlinedButton(onClick = onOpenAbout) {
                Text("Open About AeroDesk", fontSize = 11.sp)
            }
        }
    }
}
