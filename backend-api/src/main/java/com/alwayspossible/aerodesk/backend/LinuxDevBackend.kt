// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import android.content.Context
import com.alwayspossible.aerodesk.core.profiler.DeviceProfile
import com.alwayspossible.aerodesk.core.profiler.PrivilegeMode
import com.alwayspossible.aerodesk.manifests.PackManager
import com.alwayspossible.aerodesk.privilege.PrivilegeKind
import com.alwayspossible.aerodesk.privilege.PrivilegeProvider
import com.alwayspossible.aerodesk.privilege.StandardProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ARM64 Linux development workspace backend (code-server + toolchain slot).
 * Routes via chroot when root is verified, or PRoot slot when unrooted.
 */
class LinuxDevBackend(
    private val context: Context,
    private val providerResolver: () -> PrivilegeProvider = { StandardProvider() }
) : RuntimeBackend {

    override val id: String = "linux-dev"
    override val displayName: String = "Linux Dev Workspace (ARM64)"
    override val description: String =
        "Native ARM64 code-server, Git, Python, Node/pnpm, and C/C++ toolchain slot. Primary backend under 6.5 GB RAM."

    private val packManager = PackManager()
    private val running = AtomicBoolean(false)
    @Volatile
    private var activeProcess: Process? = null

    override fun supports(profile: DeviceProfile): Boolean = true

    override fun isRunning(): Boolean = running.get()

    override suspend fun prepare(profile: DeviceProfile): BackendPrepareResult {
        val isolation = if (profile.privilegeMode == PrivilegeMode.ROOT_SU) "chroot" else "proot"
        val packDir = packManager.getInstalledPackDir(context, PACK_ID)
        val rootfsEntry = packDir?.let { findEntryScriptOrShell(it) }

        val env = linkedMapOf(
            "AERODESK_BACKEND" to id,
            "AERODESK_PACK_ID" to PACK_ID,
            "AERODESK_ISOLATION" to isolation,
            "AERODESK_ARCH" to "aarch64",
            "AERODESK_CODE_SERVER_BIND" to "127.0.0.1:8443",
            "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
            "AERODESK_ROOTFS_DIR" to (packDir?.absolutePath ?: "(not installed)")
        )

        val ready = packDir != null && rootfsEntry != null
        val statusLabel = when {
            running.get() -> "Running ($isolation)"
            ready -> "Ready ($isolation)"
            packDir != null -> "Rootfs Incomplete"
            else -> "Pack Not Imported"
        }
        val summary = when {
            ready -> "ARM64 rootfs installed at ${packDir?.absolutePath}. Entry: ${rootfsEntry?.name} ($isolation, ${profile.ramCapMb} MB cap)."
            packDir != null -> "Pack directory found at ${packDir.absolutePath}, but no bin/sh or start-dev.sh entry binary was found."
            else -> "Linux Dev rootfs pack ($PACK_ID) is not installed yet. Import a .tar.gz or .zip pack archive in Apps & Runtimes."
        }

        return BackendPrepareResult(
            ready = ready,
            statusLabel = statusLabel,
            summary = summary,
            envPreview = env
        )
    }

    override suspend fun launch(
        profile: DeviceProfile,
        command: String?,
        onOutput: (String) -> Unit
    ): BackendLaunchResult = withContext(Dispatchers.IO) {
        val packDir = packManager.getInstalledPackDir(context, PACK_ID)
        if (packDir == null) {
            val msg = "Cannot launch Linux Dev: $PACK_ID is not installed. Import a local .tar.gz/.zip pack first."
            onOutput("[linux-dev] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val entry = findEntryScriptOrShell(packDir)
        if (entry == null) {
            val msg = "Cannot launch Linux Dev: no executable entry (start-dev.sh, bin/sh, or usr/bin/env) found in ${packDir.absolutePath}."
            onOutput("[linux-dev] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val provider = providerResolver()
        val isolation = if (provider.kind == PrivilegeKind.ROOT_SU) "chroot" else "proot"
        val execCmd = command?.takeIf { it.isNotBlank() } ?: "uname -a && pwd"
        onOutput("[linux-dev] Starting via $isolation (pack=$PACK_ID, entry=${entry.name})...")

        if (provider.kind == PrivilegeKind.ROOT_SU) {
            running.set(true)
            val shellTarget = if (entry.name == "start-dev.sh") {
                "/bin/sh /start-dev.sh"
            } else {
                "/bin/sh -c '${execCmd.replace("'", "'\\''")}'"
            }
            val result = provider.exec("chroot '${packDir.absolutePath}' $shellTarget", timeoutMs = 10_000L)
            result.stdout.lines().filter { it.isNotBlank() }.forEach { onOutput("[stdout] $it") }
            result.stderr.lines().filter { it.isNotBlank() }.forEach { onOutput("[stderr] $it") }
            running.set(false)
            return@withContext if (result.exitCode == 0) {
                BackendLaunchResult(
                    launched = true,
                    message = "Executed in chroot (${packDir.name}).",
                    sessionId = "linux-chroot-${System.currentTimeMillis()}"
                )
            } else {
                BackendLaunchResult(
                    launched = false,
                    message = "chroot exited ${result.exitCode}: ${result.stderr.ifBlank { "check rootfs binary ABI" }}"
                )
            }
        }

        // Unrooted slot: check for proot binary inside pack or start-dev.sh script
        val prootBin = File(packDir, "proot").takeIf { it.exists() && it.canExecute() }
        if (prootBin == null && entry.name != "start-dev.sh") {
            val msg = "Unrooted PRoot binary not present in ${packDir.absolutePath}. Provide 'proot' or 'start-dev.sh' inside the pack (or verify root for chroot)."
            onOutput("[linux-dev] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        return@withContext runCatching {
            running.set(true)
            val argv = if (prootBin != null) {
                listOf(prootBin.absolutePath, "-r", packDir.absolutePath, "/bin/sh", "-c", execCmd)
            } else {
                listOf("/system/bin/sh", entry.absolutePath)
            }
            val proc = ProcessBuilder(argv)
                .directory(packDir)
                .redirectErrorStream(true)
                .start()
            activeProcess = proc
            proc.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line -> onOutput("[proot] $line") }
            }
            val exit = proc.waitFor()
            activeProcess = null
            running.set(false)
            BackendLaunchResult(
                launched = exit == 0,
                message = "Process exited with code $exit.",
                sessionId = if (exit == 0) "linux-proot-${System.currentTimeMillis()}" else null
            )
        }.getOrElse { err ->
            activeProcess = null
            running.set(false)
            val msg = "Launch failed: ${err.message}"
            onOutput("[linux-dev] $msg")
            BackendLaunchResult(launched = false, message = msg)
        }
    }

    override suspend fun stop(): Boolean {
        running.set(false)
        runCatching { activeProcess?.destroyForcibly() }
        activeProcess = null
        return true
    }

    private fun findEntryScriptOrShell(packDir: File): File? {
        val candidates = listOf(
            File(packDir, "start-dev.sh"),
            File(packDir, "bin/sh"),
            File(packDir, "usr/bin/env")
        )
        return candidates.firstOrNull { it.exists() && it.isFile }
    }

    companion object {
        const val PACK_ID = "pack-linux-dev-arm64"
    }
}
