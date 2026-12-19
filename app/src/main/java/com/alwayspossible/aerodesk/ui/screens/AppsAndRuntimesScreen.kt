// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette

@Composable
fun AppsAndRuntimesScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    val p = state.profile

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Apps & Runtime Environments",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Milestone 1 runtime slots (binaries download in Milestone 2; Remote Windows RDP deferred to v2)",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
            }
            if (p != null) {
                StatusPill(text = "${p.gpuFamily.name} · ${p.driverPackId.substringAfter("pack-")}")
            }
        }

        state.backendCards.forEach { card ->
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = card.backend.displayName,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(
                        text = if (card.supported) "Ready Slot" else "Dormant / Advisory",
                        color = if (card.supported) palette.green else palette.amber
                    )
                }

                Text(
                    text = card.backend.description,
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )

                val prep = card.prepareResult
                if (prep != null) {
                    KeyValueRow("Slot Status", prep.statusLabel)
                    Text(prep.summary, color = palette.textSecondary, fontSize = 11.sp)
                    if (prep.envPreview.isNotEmpty()) {
                        Text(
                            text = prep.envPreview.entries.joinToString("\n") { (k, v) -> "$k=$v" },
                            color = palette.accent,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                if (card.lastLaunchMessage != null) {
                    Text(card.lastLaunchMessage, color = palette.amber, fontSize = 11.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { controller.prepareBackend(card.backend.id) }) {
                        Text("Refresh Env", fontSize = 11.sp)
                    }
                    Button(onClick = { controller.launchBackendStub(card.backend.id) }) {
                        Text("Test Slot", fontSize = 11.sp)
                    }
                }
            }
        }

        Text(
            text = "Milestone 2 Pack Manifest (packs.json)",
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )

        if (state.manifestError != null) {
            GlassCard(borderColor = palette.red.copy(alpha = 0.5f)) {
                Text(state.manifestError, color = palette.red, fontSize = 12.sp)
            }
        } else if (state.packManifest != null) {
            state.packManifest.packs.forEach { pack ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pack.name,
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(text = "${pack.approxSizeMb} MB")
                    }
                    KeyValueRow("Pack ID", pack.id, monospaceValue = true)
                    KeyValueRow("Min RAM", "${pack.minRamMb} MB")
                    KeyValueRow("SHA-256", pack.sha256, monospaceValue = true, valueColor = palette.amber)
                    KeyValueRow("URL", pack.url, monospaceValue = true)
                    KeyValueRow("Licenses", pack.licenses.joinToString(", "))
                }
            }
        }
    }
}
