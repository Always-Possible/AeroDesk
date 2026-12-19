// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.privilege

import java.io.File

/**
 * Verifies and executes commands through `su` with bounded timeouts.
 * Never throws if `su` is absent or permission is denied.
 */
class RootProvider : PrivilegeProvider {

    override val kind: PrivilegeKind = PrivilegeKind.ROOT_SU

    override suspend fun checkStatus(): PrivilegeStatus {
        val binaryPath = findSuBinaryPath()
        val result = exec("id", timeoutMs = 3_000L)

        if (result.timedOut) {
            return PrivilegeStatus(
                kind = kind,
                available = true,
                granted = false,
                detail = "su command timed out (prompt ignored or blocked)"
            )
        }

        val granted = result.exitCode == 0 && result.stdout.contains("uid=0")
        if (granted) {
            val idLine = result.stdout.lineSequence().firstOrNull().orEmpty().trim()
            return PrivilegeStatus(
                kind = kind,
                available = true,
                granted = true,
                detail = if (idLine.isNotEmpty()) "Root verified ($idLine)" else "Root verified (uid=0)"
            )
        }

        val missingBinary = result.stderr.contains("No such file", ignoreCase = true) ||
            result.stderr.contains("error=2", ignoreCase = true) ||
            (binaryPath == null && result.exitCode == -1 && result.stdout.isBlank())

        val detail = when {
            missingBinary -> "su binary not found"
            else -> "su permission denied or not granted in Magisk/KernelSU"
        }

        return PrivilegeStatus(
            kind = kind,
            available = !missingBinary,
            granted = false,
            detail = detail
        )
    }

    override suspend fun exec(command: String, timeoutMs: Long): CommandResult {
        if (command.isBlank()) {
            return CommandResult(exitCode = -1, stdout = "", stderr = "Empty command")
        }
        return ProcessRunner.run(listOf("su", "-c", command), timeoutMs)
    }

    private fun findSuBinaryPath(): String? {
        for (path in SU_CANDIDATE_PATHS) {
            if (runCatching { File(path).exists() }.getOrDefault(false)) {
                return path
            }
        }
        val pathEnv = runCatching { System.getenv("PATH") }.getOrNull().orEmpty()
        for (dir in pathEnv.split(File.pathSeparatorChar)) {
            if (dir.isBlank()) continue
            val candidate = File(dir, "su")
            if (runCatching { candidate.exists() }.getOrDefault(false)) {
                return candidate.absolutePath
            }
        }
        return null
    }

    companion object {
        private val SU_CANDIDATE_PATHS = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/vendor/bin/su",
            "/data/local/su",
            "/data/local/bin/su",
            "/data/local/xbin/su"
        )
    }
}
