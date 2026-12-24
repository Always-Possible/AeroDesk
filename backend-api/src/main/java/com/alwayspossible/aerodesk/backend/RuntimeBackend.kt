// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import com.alwayspossible.aerodesk.core.profiler.DeviceProfile

data class BackendPrepareResult(
    val ready: Boolean,
    val statusLabel: String,
    val summary: String,
    val envPreview: Map<String, String> = emptyMap()
)

data class BackendLaunchResult(
    val launched: Boolean,
    val message: String,
    val sessionId: String? = null,
    val serviceUrl: String? = null
)

interface RuntimeBackend {
    val id: String
    val displayName: String
    val description: String

    fun supports(profile: DeviceProfile): Boolean
    fun isRunning(): Boolean = false
    suspend fun prepare(profile: DeviceProfile): BackendPrepareResult
    suspend fun launch(
        profile: DeviceProfile,
        command: String? = null,
        onOutput: (String) -> Unit = {}
    ): BackendLaunchResult
    suspend fun stop(): Boolean
}
