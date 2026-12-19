// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.privilege

import android.content.Context

data class PrivilegeSnapshot(
    val rootStatus: PrivilegeStatus,
    val shizukuStatus: PrivilegeStatus,
    val standardStatus: PrivilegeStatus,
    val activeProvider: PrivilegeProvider,
    val forcedUnrootedTestMode: Boolean,
    val statusDetail: String
)

/**
 * Coordinates root, Shizuku, and standard providers, supporting safe
 * unrooted fallback simulation via Developer Settings.
 */
class PrivilegeManager(
    context: Context,
    shizukuGateway: ShizukuBinderGateway = UnboundShizukuGateway
) {
    private val rootProvider = RootProvider()
    private val shizukuProvider = ShizukuProvider(context.applicationContext, shizukuGateway)
    private val standardProvider = StandardProvider()

    suspend fun evaluate(forceUnrootedTestMode: Boolean = false): PrivilegeSnapshot {
        val rootStatus = if (forceUnrootedTestMode) {
            PrivilegeStatus(
                kind = PrivilegeKind.ROOT_SU,
                available = false,
                granted = false,
                detail = "Suppressed by Force Unrooted Test Mode"
            )
        } else {
            rootProvider.checkStatus()
        }

        val shizukuStatus = shizukuProvider.checkStatus()
        val standardStatus = standardProvider.checkStatus()

        val activeProvider: PrivilegeProvider = when {
            !forceUnrootedTestMode && rootStatus.granted -> rootProvider
            shizukuStatus.granted -> shizukuProvider
            else -> standardProvider
        }

        val statusDetail = when (activeProvider.kind) {
            PrivilegeKind.ROOT_SU -> rootStatus.detail
            PrivilegeKind.SHIZUKU -> "${shizukuStatus.detail} (Root: ${rootStatus.detail})"
            PrivilegeKind.STANDARD -> "Standard Sandbox (Root: ${rootStatus.detail}; Shizuku: ${shizukuStatus.detail})"
        }

        return PrivilegeSnapshot(
            rootStatus = rootStatus,
            shizukuStatus = shizukuStatus,
            standardStatus = standardStatus,
            activeProvider = activeProvider,
            forcedUnrootedTestMode = forceUnrootedTestMode,
            statusDetail = statusDetail
        )
    }

    suspend fun recheckPrivilege(forceUnrootedTestMode: Boolean = false): PrivilegeSnapshot {
        return evaluate(forceUnrootedTestMode = forceUnrootedTestMode)
    }
}
