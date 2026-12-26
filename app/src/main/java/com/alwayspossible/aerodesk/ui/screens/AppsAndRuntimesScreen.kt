// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.manifests.PackInstallState
import com.alwayspossible.aerodesk.manifests.RuntimePack
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.state.SettingsCategory
import com.alwayspossible.aerodesk.state.WindowKind
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.workspace.StorageFormatter

@Composable
fun AppsAndRuntimesScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    val p = state.profile

    var pendingImportPack by remember { mutableStateOf<RuntimePack?>(null) }
    var optionalShaInput by remember { mutableStateOf("") }
    var showShaDialogForUri by remember { mutableStateOf<Pair<RuntimePack, android.net.Uri>?>(null) }
    var showRunExeDialog by remember { mutableStateOf(false) }
    var exePathInput by remember { mutableStateOf("") }

    val archivePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetPack = pendingImportPack
        pendingImportPack = null
        if (uri != null && targetPack != null) {
            optionalShaInput = ""
            showShaDialogForUri = targetPack to uri
        }
    }

    if (showShaDialogForUri != null) {
        val (pack, uri) = showShaDialogForUri!!
        AlertDialog(
            onDismissRequest = { showShaDialogForUri = null },
            title = { Text("Import Local Pack (${pack.id})", fontSize = 14.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Optional: paste expected 64-char SHA-256 to enforce strict checksum validation before unpacking, or leave blank for offline test archives.",
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = optionalShaInput,
                        onValueChange = { optionalShaInput = it },
                        singleLine = true,
                        label = { Text("Optional SHA-256") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showShaDialogForUri = null
                        controller.importLocalPackArchive(
                            pack = pack,
                            uri = uri,
                            optionalSha256 = optionalShaInput.trim().ifEmpty { null }
                        )
                    }
                ) { Text("Import & Unpack") }
            },
            dismissButton = {
                TextButton(onClick = { showShaDialogForUri = null }) { Text("Cancel") }
            }
        )
    }

    if (showRunExeDialog) {
        val candidates = remember(showRunExeDialog) { controller.listCandidateExeFiles() }
        AlertDialog(
            onDismissRequest = { showRunExeDialog = false },
            title = { Text("Run Windows .exe (Wine + Box64)", fontSize = 14.sp) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Enter a chroot path (/workspace/... or /mnt/phone/...) or pick a detected .exe below:",
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = exePathInput,
                        onValueChange = { exePathInput = it },
                        singleLine = true,
                        label = { Text("Target .exe path") }
                    )
                    if (candidates.isNotEmpty()) {
                        Text("Detected .exe files", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        candidates.forEach { (label, chrootPath) ->
                            AeroOutlinedButton(
                                text = label,
                                onClick = { exePathInput = chrootPath }
                            )
                        }
                    } else {
                        Text(
                            text = "No .exe files found in Workspace or D:\\Download yet.",
                            fontSize = 10.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = exePathInput.trim()
                        showRunExeDialog = false
                        if (target.isNotEmpty()) {
                            controller.launchWineExe(target)
                        }
                    }
                ) { Text("Run .exe") }
            },
            dismissButton = {
                TextButton(onClick = { showRunExeDialog = false }) { Text("Cancel") }
            }
        )
    }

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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Apps & Runtime Environments",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Milestone 2 Phase 2A pack engine & backend slots (Remote Windows RDP deferred to v2)",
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
                    val prep = card.prepareResult
                    StatusPill(
                        text = when {
                            card.running -> "Running"
                            prep?.ready == true -> "Ready"
                            card.supported -> "Slot Ready"
                            else -> "Dormant / Advisory"
                        },
                        color = when {
                            card.running || prep?.ready == true -> palette.green
                            card.supported -> palette.accent
                            else -> palette.amber
                        }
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
                            fontFamily = AeroMonoFamily
                        )
                    }
                }

                if (card.lastLaunchMessage != null) {
                    Text(card.lastLaunchMessage, color = palette.amber, fontSize = 11.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AeroOutlinedButton(
                        text = "Refresh Env",
                        onClick = { controller.prepareBackend(card.backend.id) }
                    )
                    AeroButton(
                        text = when (card.backend.id) {
                            "linux-dev" -> "Launch VS Code"
                            "wine-desktop" -> "Launch Wine"
                            else -> "Launch Slot"
                        },
                        onClick = {
                            when (card.backend.id) {
                                "linux-dev" -> controller.openVsCodeWindow()
                                "wine-desktop" -> controller.launchBackend("wine-desktop")
                                else -> controller.launchBackend(card.backend.id)
                            }
                        }
                    )
                    if (card.backend.id == "wine-desktop") {
                        AeroOutlinedButton(
                            text = "Run .exe",
                            onClick = {
                                exePathInput = ""
                                showRunExeDialog = true
                            }
                        )
                    }
                    if (card.running && card.backend.id == "linux-dev") {
                        AeroOutlinedButton(
                            text = "Open Window",
                            onClick = { controller.openVsCodeWindow() }
                        )
                    }
                    if (card.running && card.backend.id == "wine-desktop") {
                        AeroOutlinedButton(
                            text = "Diagnostics",
                            onClick = {
                                controller.openWindow(
                                    WindowKind.SETTINGS,
                                    settingsCategory = com.alwayspossible.aerodesk.state.SettingsCategory.DIAGNOSTICS
                                )
                            }
                        )
                    }
                    if (card.running) {
                        AeroOutlinedButton(
                            text = if (card.backend.id == "wine-desktop") "Stop Wine" else "Stop Server",
                            textColor = palette.red,
                            onClick = { controller.stopBackend(card.backend.id) }
                        )
                    }
                }
            }
        }

        // Live Backend Log Panel
        if (state.backendLogs.isNotEmpty()) {
            GlassCard {
                Text("Live Backend Log", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 140.dp)
                        .background(Color(0xFF0C0C0E), RoundedCornerShape(4.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    state.backendLogs.forEach { line ->
                        Text(
                            text = line,
                            color = Color(0xFFE2E8F0),
                            fontSize = 10.sp,
                            fontFamily = AeroMonoFamily
                        )
                    }
                }
            }
        }

        Text(
            text = "Runtime Pack Manager (packs.json)",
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
                    val packState = state.packStates[pack.id] ?: PackInstallState.NOT_INSTALLED
                    val progress = state.packProgress[pack.id]
                    val statusMsg = state.packStatusMessages[pack.id]
                    val installedVer = state.packInstalledVersions[pack.id]
                    val updateAvailable = packState == PackInstallState.INSTALLED &&
                        pack.version.isNotBlank() &&
                        !controller.packManager.isPlaceholderHash(pack.sha256) &&
                        (installedVer.isNullOrBlank() || installedVer != pack.version)
                    val isPlaceholder = controller.packManager.isPlaceholderHash(pack.sha256) ||
                        controller.packManager.isPlaceholderUrl(pack.url)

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
                        StatusPill(
                            text = when (packState) {
                                PackInstallState.INSTALLED -> "Installed"
                                PackInstallState.DOWNLOADED -> "Downloaded"
                                PackInstallState.NOT_INSTALLED -> "${pack.approxSizeMb} MiB"
                            },
                            color = when (packState) {
                                PackInstallState.INSTALLED -> palette.green
                                PackInstallState.DOWNLOADED -> palette.accent
                                PackInstallState.NOT_INSTALLED -> palette.textSecondary
                            }
                        )
                    }

                    if (isPlaceholder) {
                        StatusPill(
                            text = "Placeholder URL — upload M2 release archive or import local pack",
                            color = palette.amber
                        )
                    }

                    KeyValueRow("Pack ID", pack.id, monospaceValue = true)
                    if (pack.version.isNotBlank()) {
                        KeyValueRow("Version", pack.version, monospaceValue = true)
                    }
                    KeyValueRow("Min RAM", StorageFormatter.formatMb(pack.minRamMb))
                    if (pack.minFreeSpaceMb > 0L) {
                        KeyValueRow("Min Free Space", StorageFormatter.formatMb(pack.minFreeSpaceMb))
                    }
                    KeyValueRow("SHA-256", pack.sha256, monospaceValue = true, valueColor = if (isPlaceholder) palette.amber else palette.textPrimary)
                    KeyValueRow("Licenses", pack.licenses.joinToString(", "))

                    if (progress != null) {
                        val ratio = (progress.progressPercent / 100f).coerceIn(0f, 1f)
                        val stageLabel = when {
                            progress.detailText.isNotBlank() -> progress.detailText
                            progress.totalBytes > 0L -> {
                                "${progress.phase}: ${StorageFormatter.formatBytes(progress.bytesRead)} / ${StorageFormatter.formatBytes(progress.totalBytes)} · ${progress.progressPercent}%" +
                                    if (progress.bytesPerSec > 0L) " · ${StorageFormatter.formatBytes(progress.bytesPerSec)}/s" else ""
                            }
                            else -> "${progress.phase}: ${StorageFormatter.formatBytes(progress.bytesRead)}"
                        }
                        Text(
                            text = stageLabel,
                            color = palette.accent,
                            fontSize = 10.sp
                        )
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(2.dp)),
                            color = palette.accent,
                            trackColor = palette.border
                        )
                    }

                    if (statusMsg != null && !(packState == PackInstallState.INSTALLED && statusMsg.contains("cancelled", ignoreCase = true))) {
                        Text(statusMsg, color = palette.textSecondary, fontSize = 11.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AeroOutlinedButton(
                            text = "Import Local Pack",
                            onClick = {
                                pendingImportPack = pack
                                archivePicker.launch(arrayOf("application/*", "*/*"))
                            }
                        )
                        val queuePos = state.queuedPackIds.indexOf(pack.id)
                        when {
                            progress != null -> AeroOutlinedButton(
                                text = "Cancel",
                                textColor = palette.amber,
                                onClick = { controller.cancelPackDownload(pack.id) }
                            )
                            queuePos >= 0 -> AeroOutlinedButton(
                                text = "Queued (#${queuePos + 1})",
                                textColor = palette.amber,
                                onClick = { controller.cancelPackDownload(pack.id) }
                            )
                            updateAvailable -> AeroButton(
                                text = "Update (${pack.version})",
                                onClick = { controller.updatePack(pack) }
                            )
                            packState == PackInstallState.INSTALLED -> AeroOutlinedButton(
                                text = "Repair",
                                onClick = { controller.repairPack(pack) }
                            )
                            else -> AeroButton(
                                text = "Install",
                                onClick = { controller.downloadAndVerifyPack(pack) }
                            )
                        }
                        if (packState != PackInstallState.NOT_INSTALLED) {
                            AeroOutlinedButton(
                                text = "Delete Pack",
                                textColor = palette.red,
                                onClick = { controller.deletePack(pack.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}
