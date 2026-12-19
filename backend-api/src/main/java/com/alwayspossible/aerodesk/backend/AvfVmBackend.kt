// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import com.alwayspossible.aerodesk.core.profiler.DeviceProfile

/**
 * Dormant stub for Android Virtualization Framework (AVF) Linux VM backend.
 * Remains dormant unless /dev/kvm, AVF system feature, and Android 16+ (API >= 36) are present.
 */
class AvfVmBackend : RuntimeBackend {

    override val id: String = "avf-vm"
    override val displayName: String = "AVF Linux VM (Android 16+)"
    override val description: String =
        "Dormant VirtualMachineManager slot activated only on devices with /dev/kvm, AVF feature, and SDK >= 36."

    override fun supports(profile: DeviceProfile): Boolean {
        return profile.hasDevKvm &&
            profile.hasAvfSystemFeature &&
            profile.androidSdkInt >= ANDROID_16_API_LEVEL
    }

    override suspend fun prepare(profile: DeviceProfile): BackendPrepareResult {
        if (!supports(profile)) {
            val missing = buildList {
                if (!profile.hasDevKvm) add("/dev/kvm missing")
                if (!profile.hasAvfSystemFeature) add("AVF system feature missing")
                if (profile.androidSdkInt < ANDROID_16_API_LEVEL) {
                    add("SDK ${profile.androidSdkInt} < 36")
                }
            }.joinToString(", ")

            return BackendPrepareResult(
                ready = false,
                statusLabel = "Dormant",
                summary = "AVF VM backend is dormant on this device ($missing).",
                envPreview = mapOf(
                    "AERODESK_AVF_SUPPORTED" to "false",
                    "AERODESK_AVF_REASON" to missing
                )
            )
        }

        return BackendPrepareResult(
            ready = false,
            statusLabel = "Eligible (M2 VM Image Pending)",
            summary = "Device meets AVF hardware & SDK >= 36 prerequisites. VM kernel/rootfs image arrives in Milestone 2.",
            envPreview = mapOf(
                "AERODESK_AVF_SUPPORTED" to "true",
                "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
                "AERODESK_VM_MODE" to "unprotected-linux-guest"
            )
        )
    }

    override suspend fun launch(
        profile: DeviceProfile,
        command: String?,
        onOutput: (String) -> Unit
    ): BackendLaunchResult {
        val msg = if (supports(profile)) {
            "AVF VM guest images are scheduled for Milestone 2."
        } else {
            "AVF VM backend is dormant because this device does not meet AVF prerequisites."
        }
        onOutput("[avf-vm] $msg")
        return BackendLaunchResult(launched = false, message = msg)
    }

    override suspend fun stop(): Boolean = true

    companion object {
        private const val ANDROID_16_API_LEVEL = 36
    }
}
