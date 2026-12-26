// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alwayspossible.aerodesk.BuildConfig
import com.alwayspossible.aerodesk.manifests.PackInstallState
import com.alwayspossible.aerodesk.manifests.PackStage
import com.alwayspossible.aerodesk.manifests.RuntimePack
import com.alwayspossible.aerodesk.privilege.PrivilegeKind
import com.alwayspossible.aerodesk.state.AeroDeskController
import com.alwayspossible.aerodesk.state.AeroDeskUiState
import com.alwayspossible.aerodesk.ui.components.AeroButton
import com.alwayspossible.aerodesk.ui.components.AeroOutlinedButton
import com.alwayspossible.aerodesk.ui.components.GlassCard
import com.alwayspossible.aerodesk.ui.components.KeyValueRow
import com.alwayspossible.aerodesk.ui.components.StatusPill
import com.alwayspossible.aerodesk.ui.components.Win11Switch
import com.alwayspossible.aerodesk.ui.theme.AeroMonoFamily
import com.alwayspossible.aerodesk.ui.theme.AeroSansFamily
import com.alwayspossible.aerodesk.ui.theme.LocalAeroPalette
import com.alwayspossible.aerodesk.update.PackUpdateEntry
import com.alwayspossible.aerodesk.workspace.StorageFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UpdateCenterScreen(
    state: AeroDeskUiState,
    controller: AeroDeskController
) {
    val palette = LocalAeroPalette.current
    val upd = state.updateState
    val p = state.personalization
    val isRoot = state.privilegeSnapshot?.activeProvider?.kind == PrivilegeKind.ROOT_SU
    var pendingDeletePack by remember { mutableStateOf<RuntimePack?>(null) }

    pendingDeletePack?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeletePack = null },
            title = { Text("Delete ${target.name}?", fontFamily = AeroSansFamily) },
            text = {
                Text(
                    "This stops any running session using ${target.id}, unmounts active binds, and deletes its rootfs files from internal storage.",
                    fontFamily = AeroSansFamily,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeletePack = null
                        controller.deletePack(target.id)
                    }
                ) { Text("Delete", color = palette.red, fontFamily = AeroSansFamily) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePack = null }) {
                    Text("Cancel", fontFamily = AeroSansFamily)
                }
            }
        )
    }

    val lastCheckedText = if (upd.lastCheckedMs > 0L) {
        val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
        "Last checked: ${fmt.format(Date(upd.lastCheckedMs))}"
    } else {
        "Last checked: Never"
    }

    val (statusIcon, statusTint, headlineText) = when {
        upd.checking -> Triple(Icons.Rounded.Sync, palette.accent, "Checking for updates...")
        upd.hasAnyUpdate -> Triple(Icons.Rounded.SystemUpdateAlt, palette.accent, "Updates available")
        upd.error != null -> Triple(Icons.Rounded.ErrorOutline, palette.amber, "Update check incomplete")
        else -> Triple(Icons.Rounded.CheckCircle, palette.green, "You're up to date")
    }

    // Header Row (Windows 11 Update Center style)
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = statusTint,
                modifier = Modifier.size(34.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = headlineText,
                    color = palette.textPrimary,
                    fontFamily = AeroSansFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "AeroDesk v${BuildConfig.VERSION_NAME} (${BuildConfig.RELEASE_CHANNEL}) · $lastCheckedText",
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp
                )
            }
            AeroButton(
                text = if (upd.checking) "Checking..." else "Check for updates",
                enabled = !upd.checking,
                onClick = { controller.checkForUpdates(manual = true) }
            )
        }
        if (upd.error != null) {
            Text(
                text = upd.error,
                color = palette.amber,
                fontFamily = AeroSansFamily,
                fontSize = 11.sp
            )
        }
    }

    // 1. AeroDesk App (APK) Update Card
    GlassCard {
        val appUpd = upd.appUpdate
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AeroDesk App (APK)",
                    color = palette.textPrimary,
                    fontFamily = AeroSansFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (isRoot) "Install mode: Root Silent Install + Auto-Relaunch" else "Install mode: Android Package Installer",
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 10.sp
                )
            }
            StatusPill(
                text = when {
                    appUpd == null -> "v${BuildConfig.VERSION_NAME}"
                    appUpd.updateAvailable -> "${appUpd.tag} available"
                    else -> "Up to date"
                },
                color = if (appUpd?.updateAvailable == true) palette.accent else palette.green
            )
        }

        if (appUpd != null) {
            KeyValueRow("Installed Version", "v${BuildConfig.VERSION_NAME}", monospaceValue = true)
            KeyValueRow("Latest Release", "${appUpd.tag} (${if (appUpd.isPrerelease) "Pre-release" else "Stable"})", monospaceValue = true)
            if (appUpd.apkSizeBytes > 0L) {
                KeyValueRow("Download Size", StorageFormatter.formatBytes(appUpd.apkSizeBytes))
            }
            if (appUpd.updateAvailable) {
                Text(
                    text = appUpd.releaseNotes,
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 11.sp
                )
            }
        } else {
            Text(
                text = if (upd.checking) "Querying Always-Possible/AeroDesk releases..." else "Tap 'Check for updates' to check GitHub Releases for newer builds.",
                color = palette.textSecondary,
                fontFamily = AeroSansFamily,
                fontSize = 11.sp
            )
        }

        val apkProg = upd.apkDownloadProgress
        if (apkProg != null) {
            val ratio = (apkProg.progressPercent / 100f).coerceIn(0f, 1f)
            val label = apkProg.detailText.ifBlank {
                val totalText = if (apkProg.totalBytes > 0L) " / ${StorageFormatter.formatBytes(apkProg.totalBytes)}" else ""
                "${apkProg.phase}: ${StorageFormatter.formatBytes(apkProg.bytesRead)}$totalText (${apkProg.progressPercent}%)" +
                    if (apkProg.bytesPerSec > 0L) " · ${StorageFormatter.formatBytes(apkProg.bytesPerSec)}/s" else ""
            }
            Text(
                text = label,
                color = palette.accent,
                fontFamily = AeroSansFamily,
                fontSize = 10.sp
            )
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = palette.accent,
                trackColor = palette.border
            )
        }

        if (upd.installStatus != null) {
            Text(
                text = upd.installStatus,
                color = if (upd.unknownSourcesNeeded) palette.amber else palette.textSecondary,
                fontFamily = AeroSansFamily,
                fontSize = 11.sp
            )
        }

        if (upd.downloadedApkSha256 != null) {
            Text(
                text = "SHA-256 verified: ${upd.downloadedApkSha256.take(16)}...",
                color = palette.green,
                fontFamily = AeroMonoFamily,
                fontSize = 10.sp
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (apkProg != null) {
                AeroOutlinedButton(
                    text = "Cancel Download",
                    textColor = palette.amber,
                    onClick = { controller.cancelAppUpdateDownload() }
                )
            } else if (upd.downloadedApkPath != null) {
                AeroButton(
                    text = "Install Verified APK",
                    onClick = { controller.installDownloadedAppUpdate() }
                )
            } else if (appUpd?.updateAvailable == true) {
                AeroButton(
                    text = "Download & Install",
                    onClick = { controller.downloadAndInstallAppUpdate(appUpd) }
                )
            }
        }
    }

    // 2. Runtime Packs Update Card
    GlassCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Inventory2, null, tint = palette.accent, modifier = Modifier.size(16.dp))
            Text(
                text = "Runtime Packs",
                color = palette.textPrimary,
                fontFamily = AeroSansFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        val packRows = if (upd.packUpdates.isNotEmpty()) {
            upd.packUpdates
        } else {
            state.packManifest?.packs.orEmpty().map { pk ->
                val instVer = state.packInstalledVersions[pk.id]
                val inst = (state.packStates[pk.id] ?: PackInstallState.NOT_INSTALLED) == PackInstallState.INSTALLED
                val placeholder = controller.packManager.isPlaceholderHash(pk.sha256) ||
                    controller.packManager.isPlaceholderUrl(pk.url)
                PackUpdateEntry(
                    pack = pk,
                    installedVersion = instVer,
                    latestVersion = pk.version.ifBlank { if (placeholder) "Planned" else "Latest" },
                    installed = inst,
                    updateAvailable = inst && !placeholder && pk.version.isNotBlank() && (instVer.isNullOrBlank() || instVer != pk.version),
                    isPlaceholder = placeholder
                )
            }
        }

        packRows.filter { it.pack.id in setOf("pack-linux-dev-arm64", "pack-adreno-turnip-arm64") || it.installed }
            .forEach { entry ->
                val pk = entry.pack
                val liveInstalled = (state.packStates[pk.id] ?: PackInstallState.NOT_INSTALLED) == PackInstallState.INSTALLED
                val liveInstVer = state.packInstalledVersions[pk.id] ?: entry.installedVersion
                val liveUpdateAvail = liveInstalled && !entry.isPlaceholder && pk.version.isNotBlank() &&
                    (liveInstVer.isNullOrBlank() || liveInstVer != pk.version)
                val progress = state.packProgress[pk.id]
                val queuePos = state.queuedPackIds.indexOf(pk.id)
                val statusMsg = state.packStatusMessages[pk.id]

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = pk.name,
                                    color = palette.textPrimary,
                                    fontFamily = AeroSansFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (liveInstalled && progress == null && queuePos < 0) {
                                    StatusPill(
                                        text = if (liveUpdateAvail) "Update Ready" else "Installed",
                                        color = if (liveUpdateAvail) palette.accent else palette.green
                                    )
                                }
                            }
                            Text(
                                text = "Installed: ${liveInstVer ?: if (liveInstalled) "legacy" else "Not installed"}  ·  Latest: ${entry.latestVersion}" +
                                    if (pk.approxSizeMb > 0L) "  ·  ${pk.approxSizeMb} MiB" else "",
                                color = palette.textSecondary,
                                fontFamily = AeroSansFamily,
                                fontSize = 10.sp
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when {
                                progress != null -> AeroOutlinedButton(
                                    text = "Cancel",
                                    textColor = palette.amber,
                                    onClick = { controller.cancelPackDownload(pk.id) }
                                )
                                queuePos >= 0 -> AeroOutlinedButton(
                                    text = "Cancel (#${queuePos + 1})",
                                    textColor = palette.amber,
                                    onClick = { controller.cancelPackDownload(pk.id) }
                                )
                                entry.isPlaceholder -> StatusPill(text = "Planned", color = palette.textSecondary)
                                liveUpdateAvail -> {
                                    AeroButton(
                                        text = "Update (${entry.latestVersion})",
                                        onClick = { controller.updatePack(pk) }
                                    )
                                    AeroOutlinedButton(
                                        text = "Delete",
                                        textColor = palette.red,
                                        onClick = { pendingDeletePack = pk }
                                    )
                                }
                                liveInstalled -> {
                                    AeroOutlinedButton(
                                        text = "Repair",
                                        onClick = { controller.repairPack(pk) }
                                    )
                                    AeroOutlinedButton(
                                        text = "Delete",
                                        textColor = palette.red,
                                        onClick = { pendingDeletePack = pk }
                                    )
                                }
                                else -> AeroButton(
                                    text = "Install",
                                    onClick = { controller.downloadAndVerifyPack(pk) }
                                )
                            }
                        }
                    }

                    if (progress != null) {
                        val ratio = (progress.progressPercent / 100f).coerceIn(0f, 1f)
                        val stageLabel = when {
                            progress.detailText.isNotBlank() -> progress.detailText
                            progress.stage == PackStage.DOWNLOADING -> {
                                val totalText = if (progress.totalBytes > 0L) " / ${StorageFormatter.formatBytes(progress.totalBytes)}" else ""
                                "Downloading: ${StorageFormatter.formatBytes(progress.bytesRead)}$totalText · ${progress.progressPercent}%" +
                                    if (progress.bytesPerSec > 0L) " · ${StorageFormatter.formatBytes(progress.bytesPerSec)}/s" else ""
                            }
                            else -> "${progress.phase}: ${progress.progressPercent}%"
                        }
                        Text(
                            text = stageLabel,
                            color = palette.accent,
                            fontFamily = AeroSansFamily,
                            fontSize = 10.sp
                        )
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = when (progress.stage) {
                                PackStage.EXTRACTING -> palette.green
                                PackStage.VERIFYING -> palette.amber
                                else -> palette.accent
                            },
                            trackColor = palette.border
                        )
                    } else if (queuePos >= 0) {
                        Text(
                            text = "Queued (#${queuePos + 1}) — waiting for active download...",
                            color = palette.amber,
                            fontFamily = AeroSansFamily,
                            fontSize = 10.sp
                        )
                    } else if (statusMsg != null && !liveInstalled) {
                        Text(
                            text = statusMsg,
                            color = palette.textSecondary,
                            fontFamily = AeroSansFamily,
                            fontSize = 10.sp
                        )
                    }
                }
            }
    }

    // 3. Channel & Options Controls
    GlassCard {
        Text(
            text = "More options",
            color = palette.textPrimary,
            fontFamily = AeroSansFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Get updates as soon as they're available",
                    color = palette.textPrimary,
                    fontFamily = AeroSansFamily,
                    fontSize = 12.sp
                )
                Text(
                    text = "Off: stable releases only · On: includes alpha, beta, and rc pre-releases",
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 10.sp
                )
            }
            Win11Switch(
                checked = p.includePrereleases,
                onCheckedChange = { enabled ->
                    controller.updatePersonalization { it.copy(includePrereleases = enabled) }
                }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-check on startup",
                    color = palette.textPrimary,
                    fontFamily = AeroSansFamily,
                    fontSize = 12.sp
                )
                Text(
                    text = "Runs a non-blocking background check using ETag caching after desktop launch",
                    color = palette.textSecondary,
                    fontFamily = AeroSansFamily,
                    fontSize = 10.sp
                )
            }
            Win11Switch(
                checked = p.autoCheckUpdates,
                onCheckedChange = { enabled ->
                    controller.updatePersonalization { it.copy(autoCheckUpdates = enabled) }
                }
            )
        }
    }
}
