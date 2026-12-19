// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.core.profiler

enum class GpuFamily {
    ADRENO,
    MALI_IMMORTALIS,
    XCLIPSE,
    OTHER
}

enum class PrivilegeMode {
    ROOT_SU,
    SHIZUKU,
    STANDARD
}

enum class RecommendedBackend {
    AVF_VM,
    LINUX_LIGHT,
    WINE_CHROOT,
    WINE_PROOT
}

data class DeviceProfile(
    val deviceModel: String,
    val manufacturer: String,
    val androidSdkInt: Int,
    val androidRelease: String,
    val supportedAbis: List<String>,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val freeInternalStorageMb: Long,
    val totalInternalStorageMb: Long,
    val gpuRenderer: String,
    val gpuVendor: String,
    val gpuFamily: GpuFamily,
    val hasDevKvm: Boolean,
    val hasAvfSystemFeature: Boolean,
    val suBinaryPresent: Boolean,
    val suBinaryPath: String?,
    val rootMechanismHint: String?,
    val rootGrantVerified: Boolean,
    val shizukuInstalled: Boolean,
    val shizukuAvailable: Boolean,
    val forcedUnrootedTestMode: Boolean,
    val privilegeMode: PrivilegeMode,
    val recommendedBackend: RecommendedBackend,
    val ramCapMb: Long,
    val ramCapPercent: Int,
    val driverPackId: String,
    val needsPhantomProcessNotice: Boolean,
    val profiledAtEpochMs: Long
)
