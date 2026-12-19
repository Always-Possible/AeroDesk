// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.privilege

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Adapter hook allowing a future Milestone 2 Shizuku binder client to attach
 * without forcing external Shizuku Maven coordinates at compile time.
 */
interface ShizukuBinderGateway {
    suspend fun isBinderAlive(): Boolean
    suspend fun hasPermission(): Boolean
    suspend fun execViaBinder(command: String, timeoutMs: Long): CommandResult
}

object UnboundShizukuGateway : ShizukuBinderGateway {
    override suspend fun isBinderAlive(): Boolean = false
    override suspend fun hasPermission(): Boolean = false
    override suspend fun execViaBinder(command: String, timeoutMs: Long): CommandResult {
        return CommandResult(
            exitCode = -1,
            stdout = "",
            stderr = "Shizuku service is not bound in Milestone 1"
        )
    }
}

/**
 * Compile-safe Shizuku availability check with clean fallback when Shizuku is absent or unbound.
 */
class ShizukuProvider(
    private val context: Context,
    private val gateway: ShizukuBinderGateway = UnboundShizukuGateway
) : PrivilegeProvider {

    override val kind: PrivilegeKind = PrivilegeKind.SHIZUKU

    override suspend fun checkStatus(): PrivilegeStatus {
        val managerInstalled = isShizukuPackageInstalled()
        if (!managerInstalled) {
            return PrivilegeStatus(
                kind = kind,
                available = false,
                granted = false,
                detail = "Shizuku app not installed (fallback to Standard)"
            )
        }

        val binderAlive = runCatching { gateway.isBinderAlive() }.getOrDefault(false)
        val permissionGranted = if (binderAlive) {
            runCatching { gateway.hasPermission() }.getOrDefault(false)
        } else {
            false
        }

        val detail = when {
            binderAlive && permissionGranted -> "Shizuku service bound and authorized"
            binderAlive -> "Shizuku service alive; permission not yet granted"
            else -> "Shizuku installed, service not yet running or bound"
        }

        return PrivilegeStatus(
            kind = kind,
            available = true,
            granted = binderAlive && permissionGranted,
            detail = detail
        )
    }

    override suspend fun exec(command: String, timeoutMs: Long): CommandResult {
        if (command.isBlank()) {
            return CommandResult(exitCode = -1, stdout = "", stderr = "Empty command")
        }
        val status = checkStatus()
        if (!status.granted) {
            return CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = status.detail
            )
        }
        return runCatching {
            gateway.execViaBinder(command, timeoutMs)
        }.getOrElse { error ->
            CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = error.message ?: "Shizuku execution failed"
            )
        }
    }

    private fun isShizukuPackageInstalled(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    }
}
