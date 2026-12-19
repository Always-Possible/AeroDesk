// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.privilege

enum class PrivilegeKind {
    ROOT_SU,
    SHIZUKU,
    STANDARD
}

data class PrivilegeStatus(
    val kind: PrivilegeKind,
    val available: Boolean,
    val granted: Boolean,
    val detail: String
)

data class CommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean = false
)

interface PrivilegeProvider {
    val kind: PrivilegeKind
    suspend fun checkStatus(): PrivilegeStatus
    suspend fun exec(command: String, timeoutMs: Long = 5_000L): CommandResult
}
