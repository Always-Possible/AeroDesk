// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.manifests.PackManifest
import com.alwayspossible.aerodesk.state.BackendCardState
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroColors

@Composable
fun BackendsAndPacksScreen(
    backendCards: List<BackendCardState>,
    packManifest: PackManifest?,
    manifestError: String?,
    onPrepareBackend: (String) -> Unit,
    onLaunchBackendStub: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Runtime Backends (Milestone 1 Stubs)",
            color = AeroColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "No Wine/DXVK/QEMU binaries are bundled in Milestone 1. Remote Windows (RDP/Moonlight) is deferred to v2.",
            color = AeroColors.TextSecondary,
            fontSize = 11.sp
        )

        backendCards.forEach { card ->
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = card.backend.displayName,
                        color = AeroColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(
                        text = if (card.supported) "Supported" else "Dormant / Advisory",
                        color = if (card.supported) AeroColors.AccentGreen else AeroColors.AccentAmber
                    )
                }

                Text(
                    text = card.backend.description,
                    color = AeroColors.TextSecondary,
                    fontSize = 11.sp
                )

                val prep = card.prepareResult
                if (prep != null) {
                    KeyValueRow("Status", prep.statusLabel)
                    Text(
                        text = prep.summary,
                        color = AeroColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    if (prep.envPreview.isNotEmpty()) {
                        val envText = prep.envPreview.entries.joinToString("\n") { (k, v) -> "$k=$v" }
                        Text(
                            text = envText,
                            color = AeroColors.AccentCyanSoft,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                if (card.lastLaunchMessage != null) {
                    Text(
                        text = card.lastLaunchMessage,
                        color = AeroColors.AccentAmber,
                        fontSize = 11.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onPrepareBackend(card.backend.id) }) {
                        Text("Refresh Env", fontSize = 11.sp)
                    }
                    Button(
                        onClick = { onLaunchBackendStub(card.backend.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = AeroColors.AccentCyan)
                    ) {
                        Text("Test Stub Launch", fontSize = 11.sp)
                    }
                }
            }
        }

        Text(
            text = "Runtime Pack Manifest (packs.json)",
            color = AeroColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )

        if (manifestError != null) {
            GlassCard(borderColor = AeroColors.AccentRed.copy(alpha = 0.5f)) {
                Text(manifestError, color = AeroColors.AccentRed, fontSize = 12.sp)
            }
        } else if (packManifest != null) {
            Text(
                text = "Manifest schema v${packManifest.schema} · ${packManifest.packs.size} Milestone 2 placeholder packs",
                color = AeroColors.TextSecondary,
                fontSize = 11.sp
            )

            packManifest.packs.forEach { pack ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pack.name,
                            color = AeroColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(text = "${pack.approxSizeMb} MB", color = AeroColors.AccentCyanSoft)
                    }
                    KeyValueRow("Pack ID", pack.id, monospaceValue = true)
                    KeyValueRow("Min RAM", "${pack.minRamMb} MB")
                    KeyValueRow("SHA-256", pack.sha256, monospaceValue = true, valueColor = AeroColors.AccentAmber)
                    KeyValueRow("URL", pack.url, monospaceValue = true)
                    KeyValueRow("Licenses", pack.licenses.joinToString(", "))
                }
            }
        }
    }
}
