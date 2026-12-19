// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.state.ExplorerEntry
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroColors

@Composable
fun FileExplorerScreen(
    currentRelativePath: String,
    entries: List<ExplorerEntry>,
    error: String?,
    onNavigate: (String) -> Unit
) {
    val windowsPreviewPath = if (currentRelativePath.isEmpty()) {
        "Z:\\"
    } else {
        "Z:\\" + currentRelativePath.replace('/', '\\')
    }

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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AeroDesk Explorer",
                    color = AeroColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = windowsPreviewPath,
                    color = AeroColors.AccentCyanSoft,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row {
                if (currentRelativePath.isNotEmpty()) {
                    IconButton(onClick = {
                        val parent = currentRelativePath.substringBeforeLast('/', "")
                        onNavigate(parent)
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Up",
                            tint = AeroColors.TextPrimary
                        )
                    }
                }
                IconButton(onClick = { onNavigate(currentRelativePath) }) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = AeroColors.AccentCyan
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        tint = AeroColors.AccentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Virtual Drives",
                        color = AeroColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                StatusPill(text = "Scoped via Host Bridge", color = AeroColors.AccentGreen)
            }

            Text(
                text = "• Z:\\  -> App-private sandbox (live storage.list)\n• C:\\  -> Wine prefix slot (Milestone 2)",
                color = AeroColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        if (error != null) {
            GlassCard(borderColor = AeroColors.AccentRed.copy(alpha = 0.5f)) {
                Text(text = error, color = AeroColors.AccentRed, fontSize = 12.sp)
            }
        }

        GlassCard {
            Text(
                text = "Directory Contents (${entries.size})",
                color = AeroColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (entries.isEmpty()) {
                Text(
                    text = "Directory is empty.",
                    color = AeroColors.TextSecondary,
                    fontSize = 12.sp
                )
            } else {
                entries.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = entry.isDirectory) {
                                val next = if (currentRelativePath.isEmpty()) {
                                    entry.name
                                } else {
                                    "$currentRelativePath/${entry.name}"
                                }
                                onNavigate(next)
                            }
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) AeroColors.AccentCyan else AeroColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = entry.name,
                                color = AeroColors.TextPrimary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text(
                            text = if (entry.isDirectory) "<DIR>" else "${entry.sizeBytes} B",
                            color = AeroColors.TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
