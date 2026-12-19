// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.core.profiler.DeviceProfile
import com.alwayspossible.aerodesk.privilege.PrivilegeSnapshot
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroColors

@Composable
fun DeviceProfilerScreen(
    isProfiling: Boolean,
    profile: DeviceProfile?,
    privilegeSnapshot: PrivilegeSnapshot?,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Hardware & Capability Profiler",
                    color = AeroColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Live routing for privilege, GPU pack & RAM tier",
                    color = AeroColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
            Button(
                onClick = onRefresh,
                colors = ButtonDefaults.buttonColors(containerColor = AeroColors.AccentCyan)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (isProfiling && profile == null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = AeroColors.AccentCyan,
                    strokeWidth = 2.dp
                )
                Text("Probing hardware and EGL capabilities...", color = AeroColors.TextSecondary, fontSize = 12.sp)
            }
            return
        }

        if (profile == null) {
            Text("Profile unavailable.", color = AeroColors.AccentRed, fontSize = 12.sp)
            return
        }

        if (profile.forcedUnrootedTestMode) {
            GlassCard(borderColor = AeroColors.AccentAmber.copy(alpha = 0.6f)) {
                StatusPill(text = "FORCE UNROOTED TEST MODE ACTIVE", color = AeroColors.AccentAmber)
                Text(
                    text = "Root grant is suppressed in Developer Settings so unrooted SHIZUKU/STANDARD + WINE_PROOT fallback can be verified safely.",
                    color = AeroColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Routing Decision", color = AeroColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                StatusPill(text = profile.recommendedBackend.name, color = AeroColors.AccentCyan)
            }
            KeyValueRow("Privilege Mode", profile.privilegeMode.name, monospaceValue = true)
            KeyValueRow("Recommended Backend", profile.recommendedBackend.name, monospaceValue = true)
            KeyValueRow("Driver Pack ID", profile.driverPackId, monospaceValue = true)
            KeyValueRow("RAM Soft Cap", "${profile.ramCapMb} MB (${profile.ramCapPercent}%)", monospaceValue = true)
            KeyValueRow(
                "Phantom Process Notice",
                if (profile.needsPhantomProcessNotice) "YES (SDK >= 31 non-root)" else "NO",
                valueColor = if (profile.needsPhantomProcessNotice) AeroColors.AccentAmber else AeroColors.AccentGreen
            )
        }

        GlassCard {
            Text("Device & Memory", color = AeroColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            KeyValueRow("Manufacturer / Model", "${profile.manufacturer} ${profile.deviceModel}")
            KeyValueRow("Android Version", "Android ${profile.androidRelease} (SDK ${profile.androidSdkInt})")
            KeyValueRow("Supported ABIs", profile.supportedAbis.joinToString(", ").ifEmpty { "Unknown" }, monospaceValue = true)
            KeyValueRow("Total RAM", "${profile.totalRamMb} MB")
            KeyValueRow("Available RAM", "${profile.availableRamMb} MB")
            KeyValueRow("Free Internal Storage", "${profile.freeInternalStorageMb} MB / ${profile.totalInternalStorageMb} MB")
        }

        GlassCard {
            Text("GPU & Virtualization", color = AeroColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            KeyValueRow("GPU Renderer", profile.gpuRenderer, monospaceValue = true)
            KeyValueRow("GPU Vendor", profile.gpuVendor, monospaceValue = true)
            KeyValueRow("GPU Family", profile.gpuFamily.name, monospaceValue = true)
            KeyValueRow(
                "/dev/kvm",
                if (profile.hasDevKvm) "Present" else "Absent",
                valueColor = if (profile.hasDevKvm) AeroColors.AccentGreen else AeroColors.TextSecondary
            )
            KeyValueRow(
                "AVF System Feature",
                if (profile.hasAvfSystemFeature) "Supported" else "Absent",
                valueColor = if (profile.hasAvfSystemFeature) AeroColors.AccentGreen else AeroColors.TextSecondary
            )
            KeyValueRow(
                "AVF Eligibility (SDK >= 36)",
                if (profile.hasDevKvm && profile.hasAvfSystemFeature && profile.androidSdkInt >= 36) {
                    "Eligible"
                } else {
                    "Dormant"
                }
            )
        }

        GlassCard {
            Text("Privilege Surface", color = AeroColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            KeyValueRow(
                "su / Magisk / KernelSU Binary",
                if (profile.suBinaryPresent) {
                    "Present (${profile.suBinaryPath ?: "PATH"} · ${profile.rootMechanismHint ?: "su"})"
                } else {
                    "Not detected in sandbox-visible paths"
                }
            )
            KeyValueRow(
                "Root Grant Verified",
                privilegeSnapshot?.rootStatus?.detail ?: profile.rootGrantVerified.toString(),
                valueColor = if (profile.rootGrantVerified) AeroColors.AccentGreen else AeroColors.TextSecondary
            )
            KeyValueRow(
                "Shizuku Installed",
                if (profile.shizukuInstalled) "Installed" else "Not installed"
            )
            KeyValueRow(
                "Shizuku Bridge",
                privilegeSnapshot?.shizukuStatus?.detail ?: profile.shizukuAvailable.toString(),
                valueColor = if (profile.shizukuAvailable) AeroColors.AccentGreen else AeroColors.TextSecondary
            )
        }
    }
}
