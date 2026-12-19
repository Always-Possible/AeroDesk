// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import android.content.Context
import com.alwayspossible.aerodesk.core.profiler.DeviceProfile
import com.alwayspossible.aerodesk.core.profiler.GpuFamily
import com.alwayspossible.aerodesk.core.profiler.PrivilegeMode
import com.alwayspossible.aerodesk.manifests.PackManager
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Wine/Box64/FEX desktop runtime backend.
 * Previews chroot vs PRoot isolation and Turnip vs Vortek+bcn_layer Vulkan driver routing,
 * and checks PackManager for verified/imported runtime packs.
 */
class WineBackend(private val context: Context) : RuntimeBackend {

    override val id: String = "wine-desktop"
    override val displayName: String = "Wine Desktop (chroot / PRoot)"
    override val description: String =
        "Windows compatibility desktop slot routed via chroot (root) or PRoot (Shizuku/Standard) with GPU-specific Vulkan packs."

    private val packManager = PackManager()
    private val running = AtomicBoolean(false)

    override fun supports(profile: DeviceProfile): Boolean {
        return profile.totalRamMb >= MIN_WINE_RAM_MB
    }

    override fun isRunning(): Boolean = running.get()

    override suspend fun prepare(profile: DeviceProfile): BackendPrepareResult {
        val containerMode = if (profile.privilegeMode == PrivilegeMode.ROOT_SU) {
            "chroot"
        } else {
            "proot"
        }

        val vulkanIcdPreview = when (profile.gpuFamily) {
            GpuFamily.ADRENO -> "/opt/aerodesk/packs/turnip/freedreno_icd.aarch64.json"
            GpuFamily.MALI_IMMORTALIS -> "/opt/aerodesk/packs/vortek/vortek_bcn_icd.aarch64.json"
            GpuFamily.XCLIPSE, GpuFamily.OTHER -> "/opt/aerodesk/packs/vortek/vortek_icd.aarch64.json"
        }

        val gpuLayerPreview = when (profile.gpuFamily) {
            GpuFamily.ADRENO -> "Turnip (Mesa Freedreno)"
            GpuFamily.MALI_IMMORTALIS -> "Vortek + bcn_layer (Mali/Immortalis)"
            GpuFamily.XCLIPSE, GpuFamily.OTHER -> "Generic Vortek fallback"
        }

        val installedPackDir = packManager.getInstalledPackDir(context, profile.driverPackId)
        val wineEntry = installedPackDir?.let { File(it, "bin/wine64").takeIf { f -> f.exists() } }

        val env = linkedMapOf(
            "AERODESK_BACKEND" to id,
            "AERODESK_ISOLATION" to containerMode,
            "AERODESK_DRIVER_PACK" to profile.driverPackId,
            "AERODESK_GPU_STACK" to gpuLayerPreview,
            "VK_ICD_FILENAMES" to vulkanIcdPreview,
            "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
            "AERODESK_PACK_DIR" to (installedPackDir?.absolutePath ?: "(not installed)"),
            "WINEARCH" to "win64",
            "WINEPREFIX" to File(context.filesDir, "wineprefix").absolutePath
        )

        val ready = supports(profile) && installedPackDir != null
        val statusLabel = when {
            !supports(profile) -> "Low-RAM Advisory"
            installedPackDir != null && wineEntry != null -> "Ready ($containerMode)"
            installedPackDir != null -> "Pack Imported (Awaiting Wine Binary)"
            else -> "Pack Not Imported"
        }

        val summary = when {
            !supports(profile) ->
                "Device RAM (${profile.totalRamMb} MB) is below ${MIN_WINE_RAM_MB} MB; Linux Dev workspace is recommended."
            installedPackDir != null ->
                "Pack ${profile.driverPackId} installed at ${installedPackDir.absolutePath} ($containerMode, $gpuLayerPreview)."
            else ->
                "Slot configured ($containerMode, $gpuLayerPreview, cap ${profile.ramCapMb} MB). Import or download ${profile.driverPackId} in Apps & Runtimes."
        }

        return BackendPrepareResult(
            ready = ready,
            statusLabel = statusLabel,
            summary = summary,
            envPreview = env
        )
    }

    override suspend fun launch(
        profile: DeviceProfile,
        command: String?,
        onOutput: (String) -> Unit
    ): BackendLaunchResult {
        val installedPackDir = packManager.getInstalledPackDir(context, profile.driverPackId)
        if (installedPackDir == null) {
            val msg = "Wine pack '${profile.driverPackId}' is not installed. Import a .tar.gz/.zip pack in Apps & Runtimes."
            onOutput("[wine-desktop] $msg")
            return BackendLaunchResult(launched = false, message = msg)
        }

        val wine64 = File(installedPackDir, "bin/wine64")
        if (!wine64.exists()) {
            val msg = "Pack '${profile.driverPackId}' is verified/extracted at ${installedPackDir.absolutePath}, awaiting full Wine64 binary payload (Milestone 2)."
            onOutput("[wine-desktop] $msg")
            return BackendLaunchResult(launched = false, message = msg)
        }

        onOutput("[wine-desktop] Wine64 entry detected at ${wine64.absolutePath}; display compositor integration arrives in Phase 2B.")
        return BackendLaunchResult(
            launched = false,
            message = "Wine64 binary verified; X11/Wayland surface bridge arrives in Phase 2B."
        )
    }

    override suspend fun stop(): Boolean {
        running.set(false)
        return true
    }

    companion object {
        private const val MIN_WINE_RAM_MB = 6500L
    }
}
