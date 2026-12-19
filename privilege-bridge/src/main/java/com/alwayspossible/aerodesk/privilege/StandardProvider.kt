// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.privilege

/**
 * Unprivileged app-sandbox command provider. Always available as safe baseline fallback.
 */
class StandardProvider : PrivilegeProvider {

    override val kind: PrivilegeKind = PrivilegeKind.STANDARD

    override suspend fun checkStatus(): PrivilegeStatus {
        return PrivilegeStatus(
            kind = kind,
            available = true,
            granted = true,
            detail = "Standard app sandbox (no elevated privileges)"
        )
    }

    override suspend fun exec(command: String, timeoutMs: Long): CommandResult {
        if (command.isBlank()) {
            return CommandResult(exitCode = -1, stdout = "", stderr = "Empty command")
        }
        return ProcessRunner.run(listOf("/system/bin/sh", "-c", command), timeoutMs)
    }
}
