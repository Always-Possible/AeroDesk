// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.privilege

data class FreeformReadiness(
    val privilegeAvailable: Boolean,
    val enableFreeformSupport: Boolean,
    val forceResizableActivities: Boolean,
    val detail: String
)

/**
 * Queries and updates Android desktop freeform windowing and background process settings
 * exclusively via verified Root or Shizuku privileges.
 */
class FreeformPolicyHelper(private val privilegeManager: PrivilegeManager) {

    suspend fun readSettings(forceUnrootedTestMode: Boolean): FreeformReadiness {
        val snapshot = privilegeManager.evaluate(forceUnrootedTestMode)
        val kind = snapshot.activeProvider.kind
        if (kind == PrivilegeKind.STANDARD) {
            return FreeformReadiness(
                privilegeAvailable = false,
                enableFreeformSupport = false,
                forceResizableActivities = false,
                detail = "Root or Shizuku required to query/toggle system freeform flags."
            )
        }

        val freeformRes = snapshot.activeProvider.exec(
            "settings get global enable_freeform_support",
            timeoutMs = 3_000L
        )
        val resizeRes = snapshot.activeProvider.exec(
            "settings get global force_resizable_activities",
            timeoutMs = 3_000L
        )
        val freeformOn = freeformRes.exitCode == 0 && freeformRes.stdout.trim() == "1"
        val resizeOn = resizeRes.exitCode == 0 && resizeRes.stdout.trim() == "1"

        return FreeformReadiness(
            privilegeAvailable = true,
            enableFreeformSupport = freeformOn,
            forceResizableActivities = resizeOn,
            detail = "Freeform=$freeformOn, ForceResizable=$resizeOn via ${kind.name}"
        )
    }

    suspend fun setFreeformEnabled(
        enabled: Boolean,
        forceUnrootedTestMode: Boolean
    ): Result<FreeformReadiness> = runCatching {
        val snapshot = privilegeManager.evaluate(forceUnrootedTestMode)
        val provider = snapshot.activeProvider
        if (provider.kind == PrivilegeKind.STANDARD) {
            error("Root or Shizuku is required to update system freeform settings.")
        }
        val value = if (enabled) "1" else "0"
        val r1 = provider.exec("settings put global enable_freeform_support $value", 4_000L)
        if (r1.exitCode != 0) {
            error(r1.stderr.ifBlank { "Failed to set enable_freeform_support=$value" })
        }
        val r2 = provider.exec("settings put global force_resizable_activities $value", 4_000L)
        if (r2.exitCode != 0) {
            error(r2.stderr.ifBlank { "Failed to set force_resizable_activities=$value" })
        }
        readSettings(forceUnrootedTestMode)
    }

    suspend fun launchPackageFreeform(
        packageName: String,
        activityName: String?,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        forceUnrootedTestMode: Boolean
    ): CommandResult {
        val snapshot = privilegeManager.evaluate(forceUnrootedTestMode)
        val provider = snapshot.activeProvider
        if (provider.kind == PrivilegeKind.STANDARD) {
            return CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = "Freeform window launch requires Root or Shizuku."
            )
        }
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._]"), "")
        val safeAct = activityName?.replace(Regex("[^a-zA-Z0-9._$]"), "").orEmpty()
        val targetArg = if (safeAct.isNotEmpty()) {
            "-n $safePkg/$safeAct"
        } else {
            "-a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $safePkg"
        }
        val cmd = "am start $targetArg --windowingMode 5 --bounds $left,$top,$right,$bottom"
        return provider.exec(cmd, timeoutMs = 5_000L)
    }

    suspend fun launchPackageOnDisplay(
        packageName: String,
        activityName: String?,
        displayId: Int,
        forceUnrootedTestMode: Boolean
    ): CommandResult {
        val snapshot = privilegeManager.evaluate(forceUnrootedTestMode)
        val provider = snapshot.activeProvider
        if (provider.kind == PrivilegeKind.STANDARD) {
            return CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = "Launching external apps onto VirtualDisplay #$displayId requires Root or Shizuku."
            )
        }
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._]"), "")
        val safeAct = activityName?.replace(Regex("[^a-zA-Z0-9._$]"), "").orEmpty()
        val targetArg = if (safeAct.isNotEmpty()) {
            "-n $safePkg/$safeAct"
        } else {
            "-a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $safePkg"
        }
        val cmd = "am start $targetArg --display $displayId --windowingMode 1"
        return provider.exec(cmd, timeoutMs = 5_000L)
    }

    suspend fun injectDisplayTap(
        displayId: Int,
        xPx: Int,
        yPx: Int,
        forceUnrootedTestMode: Boolean
    ): CommandResult {
        val snapshot = privilegeManager.evaluate(forceUnrootedTestMode)
        val provider = snapshot.activeProvider
        if (provider.kind == PrivilegeKind.STANDARD) {
            return CommandResult(exitCode = -1, stdout = "", stderr = "Input injection requires Root or Shizuku.")
        }
        return provider.exec("input -d $displayId tap $xPx $yPx", timeoutMs = 2_500L)
    }

    suspend fun applyPhantomProcessFix(forceUnrootedTestMode: Boolean): CommandResult {
        val snapshot = privilegeManager.evaluate(forceUnrootedTestMode)
        val provider = snapshot.activeProvider
        if (provider.kind == PrivilegeKind.STANDARD) {
            return CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = "Applying device_config limits requires Root, Shizuku, or ADB."
            )
        }
        val cmd = "/system/bin/device_config set_sync_disabled_for_tests persistent && " +
            "/system/bin/device_config put activity_manager max_phantom_processes 2147483647"
        return provider.exec(cmd, timeoutMs = 5_000L)
    }
}
