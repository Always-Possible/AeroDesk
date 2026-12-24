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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ARM64 Linux development workspace backend (code-server + toolchain slot).
 * Routes via chroot when ROOT_SU is verified, with safe mount/unmount lifecycle
 * and loopback-only code-server bound strictly to 127.0.0.1:8443.
 */
class LinuxDevBackend(
    private val context: Context,
    private val providerResolver: () -> PrivilegeProvider = { StandardProvider() }
) : RuntimeBackend {

    override val id: String = "linux-dev"
    override val displayName: String = "Linux Dev (code-server)"
    override val description: String =
        "Native ARM64 Debian Bookworm rootfs with code-server (127.0.0.1:8443), Git, Python 3, Clang/LLVM, and Make."

    private val packManager = PackManager()
    private val running = AtomicBoolean(false)
    @Volatile
    private var activeProcess: Process? = null
    @Volatile
    private var activePackDir: File? = null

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
            "AERODESK_CODE_SERVER_BIND" to CODE_SERVER_URL,
            "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
            "AERODESK_ROOTFS_DIR" to (packDir?.absolutePath ?: "(not installed)")
        )

        val ready = packDir != null && rootfsEntry != null
        val statusLabel = when {
            running.get() -> "Running ($CODE_SERVER_URL)"
            ready -> "Ready ($isolation)"
            packDir != null -> "Rootfs Incomplete"
            else -> "Pack Not Installed"
        }
        val summary = when {
            running.get() -> "code-server is live on $CODE_SERVER_URL ($isolation). Tap Open in Browser or Stop Server."
            ready && profile.privilegeMode != PrivilegeMode.ROOT_SU ->
                "ARM64 rootfs installed at ${packDir?.absolutePath}. Note: ROOT_SU is currently required for chroot launch (PRoot support coming next)."
            ready -> "ARM64 rootfs installed at ${packDir?.absolutePath}. Entry: ${rootfsEntry?.name} ($isolation, ${profile.ramCapMb} MB cap)."
            packDir != null -> "Pack directory found at ${packDir.absolutePath}, but opt/aerodesk/start-dev.sh or bin/sh was not found."
            else -> "Download and verify 'Linux Dev ARM64 Rootfs (code-server + Toolchain)' below in Runtime Pack Manager."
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
            val msg = "Cannot launch Linux Dev: $PACK_ID is not installed. Download it in Runtime Pack Manager first."
            onOutput("[linux-dev] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val entry = findEntryScriptOrShell(packDir)
        if (entry == null) {
            val msg = "Cannot launch Linux Dev: opt/aerodesk/start-dev.sh or bin/sh missing in ${packDir.absolutePath}."
            onOutput("[linux-dev] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val provider = providerResolver()
        if (provider.kind != PrivilegeKind.ROOT_SU) {
            val prootBin = File(packDir, "proot").takeIf { it.exists() && it.canExecute() }
            if (prootBin == null) {
                val msg = "ROOT_SU is required to launch code-server via chroot. Unrooted PRoot pack runtime support is coming in the next update."
                onOutput("[linux-dev] $msg")
                return@withContext BackendLaunchResult(launched = false, message = msg)
            }
            val execCmd = command?.takeIf { it.isNotBlank() } ?: "/opt/aerodesk/start-dev.sh"
            return@withContext launchProotFallback(packDir, prootBin, execCmd, onOutput)
        }

        activePackDir = packDir
        val rootPath = packDir.canonicalPath
        val workspaceDir = File(context.filesDir, "desktop-fs").apply { mkdirs() }
        val pidFile = "/tmp/aerodesk-code-server.pid"
        val logFile = "/tmp/aerodesk-code-server.log"

        onOutput("[linux-dev] Preparing chroot mounts for $rootPath...")
        val mountScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("W='${shQuote(workspaceDir.canonicalPath)}'")
            appendLine("mkdir -p \"\$R/proc\" \"\$R/sys\" \"\$R/dev\" \"\$R/dev/pts\" \"\$R/tmp\" \"\$R/workspace\" \"\$R/etc\"")
            appendLine("chmod 1777 \"\$R/tmp\" 2>/dev/null || true")
            appendLine("if [ ! -s \"\$R/etc/resolv.conf\" ]; then printf 'nameserver 1.1.1.1\\nnameserver 8.8.8.8\\n' > \"\$R/etc/resolv.conf\"; fi")
            // Seed clean first-run VS Code / code-server defaults if not yet present
            appendLine("CS_USER=\"\$R/root/.local/share/code-server/User\"")
            appendLine("if [ ! -f \"\$CS_USER/settings.json\" ]; then")
            appendLine("  mkdir -p \"\$CS_USER\"")
            appendLine("  cat > \"\$CS_USER/settings.json\" <<'JSON'")
            appendLine("{")
            appendLine("  \"workbench.colorTheme\": \"Default Dark Modern\",")
            appendLine("  \"security.workspace.trust.enabled\": false,")
            appendLine("  \"window.zoomLevel\": -1,")
            appendLine("  \"workbench.secondarySideBar.defaultVisibility\": \"hidden\"")
            appendLine("}")
            appendLine("JSON")
            appendLine("fi")
            appendLine("mountpoint -q \"\$R/proc\" || mount -t proc proc \"\$R/proc\"")
            appendLine("mountpoint -q \"\$R/sys\" || mount -t sysfs sysfs \"\$R/sys\"")
            appendLine("mountpoint -q \"\$R/dev\" || mount --bind /dev \"\$R/dev\"")
            appendLine("mountpoint -q \"\$R/dev/pts\" || mount --bind /dev/pts \"\$R/dev/pts\"")
            appendLine("mountpoint -q \"\$R/workspace\" || mount --bind \"\$W\" \"\$R/workspace\"")
        }

        val mountRes = provider.exec(mountScript, timeoutMs = 15_000L)
        if (mountRes.exitCode != 0) {
            val err = mountRes.stderr.ifBlank { "mount failed (exit ${mountRes.exitCode})" }
            onOutput("[linux-dev] Mount error: $err")
            safeUnmountAll(provider, packDir, onOutput)
            return@withContext BackendLaunchResult(launched = false, message = "Mount failed: $err")
        }

        // Start detached code-server inside chroot with PID + log file
        val entryInChroot = if (File(packDir, "opt/aerodesk/start-dev.sh").exists()) {
            "/opt/aerodesk/start-dev.sh"
        } else if (File(packDir, "start-dev.sh").exists()) {
            "/start-dev.sh"
        } else {
            "/bin/sh -c '${shQuote(command ?: "code-server --bind-addr 127.0.0.1:8443 --auth none /workspace")}'"
        }

        onOutput("[linux-dev] Starting code-server in chroot ($entryInChroot)...")
        val startScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("rm -f \"\$R$logFile\" \"\$R$pidFile\"")
            appendLine("chroot \"\$R\" /usr/bin/env -i HOME=/root PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin TERM=xterm-256color WORKSPACE_DIR=/workspace sh -c 'nohup $entryInChroot > $logFile 2>&1 < /dev/null & echo \$! > $pidFile'")
        }

        val startRes = provider.exec(startScript, timeoutMs = 12_000L)
        if (startRes.exitCode != 0) {
            val err = startRes.stderr.ifBlank { "chroot start failed (exit ${startRes.exitCode})" }
            onOutput("[linux-dev] Launch error: $err")
            safeUnmountAll(provider, packDir, onOutput)
            return@withContext BackendLaunchResult(launched = false, message = "Start failed: $err")
        }

        running.set(true)
        val hostLogFile = File(packDir, logFile.trimStart('/'))
        var lastLogLines = 0

        // Poll http://127.0.0.1:8443 until code-server responds (max 35s)
        for (attempt in 1..35) {
            if (!running.get()) break
            if (hostLogFile.exists()) {
                val lines = runCatching { hostLogFile.readLines() }.getOrDefault(emptyList())
                if (lines.size > lastLogLines) {
                    lines.drop(lastLogLines).takeLast(6).forEach { onOutput("[code-server] $it") }
                    lastLogLines = lines.size
                }
            }
            if (isHttpReady(CODE_SERVER_URL)) {
                onOutput("[linux-dev] code-server ready on $CODE_SERVER_URL (${attempt}s)")
                return@withContext BackendLaunchResult(
                    launched = true,
                    message = "code-server listening on $CODE_SERVER_URL",
                    sessionId = "linux-dev-8443",
                    serviceUrl = CODE_SERVER_URL
                )
            }
            delay(1_000L)
        }

        if (isHttpReady(CODE_SERVER_URL)) {
            return@withContext BackendLaunchResult(
                launched = true,
                message = "code-server listening on $CODE_SERVER_URL",
                sessionId = "linux-dev-8443",
                serviceUrl = CODE_SERVER_URL
            )
        }

        onOutput("[linux-dev] Timed out waiting for $CODE_SERVER_URL. Check logs above or tap Stop Server.")
        return@withContext BackendLaunchResult(
            launched = false,
            message = "code-server started in chroot but did not respond on $CODE_SERVER_URL within 35s."
        )
    }

    private suspend fun launchProotFallback(
        packDir: File,
        prootBin: File,
        execCmd: String,
        onOutput: (String) -> Unit
    ): BackendLaunchResult = runCatching {
        running.set(true)
        val proc = ProcessBuilder(prootBin.absolutePath, "-r", packDir.absolutePath, "/bin/sh", "-c", execCmd)
            .directory(packDir)
            .redirectErrorStream(true)
            .start()
        activeProcess = proc
        proc.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { onOutput("[proot] $it") }
        }
        val exit = proc.waitFor()
        activeProcess = null
        running.set(false)
        BackendLaunchResult(
            launched = exit == 0,
            message = "PRoot exited with code $exit.",
            sessionId = if (exit == 0) "linux-proot-${System.currentTimeMillis()}" else null
        )
    }.getOrElse { err ->
        activeProcess = null
        running.set(false)
        val msg = "PRoot launch failed: ${err.message}"
        onOutput("[linux-dev] $msg")
        BackendLaunchResult(launched = false, message = msg)
    }

    override suspend fun stop(): Boolean = withContext(Dispatchers.IO) {
        running.set(false)
        runCatching { activeProcess?.destroyForcibly() }
        activeProcess = null

        val packDir = activePackDir ?: packManager.getInstalledPackDir(context, PACK_ID)
        val provider = providerResolver()
        if (packDir != null && provider.kind == PrivilegeKind.ROOT_SU) {
            stopAndUnmountRootfs(packDir) { }
        }
        activePackDir = null
        true
    }

    suspend fun stopAndUnmountRootfs(
        packDir: File,
        onOutput: (String) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        running.set(false)
        val provider = providerResolver()
        if (provider.kind != PrivilegeKind.ROOT_SU) return@withContext
        val rootPath = runCatching { packDir.canonicalPath }.getOrNull() ?: return@withContext
        if (!rootPath.contains("/runtime-packs/installed/")) return@withContext

        val killScript = buildString {
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("if [ -f \"\$R/tmp/aerodesk-code-server.pid\" ]; then")
            appendLine("  PID=\$(cat \"\$R/tmp/aerodesk-code-server.pid\" 2>/dev/null || true)")
            appendLine("  if [ -n \"\$PID\" ]; then kill -TERM \"\$PID\" 2>/dev/null || true; sleep 1; kill -KILL \"\$PID\" 2>/dev/null || true; fi")
            appendLine("  rm -f \"\$R/tmp/aerodesk-code-server.pid\"")
            appendLine("fi")
            appendLine("pkill -f 'code-server.*127.0.0.1:8443' 2>/dev/null || true")
        }
        provider.exec(killScript, timeoutMs = 8_000L)
        safeUnmountAll(provider, packDir, onOutput)
    }

    private suspend fun safeUnmountAll(
        provider: PrivilegeProvider,
        packDir: File,
        onOutput: (String) -> Unit
    ) {
        val rootPath = runCatching { packDir.canonicalPath }.getOrNull() ?: return
        if (!rootPath.contains("/runtime-packs/installed/")) return
        val targets = listOf("workspace", "dev/pts", "dev", "sys", "proc")
        val umountScript = buildString {
            appendLine("R='${shQuote(rootPath)}'")
            for (rel in targets) {
                appendLine("MP=\"\$R/$rel\"")
                appendLine("if mountpoint -q \"\$MP\" 2>/dev/null; then umount \"\$MP\" 2>/dev/null || umount -l \"\$MP\" 2>/dev/null || true; fi")
            }
        }
        val res = provider.exec(umountScript, timeoutMs = 10_000L)
        if (res.exitCode == 0) {
            onOutput("[linux-dev] Unmounted pack bind mounts cleanly.")
        }
    }

    private fun isHttpReady(urlStr: String): Boolean = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 1_000
            readTimeout = 1_000
            instanceFollowRedirects = false
            requestMethod = "GET"
        }
        try {
            conn.responseCode in 200..499
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    private fun findEntryScriptOrShell(packDir: File): File? {
        val candidates = listOf(
            File(packDir, "opt/aerodesk/start-dev.sh"),
            File(packDir, "start-dev.sh"),
            File(packDir, "bin/sh"),
            File(packDir, "usr/bin/env")
        )
        return candidates.firstOrNull { it.exists() && it.isFile }
    }

    private fun shQuote(value: String): String = value.replace("'", "'\\''")

    companion object {
        const val PACK_ID = "pack-linux-dev-arm64"
        const val CODE_SERVER_URL = "http://127.0.0.1:8443"
        const val CODE_SERVER_WORKSPACE_URL = "http://127.0.0.1:8443/?folder=/workspace"
    }
}
