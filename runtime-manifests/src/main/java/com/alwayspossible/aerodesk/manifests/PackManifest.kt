// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.manifests

import java.io.File

data class PackManifest(
    val schema: String,
    val packs: List<RuntimePack>
)

data class RuntimePack(
    val id: String,
    val name: String,
    val url: String,
    val sha256: String,
    val minRamMb: Long,
    val approxSizeMb: Long,
    val licenses: List<String>,
    val version: String = "",
    val sizeBytes: Long = 0L,
    val minFreeSpaceMb: Long = 0L
)

data class PackVerificationResult(
    val verified: Boolean,
    val actualSha256: String?,
    val reason: String
)

enum class PackInstallState {
    NOT_INSTALLED,
    DOWNLOADED,
    INSTALLED
}

enum class PackStage {
    IDLE,
    QUEUED,
    DOWNLOADING,
    VERIFYING,
    EXTRACTING,
    INSTALLED,
    FAILED
}

data class PackProgress(
    val bytesRead: Long,
    val totalBytes: Long,
    val bytesPerSec: Long,
    val phase: String,
    val stage: PackStage = PackStage.IDLE,
    val progressPercent: Int = 0,
    val entryCount: Int = 0,
    val detailText: String = ""
)

data class PackDownloadResult(
    val success: Boolean,
    val archiveFile: File?,
    val message: String
)

data class PackInstallResult(
    val success: Boolean,
    val installDir: File?,
    val computedSha256: String?,
    val message: String
)
