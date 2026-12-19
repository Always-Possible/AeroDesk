// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.manifests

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
    val licenses: List<String>
)

data class PackVerificationResult(
    val verified: Boolean,
    val actualSha256: String?,
    val reason: String
)
