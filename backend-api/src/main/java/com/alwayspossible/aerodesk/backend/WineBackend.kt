// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import com.alwayspossible.aerodesk.core.profiler.DeviceProfile
import com.alwayspossible.aerodesk.core.profiler.GpuFamily
import com.alwayspossible.aerodesk.core.profiler.PrivilegeMode

/**
 * Milestone 1 stub for Wine/Box64/FEX desktop runtime.
 * Previews chroot vs PRoot isolation and Turnip vs Vortek+bcn_layer Vulkan driver routing.
 */
class WineBackend : RuntimeBackend {

    override val id: String = "wine-desktop"
    override val displayName: String = "Wine Desktop (chroot / PRoot)"
    override val description: String =
        "Windows compatibility desktop slot routed via chroot (root) or PRoot (Shizuku/Standard) with GPU-specific Vulkan packs."

    override fun supports(profile: DeviceProfile): Boolean {
        return profile.totalRamMb >= MIN_WINE_RAM_MB
    }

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

        val env = linkedMapOf(
            "AERODESK_BACKEND" to id,
            "AERODESK_ISOLATION" to containerMode,
            "AERODESK_DRIVER_PACK" to profile.driverPackId,
            "AERODESK_GPU_STACK" to gpuLayerPreview,
            "VK_ICD_FILENAMES" to vulkanIcdPreview,
            "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
            "WINEARCH" to "win64",
            "WINEPREFIX" to "/data/user/0/com.alwayspossible.aerodesk/files/wineprefix"
        )

        val ramWarning = if (!supports(profile)) {
            "Device RAM (${profile.totalRamMb} MB) is below ${MIN_WINE_RAM_MB} MB; Linux Light Dev workspace is recommended instead."
        } else {
            "Milestone 1 stub ready: isolation=$containerMode, gpu=$gpuLayerPreview, cap=${profile.ramCapMb} MB. Runtime binaries arrive in Milestone 2."
        }

        return BackendPrepareResult(
            ready = false,
            statusLabel = if (supports(profile)) "Stub Prepared (M2 Pack Required)" else "Low-RAM Advisory",
            summary = ramWarning,
            envPreview = env
        )
    }

    override suspend fun launch(profile: DeviceProfile, command: String?): BackendLaunchResult {
        return BackendLaunchResult(
            launched = false,
            message = "Wine runtime packs are scheduled for Milestone 2 (not bundled in Milestone 1)."
        )
    }

    override suspend fun stop(): Boolean = true

    companion object {
        private const val MIN_WINE_RAM_MB = 6500L
    }
}
