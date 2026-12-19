// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.privilege

/**
 * Verifies and executes commands through `su` with bounded timeouts.
 * Never throws if `su` is absent or permission is denied.
 */
class RootProvider : PrivilegeProvider {

    override val kind: PrivilegeKind = PrivilegeKind.ROOT_SU

    override suspend fun checkStatus(): PrivilegeStatus {
        val result = exec("id", timeoutMs = 3_000L)
        if (result.timedOut) {
            return PrivilegeStatus(
                kind = kind,
                available = true,
                granted = false,
                detail = "Root check timed out (su prompt ignored or blocked)"
            )
        }

        val granted = result.exitCode == 0 && result.stdout.contains("uid=0")
        val detail = when {
            granted -> "Root verified (${result.stdout.lineSequence().firstOrNull().orEmpty()})"
            result.stderr.contains("No such file", ignoreCase = true) ||
                result.stderr.contains("error=2", ignoreCase = true) ->
                "su binary not executable or absent"
            result.stderr.isNotBlank() ->
                "Root denied or unavailable: ${result.stderr.lineSequence().firstOrNull().orEmpty()}"
            else ->
                "Root not granted (exit ${result.exitCode})"
        }

        return PrivilegeStatus(
            kind = kind,
            available = result.exitCode == 0 || !result.stderr.contains("error=2"),
            granted = granted,
            detail = detail
        )
    }

    override suspend fun exec(command: String, timeoutMs: Long): CommandResult {
        if (command.isBlank()) {
            return CommandResult(exitCode = -1, stdout = "", stderr = "Empty command")
        }
        return ProcessRunner.run(listOf("su", "-c", command), timeoutMs)
    }
}
