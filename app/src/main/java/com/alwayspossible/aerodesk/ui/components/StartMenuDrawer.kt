// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.core.profiler.DeviceProfile
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.theme.AeroColors

@Composable
fun StartMenuDrawer(
    profile: DeviceProfile?,
    onSelectWindow: (WindowKind) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .widthIn(min = 290.dp, max = 420.dp)
            .padding(horizontal = 14.dp, vertical = 74.dp),
        shape = RoundedCornerShape(20.dp),
        color = AeroColors.GlassSurfaceElevated,
        border = BorderStroke(1.dp, AeroColors.GlassBorder),
        shadowElevation = 22.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "AeroDesk",
                        color = AeroColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Powered by Always Possible · v${BuildConfig.VERSION_NAME}",
                        color = AeroColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }

                if (profile != null) {
                    StatusPill(
                        text = if (profile.forcedUnrootedTestMode) {
                            "${profile.privilegeMode.name} (SIM)"
                        } else {
                            profile.privilegeMode.name
                        },
                        color = if (profile.forcedUnrootedTestMode) {
                            AeroColors.AccentAmber
                        } else {
                            AeroColors.AccentCyan
                        }
                    )
                }
            }

            if (profile?.needsPhantomProcessNotice == true) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AeroColors.AccentAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AeroColors.AccentAmber.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectWindow(WindowKind.SETTINGS) }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = AeroColors.AccentAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "SDK ${profile.androidSdkInt} non-root: Phantom Process Killer fix recommended (tap Settings)",
                            color = AeroColors.AccentAmber,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Text(
                text = "Pinned Workspace Slots",
                color = AeroColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StartTile(
                        title = "Device Profiler",
                        subtitle = profile?.recommendedBackend?.name ?: "Scanning...",
                        icon = Icons.Rounded.Memory,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectWindow(WindowKind.PROFILER) }
                    )
                    StartTile(
                        title = "File Explorer",
                        subtitle = "Z:\\ Workspace",
                        icon = Icons.Rounded.Folder,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectWindow(WindowKind.EXPLORER) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StartTile(
                        title = "Wine Desktop",
                        subtitle = "Stub · M2 Pack",
                        icon = Icons.Rounded.DesktopWindows,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectWindow(WindowKind.BACKENDS) }
                    )
                    StartTile(
                        title = "Linux Dev",
                        subtitle = "ARM64 code-server",
                        icon = Icons.Rounded.Terminal,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectWindow(WindowKind.BACKENDS) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StartTile(
                        title = "AVF VM Slot",
                        subtitle = if (profile?.hasDevKvm == true && profile.androidSdkInt >= 36) {
                            "Eligible"
                        } else {
                            "Dormant"
                        },
                        icon = Icons.Rounded.DeveloperBoard,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectWindow(WindowKind.BACKENDS) }
                    )
                    StartTile(
                        title = "Settings",
                        subtitle = "Bridge & Dev Mode",
                        icon = Icons.Rounded.Settings,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectWindow(WindowKind.SETTINGS) }
                    )
                }

                StartTile(
                    title = "About AeroDesk",
                    subtitle = "${BuildConfig.RELEASE_CHANNEL.uppercase()} · License & Notices",
                    icon = Icons.Rounded.Info,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectWindow(WindowKind.ABOUT) }
                )
            }
        }
    }
}

@Composable
private fun StartTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, AeroColors.GlassBorder)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = AeroColors.AccentCyan,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    color = AeroColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = AeroColors.TextSecondary,
                    fontSize = 10.sp
                )
            }
        }
    }
}
