// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import com.alwayspossible.aerodesk.core.profiler.DeviceProfile
import com.alwayspossible.aerodesk.core.profiler.PrivilegeMode

/**
 * Milestone 1 stub for lightweight ARM64 Linux development workspace (code-server + CLI toolchains).
 */
class LinuxDevBackend : RuntimeBackend {

    override val id: String = "linux-dev"
    override val displayName: String = "Linux Dev Workspace (ARM64)"
    override val description: String =
        "Native ARM64 code-server, Git, Python, Node/pnpm, and C/C++ toolchain slot. Primary backend under 6.5 GB RAM."

    override fun supports(profile: DeviceProfile): Boolean = true

    override suspend fun prepare(profile: DeviceProfile): BackendPrepareResult {
        val isolation = if (profile.privilegeMode == PrivilegeMode.ROOT_SU) "chroot" else "proot"
        val env = linkedMapOf(
            "AERODESK_BACKEND" to id,
            "AERODESK_ISOLATION" to isolation,
            "AERODESK_ARCH" to "aarch64",
            "AERODESK_CODE_SERVER_BIND" to "127.0.0.1:8443",
            "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
            "AERODESK_TOOLCHAIN_SLOT" to "code-server + clang/llvm + python3 + nodejs"
        )

        return BackendPrepareResult(
            ready = false,
            statusLabel = "Stub Prepared (M2 Rootfs Required)",
            summary = "Milestone 1 ARM64 dev slot configured ($isolation, ${profile.ramCapMb} MB soft cap). Rootfs pack downloads arrive in Milestone 2.",
            envPreview = env
        )
    }

    override suspend fun launch(profile: DeviceProfile, command: String?): BackendLaunchResult {
        return BackendLaunchResult(
            launched = false,
            message = "ARM64 code-server/toolchain rootfs pack is scheduled for Milestone 2."
        )
    }

    override suspend fun stop(): Boolean = true
}
