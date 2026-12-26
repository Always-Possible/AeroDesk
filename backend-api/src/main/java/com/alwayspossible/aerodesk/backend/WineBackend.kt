// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import android.content.Context
import com.alwayspossible.aerodesk.core.profiler.DeviceProfile
import com.alwayspossible.aerodesk.core.profiler.GpuFamily
import com.alwayspossible.aerodesk.core.profiler.PrivilegeMode
import com.alwayspossible.aerodesk.manifests.PackManager
import com.alwayspossible.aerodesk.privilege.PrivilegeKind
import com.alwayspossible.aerodesk.privilege.PrivilegeProvider
import com.alwayspossible.aerodesk.privilege.StandardProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

data class WineDiagnosticSnapshot(
    val packInstalled: Boolean = false,
    val installedVersion: String = "Not installed",
    val wineBinaryArch: String = "unknown",
    val box64Version: String = "unknown",
    val turnipIcdPresent: Boolean = false,
    val activeMounts: Map<String, Boolean> = emptyMap(),
    val kgslPresent: Boolean = false,
    val wineLogTail: List<String> = emptyList()
)

/**
 * Option A Native Rootless X11 Wine backend (Kron4ek x86_64 Wine WoW64 + Box64 v0.4.4 + DXVK + Turnip).
 * Zero VNC, zero noVNC, zero websockify, zero Xvfb, zero Openbox.
 * Bind-mounts AeroDesk's host X11 Unix socket dir directly into <rootfs>/tmp/.X11-unix
 * and executes the pack's own /opt/aerodesk/start-wine.sh inside a sanitized env -i chroot.
 */
class WineBackend(
    private val context: Context,
    val displayTransport: WineDisplayTransport,
    private val ensureX11Started: () -> Boolean = { true },
    private val providerResolver: () -> PrivilegeProvider = { StandardProvider() }
) : RuntimeBackend {

    override val id: String = "wine-desktop"
    override val displayName: String = "Wine 10.0 WoW64 (Native X11)"
    override val description: String =
        "Rootless x86_64 Wine 10.0 WoW64 + Box64 v0.4.4 + DXVK v3.2.1 + Turnip Vulkan rendering directly onto AeroDesk's native X11 surface (DISPLAY=:0)."

    private val packManager = PackManager()
    private val running = AtomicBoolean(false)
    @Volatile
    private var activePackDir: File? = null
    @Volatile
    var wasLastLaunchFirstInit: Boolean = false
        private set

    override fun supports(profile: DeviceProfile): Boolean {
        return profile.totalRamMb >= MIN_WINE_RAM_MB
    }

    override fun isRunning(): Boolean = running.get()

    fun getX11WindowStateFile(): File? {
        // Zero-overhead IPC path: mirrored inside the already bind-mounted /tmp/.X11-unix dir!
        val ep = displayTransport.endpoint() as? WineDisplayEndpoint.NativeX11Socket
        if (ep != null) {
            val candA = File(ep.socketDir, "aerodesk-x11-windows.json")
            val candB = File(File(ep.socketDir, ".X11-unix"), "aerodesk-x11-windows.json")
            val candC = File(ep.socketFile).parentFile?.let { File(it, "aerodesk-x11-windows.json") }
            when {
                candA.exists() -> return candA
                candB.exists() -> return candB
                candC != null && candC.exists() -> return candC
            }
        }
        val packDir = activePackDir ?: packManager.getInstalledPackDir(context, PACK_ID) ?: return null
        return File(packDir, "tmp/aerodesk-x11-windows.json")
    }

    suspend fun captureX11TimeoutDump(): List<String> = withContext(Dispatchers.IO) {
        val provider = providerResolver()
        val packDir = activePackDir ?: packManager.getInstalledPackDir(context, PACK_ID) ?: return@withContext emptyList()
        if (provider.kind != PrivilegeKind.ROOT_SU) return@withContext emptyList()
        val rootPath = runCatching { packDir.canonicalPath }.getOrNull() ?: return@withContext emptyList()
        val dumpScript = buildString {
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("echo '--- xdpyinfo ---'")
            appendLine("chroot \"\$R\" /usr/bin/env -i DISPLAY=:0 PATH=/usr/local/bin:/usr/bin:/bin xdpyinfo 2>&1 | head -n 12 || true")
            appendLine("echo '--- xwininfo -root -children ---'")
            appendLine("chroot \"\$R\" /usr/bin/env -i DISPLAY=:0 PATH=/usr/local/bin:/usr/bin:/bin xwininfo -root -children 2>&1 | head -n 30 || true")
            appendLine("echo '--- wine/box64/watch processes ---'")
            appendLine("ps -eo pid,comm,args 2>/dev/null | grep -E 'wine|box64|x11-window' | grep -v grep | head -n 20 || true")
            appendLine("echo '--- x11-watch.log tail ---'")
            appendLine("tail -n 10 \"\$R$WATCH_LOG_FILE\" 2>/dev/null || echo '(no watcher log)'")
        }
        val res = runCatching { provider.exec(dumpScript, timeoutMs = 8_000L) }.getOrNull() ?: return@withContext emptyList()
        res.stdout.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() }.toList()
    }

    private fun resolveTargetPackId(profile: DeviceProfile): String {
        val preferred = packManager.getInstalledPackDir(context, profile.driverPackId)
        if (preferred != null) return profile.driverPackId
        if (packManager.getInstalledPackDir(context, PACK_ID) != null) return PACK_ID
        return profile.driverPackId
    }

    override suspend fun prepare(profile: DeviceProfile): BackendPrepareResult {
        val containerMode = if (profile.privilegeMode == PrivilegeMode.ROOT_SU) "chroot" else "proot"
        val targetPackId = resolveTargetPackId(profile)
        val installedPackDir = packManager.getInstalledPackDir(context, targetPackId)
        val installedVer = installedPackDir?.let { packManager.getInstalledVersion(context, targetPackId) } ?: "unknown"
        val entryScript = installedPackDir?.let { File(it, "opt/aerodesk/start-wine.sh") }
            ?.takeIf { it.exists() && it.isFile }

        val vulkanIcdPreview = when (profile.gpuFamily) {
            GpuFamily.ADRENO -> TURNIP_ICD_PATH
            GpuFamily.MALI_IMMORTALIS -> "/opt/aerodesk/packs/vortek/vortek_bcn_icd.aarch64.json"
            GpuFamily.XCLIPSE, GpuFamily.OTHER -> "/opt/aerodesk/packs/vortek/vortek_icd.aarch64.json"
        }

        val gpuLayerPreview = when (profile.gpuFamily) {
            GpuFamily.ADRENO -> "Turnip (Mesa Freedreno)"
            GpuFamily.MALI_IMMORTALIS -> "Vortek + bcn_layer (Mali/Immortalis)"
            GpuFamily.XCLIPSE, GpuFamily.OTHER -> "Generic Vortek fallback"
        }

        val env = linkedMapOf(
            "AERODESK_BACKEND" to id,
            "AERODESK_ISOLATION" to containerMode,
            "AERODESK_PACK_ID" to targetPackId,
            "AERODESK_PACK_VERSION" to installedVer,
            "AERODESK_GPU_STACK" to gpuLayerPreview,
            "AERODESK_TRANSPORT" to displayTransport.displayLabel,
            "DISPLAY" to ":0",
            "VK_ICD_FILENAMES" to vulkanIcdPreview,
            "BOX64_DYNAREC" to "1",
            "WINEARCH" to "win64",
            "WINEPREFIX" to "/root/.wine",
            "WINEESYNC" to "0",
            "WINEFSYNC" to "0",
            "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
            "AERODESK_PACK_DIR" to (installedPackDir?.absolutePath ?: "(not installed)")
        )

        val ready = supports(profile) && installedPackDir != null && entryScript != null
        val statusLabel = when {
            running.get() -> "Running (Native X11 :0)"
            !supports(profile) -> "Low-RAM Advisory"
            installedPackDir != null && entryScript != null -> "Ready ($containerMode, $installedVer)"
            installedPackDir != null -> "Rootfs Incomplete"
            else -> "Pack Not Installed"
        }

        val summary = when {
            running.get() ->
                "Wine 10.0 WoW64 is live on AeroDesk's native X11 overlay ($containerMode, $gpuLayerPreview)."
            !supports(profile) ->
                "Device RAM (${profile.totalRamMb} MB) is below ${MIN_WINE_RAM_MB} MB; Linux Dev workspace is recommended."
            installedPackDir != null && entryScript != null && profile.privilegeMode != PrivilegeMode.ROOT_SU ->
                "Pack $targetPackId ($installedVer) installed. ROOT_SU is currently required for chroot Wine launch."
            installedPackDir != null && entryScript != null ->
                "Pack $targetPackId ($installedVer) installed. Ready for rootless native X11 Win32 apps."
            installedPackDir != null ->
                "Pack directory found at ${installedPackDir.absolutePath}, but opt/aerodesk/start-wine.sh is missing."
            else ->
                "Download and verify '$PACK_ID' (packs-v0.2.1) in Runtime Pack Manager."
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
        val targetPackId = resolveTargetPackId(profile)
        val packDir = packManager.getInstalledPackDir(context, targetPackId)
        if (packDir == null) {
            val msg = "Wine pack '$PACK_ID' is not installed. Download packs-v0.2.1 in Apps & Runtimes first."
            onOutput("[wine-x11] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val entryScript = File(packDir, "opt/aerodesk/start-wine.sh")
        if (!entryScript.exists() || !entryScript.isFile) {
            val msg = "Pack '$targetPackId' is missing /opt/aerodesk/start-wine.sh. Update to packs-v0.2.1 in Apps & Runtimes."
            onOutput("[wine-x11] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val provider = providerResolver()
        if (provider.kind != PrivilegeKind.ROOT_SU) {
            val msg = "ROOT_SU is currently required for chroot Wine launch."
            onOutput("[wine-x11] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        // Start native X11 server (libXlorie.so) on DISPLAY=:0 before mounting X11 socket
        onOutput("[wine-x11] Ensuring native X11 server (DISPLAY=:0) is ready...")
        val x11Started = ensureX11Started() && displayTransport.isReady()
        if (!x11Started) {
            val msg = "Native X11 socket X0 is not ready. Check Settings -> Diagnostics & Logs (X11 Engine tab)."
            onOutput("[wine-x11] ERROR: $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val endpoint = displayTransport.endpoint() as? WineDisplayEndpoint.NativeX11Socket
            ?: return@withContext BackendLaunchResult(
                launched = false,
                message = "Unsupported Wine display endpoint."
            )

        activePackDir = packDir
        val rootPath = packDir.canonicalPath
        val workspaceDir = File(context.filesDir.canonicalFile, "desktop-fs").apply { mkdirs() }
        val hostX11Dir = run {
            val candA = File(endpoint.socketDir)
            val candB = File(endpoint.socketDir, ".X11-unix")
            val candC = File(endpoint.socketFile).parentFile
            when {
                File(candA, "X0").exists() -> candA.canonicalPath
                File(candB, "X0").exists() -> candB.canonicalPath
                candC != null && File(candC, "X0").exists() -> candC.canonicalPath
                else -> candA.canonicalPath
            }
        }
        val phoneDir = File("/storage/emulated/0")
        val hasPhoneDir = phoneDir.exists() && phoneDir.isDirectory
        val targetExe = command?.trim()?.takeIf { it.isNotEmpty() }

        onOutput("[wine-x11] Preparing rootless chroot bind mounts (X11=$hostX11Dir -> /tmp/.X11-unix)...")
        val mountScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("W='${shQuote(workspaceDir.canonicalPath)}'")
            appendLine("X='${shQuote(hostX11Dir)}'")
            // IMPORTANT: Do NOT pre-create /root/.wine, dosdevices, or drive_c before Wine initializes the prefix!
            appendLine("mkdir -p \"\$R/proc\" \"\$R/sys\" \"\$R/dev\" \"\$R/dev/pts\" \"\$R/dev/shm\" \"\$R/tmp\" \"\$R/tmp/.X11-unix\" \"\$R/tmp/runtime-root\" \"\$R/workspace\" \"\$R/mnt/phone\" \"\$R/etc\" \"\$R/root\"")
            appendLine("chown -R 0:0 \"\$R/root\" \"\$R/tmp/runtime-root\" 2>/dev/null || true")
            appendLine("chmod 1777 \"\$R/tmp\" \"\$R/tmp/.X11-unix\" 2>/dev/null || true")
            appendLine("chmod 0700 \"\$R/tmp/runtime-root\" 2>/dev/null || true")
            appendLine("if [ ! -s \"\$R/etc/resolv.conf\" ]; then printf 'nameserver 1.1.1.1\\nnameserver 8.8.8.8\\n' > \"\$R/etc/resolv.conf\"; fi")
            appendLine("if ! grep -qsE '^127\\.0\\.0\\.1[[:space:]]+localhost' \"\$R/etc/hosts\" 2>/dev/null; then printf '127.0.0.1 localhost\\n::1 localhost ip6-localhost ip6-loopback\\n' >> \"\$R/etc/hosts\"; fi")
            appendLine("mountpoint -q \"\$R/proc\" || mount -t proc proc \"\$R/proc\"")
            appendLine("mountpoint -q \"\$R/sys\" || mount -t sysfs sysfs \"\$R/sys\"")
            appendLine("mountpoint -q \"\$R/dev\" || mount --bind /dev \"\$R/dev\"")
            appendLine("mountpoint -q \"\$R/dev/pts\" || mount --bind /dev/pts \"\$R/dev/pts\"")
            appendLine("mountpoint -q \"\$R/dev/shm\" || mount -t tmpfs -o mode=1777,size=256m tmpfs \"\$R/dev/shm\"")
            appendLine("chmod 1777 \"\$R/dev/shm\" 2>/dev/null || true")
            appendLine("if ! mountpoint -q \"\$R/tmp/.X11-unix\"; then mount --bind \"\$X\" \"\$R/tmp/.X11-unix\"; fi")
            appendLine("if [ ! -S \"\$R/tmp/.X11-unix/X0\" ]; then echo \"ERROR: X11 socket \$R/tmp/.X11-unix/X0 missing after bind mount (src=\$X)\" >&2; ls -la \"\$X\" \"\$R/tmp/.X11-unix\" >&2 || true; exit 41; fi")
            appendLine("if ! mountpoint -q \"\$R/workspace\"; then mount --bind \"\$W\" \"\$R/workspace\"; fi")
            if (hasPhoneDir) {
                appendLine("if [ -d /storage/emulated/0 ]; then mountpoint -q \"\$R/mnt/phone\" || mount --bind /storage/emulated/0 \"\$R/mnt/phone\" 2>/dev/null || true; fi")
            }
        }

        val mountRes = provider.exec(mountScript, timeoutMs = 15_000L)
        if (mountRes.exitCode != 0) {
            val err = (mountRes.stderr.ifBlank { mountRes.stdout }).ifBlank { "mount failed (exit ${mountRes.exitCode})" }
            onOutput("[wine-x11] Mount error: $err")
            safeUnmountAll(provider, packDir, onOutput)
            return@withContext BackendLaunchResult(launched = false, message = "Mount failed: $err")
        }
        onOutput("[wine-x11] Verified /tmp/.X11-unix/X0 socket and /workspace bind mount.")

        // 1. Verify real chroot X11 connectivity over DISPLAY=:0
        val xdpyRes = provider.exec(
            "chroot '${shQuote(rootPath)}' /usr/bin/env -i DISPLAY=:0 PATH=/usr/local/bin:/usr/bin:/bin xdpyinfo 2>&1 | grep -m2 -E 'dimensions:|number of screens:' || echo 'XDPYINFO_FAIL'",
            timeoutMs = 8_000L
        )
        val xdpyOut = xdpyRes.stdout.trim()
        if (xdpyOut.contains("XDPYINFO_FAIL") || xdpyOut.isEmpty()) {
            val diag = provider.exec(
                "chroot '${shQuote(rootPath)}' /usr/bin/env -i DISPLAY=:0 PATH=/usr/local/bin:/usr/bin:/bin xdpyinfo 2>&1 | head -n5",
                timeoutMs = 6_000L
            )
            onOutput("[x11] WARNING: xdpyinfo check failed: ${diag.stdout.trim().ifBlank { diag.stderr.trim() }}")
        } else {
            onOutput("[x11] Verified DISPLAY=:0 connectivity: ${xdpyOut.replace('\n', ' ')}")
        }

        // 2. Refresh hardened rootless x11-window-watch.py cleanly (no pack re-download needed)
        runCatching {
            val watcherFile = File(packDir, "opt/aerodesk/x11-window-watch.py")
            watcherFile.parentFile?.mkdirs()
            watcherFile.writeText(ROOTLESS_WINDOW_WATCHER_PY)
        }
        provider.exec("chmod 0755 '${shQuote(rootPath)}/opt/aerodesk/x11-window-watch.py' 2>/dev/null || true", timeoutMs = 4_000L)

        // 3. Strict Wine 10.0 prefix bootstrap order: never touch dosdevices/ or drive_c/ before wineboot --init!
        val checkPrefixScript = "R='${shQuote(rootPath)}'; if [ -f \"\$R/root/.wine/system.reg\" ] && [ -d \"\$R/root/.wine/drive_c/windows\" ] && [ -e \"\$R/root/.wine/dosdevices/c:\" ]; then echo OK; else echo INIT; fi"
        val prefixCheck = provider.exec(checkPrefixScript, timeoutMs = 5_000L)
        val needsInit = !prefixCheck.stdout.contains("OK")
        wasLastLaunchFirstInit = needsInit

        if (needsInit) {
            onOutput("[wine-x11] Initializing Wine 10.0 prefix (first boot ~30s)...")
            val initScript = buildString {
                appendLine("set -e")
                appendLine("R='${shQuote(rootPath)}'")
                appendLine("rm -rf \"\$R/root/.wine\"")
                appendLine("chown -R 0:0 \"\$R/root\" \"\$R/tmp/runtime-root\" 2>/dev/null || true")
                appendLine("rm -f \"\$R$WINE_LOG_FILE\"")
                appendLine("echo '[wine-x11] Running wineboot --init (first boot)...' > \"\$R$WINE_LOG_FILE\"")
                appendLine(
                    "chroot \"\$R\" /usr/bin/env -i " +
                        "HOME=/root " +
                        "WINEPREFIX=/root/.wine " +
                        "XDG_RUNTIME_DIR=/tmp/runtime-root " +
                        "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin " +
                        "DISPLAY=:0 " +
                        "WINEARCH=win64 " +
                        "WINEDLLOVERRIDES=mscoree,mshtml= " +
                        "WINEESYNC=0 " +
                        "WINEFSYNC=0 " +
                        "BOX64_DYNAREC=1 " +
                        "BOX64_LOG=1 " +
                        "WINEDEBUG=err+all,fixme-all " +
                        "sh -c '/usr/local/bin/wine wineboot --init >> $WINE_LOG_FILE 2>&1 && /usr/local/bin/wineserver -w >> $WINE_LOG_FILE 2>&1'"
                )
                appendLine("test -d \"\$R/root/.wine/drive_c/windows\"")
                appendLine("test -e \"\$R/root/.wine/dosdevices/c:\"")
            }
            val initRes = provider.exec(initScript, timeoutMs = 95_000L)
            streamTailLogs(packDir, onOutput)
            if (initRes.exitCode != 0) {
                val err = (initRes.stderr.ifBlank { initRes.stdout }).ifBlank { "wineboot --init failed (exit ${initRes.exitCode})" }
                onOutput("[wine-x11] ERROR: Prefix init failed: $err")
                return@withContext BackendLaunchResult(launched = false, message = "Wine prefix init failed: $err")
            }
            onOutput("[wine-x11] Wine 10.0 prefix initialized cleanly (drive_c/windows & dosdevices/c: verified).")
        }

        // 4. ONLY AFTER drive_c/windows & system.reg exist: link D:/Z: and stage DXVK safely
        val postPrefixScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("if [ -d \"\$R/root/.wine/drive_c/windows\" ] && [ -d \"\$R/root/.wine/dosdevices\" ]; then")
            appendLine("  ln -sfn /mnt/phone \"\$R/root/.wine/dosdevices/d:\" 2>/dev/null || true")
            appendLine("  ln -sfn /workspace \"\$R/root/.wine/dosdevices/z:\" 2>/dev/null || true")
            appendLine("  chown -h 0:0 \"\$R/root/.wine/dosdevices/d:\" \"\$R/root/.wine/dosdevices/z:\" 2>/dev/null || true")
            appendLine("fi")
            appendLine("MARKER=\"\$R/root/.wine/.aerodesk_dxvk_staged\"")
            appendLine("if [ ! -f \"\$MARKER\" ] && [ -d \"\$R/opt/aerodesk/dxvk\" ] && [ -d \"\$R/root/.wine/drive_c/windows/system32\" ]; then")
            appendLine("  cp -f \"\$R/opt/aerodesk/dxvk/x64/\"*.dll \"\$R/root/.wine/drive_c/windows/system32/\" 2>/dev/null || true")
            appendLine("  if [ -d \"\$R/root/.wine/drive_c/windows/syswow64\" ]; then cp -f \"\$R/opt/aerodesk/dxvk/x32/\"*.dll \"\$R/root/.wine/drive_c/windows/syswow64/\" 2>/dev/null || true; fi")
            appendLine("  date -u +\"%Y-%m-%dT%H:%M:%SZ\" > \"\$MARKER\"")
            appendLine("  chown 0:0 \"\$MARKER\" 2>/dev/null || true")
            appendLine("fi")
        }
        provider.exec(postPrefixScript, timeoutMs = 15_000L)

        // 5. Start hardened rootless X11 window watcher + Wine target directly (bypassing old pack mkdir bugs)
        val targetCmd = if (targetExe != null) "/usr/local/bin/wine '${shQuote(targetExe)}'" else "/usr/local/bin/wine winecfg"
        onOutput("[wine-x11] Launching ${targetExe ?: "winecfg"} on native X11 (:0)...")
        val runScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("rm -f \"\$R$PID_FILE\" \"\$R$WATCH_LOG_FILE\"")
            if (!needsInit) {
                appendLine("rm -f \"\$R$WINE_LOG_FILE\"")
            }
            appendLine("touch \"\$R$WINE_LOG_FILE\" \"\$R$WATCH_LOG_FILE\"")
            appendLine("chmod 0644 \"\$R$WINE_LOG_FILE\" \"\$R$WATCH_LOG_FILE\" 2>/dev/null || true")
            appendLine(
                "chroot \"\$R\" /usr/bin/env -i " +
                    "HOME=/root " +
                    "WINEPREFIX=/root/.wine " +
                    "XDG_RUNTIME_DIR=/tmp/runtime-root " +
                    "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin " +
                    "TERM=xterm-256color " +
                    "DISPLAY=:0 " +
                    "WINEARCH=win64 " +
                    "WINEDLLOVERRIDES=mscoree,mshtml= " +
                    "WINEESYNC=0 " +
                    "WINEFSYNC=0 " +
                    "BOX64_DYNAREC=1 " +
                    "BOX64_LOG=1 " +
                    "WINEDEBUG=err+all,fixme-all " +
                    "VK_ICD_FILENAMES=$TURNIP_ICD_PATH " +
                    "AERODESK_RAM_CAP_MB=${profile.ramCapMb} " +
                    "sh -c 'if ! pgrep -f /opt/aerodesk/x11-window-watch.py >/dev/null 2>&1; then nohup python3 /opt/aerodesk/x11-window-watch.py >> $WATCH_LOG_FILE 2>&1 < /dev/null & fi; nohup $targetCmd >> $WINE_LOG_FILE 2>&1 < /dev/null & echo \$! > $PID_FILE'"
            )
        }

        val startRes = provider.exec(runScript, timeoutMs = 12_000L)
        if (startRes.exitCode != 0) {
            val err = startRes.stderr.ifBlank { "chroot exec failed (exit ${startRes.exitCode})" }
            onOutput("[wine-x11] Launch error: $err")
            streamTailLogs(packDir, onOutput)
            return@withContext BackendLaunchResult(launched = false, message = "Start failed: $err")
        }

        running.set(true)
        // Brief startup poll (up to 6s) to stream initial Box64/Wine lines and catch immediate failures
        val hostLogFile = File(packDir, WINE_LOG_FILE.trimStart('/'))
        var emitted = 0
        for (i in 1..6) {
            delay(1_000L)
            if (hostLogFile.exists()) {
                val lines = runCatching { hostLogFile.readLines() }.getOrDefault(emptyList())
                if (lines.size > emitted) {
                    lines.drop(emitted).takeLast(8).forEach { onOutput("[wine] $it") }
                    emitted = lines.size
                }
            }
        }

        return@withContext BackendLaunchResult(
            launched = true,
            message = if (targetExe != null) {
                "Launched ${targetExe.substringAfterLast('/')} on native X11 (:0)"
            } else {
                "Launched Wine 10.0 on native X11 (:0)"
            },
            sessionId = "wine-x11-0"
        )
    }

    override suspend fun stop(): Boolean = withContext(Dispatchers.IO) {
        running.set(false)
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
            appendLine("if [ -f \"\$R$PID_FILE\" ]; then")
            appendLine("  PID=\$(cat \"\$R$PID_FILE\" 2>/dev/null || true)")
            appendLine("  if [ -n \"\$PID\" ]; then kill -TERM \"\$PID\" 2>/dev/null || true; sleep 1; kill -KILL \"\$PID\" 2>/dev/null || true; fi")
            appendLine("  rm -f \"\$R$PID_FILE\"")
            appendLine("fi")
            appendLine("for p in /proc/[0-9]*; do")
            appendLine("  rt=\$(readlink \"\$p/root\" 2>/dev/null || true)")
            appendLine("  if [ \"\$rt\" = \"\$R\" ]; then kill -TERM \"\${p#/proc/}\" 2>/dev/null || true; fi")
            appendLine("done")
            appendLine("sleep 1")
            appendLine("for p in /proc/[0-9]*; do")
            appendLine("  rt=\$(readlink \"\$p/root\" 2>/dev/null || true)")
            appendLine("  if [ \"\$rt\" = \"\$R\" ]; then kill -KILL \"\${p#/proc/}\" 2>/dev/null || true; fi")
            appendLine("done")
            appendLine("rm -f \"\$R/tmp/aerodesk-x11-windows.json\" \"\$R/tmp/aerodesk-x11-windows.json.tmp\" \"\$R/tmp/.X11-unix/aerodesk-x11-windows.json\" \"\$R/tmp/.X11-unix/aerodesk-x11-windows.json.tmp\" \"\$R$PID_FILE\"")
        }
        provider.exec(killScript, timeoutMs = 10_000L)
        // Also clear host-side stale window metadata mirror without ever touching live X0 socket
        runCatching {
            val ep = displayTransport.endpoint() as? WineDisplayEndpoint.NativeX11Socket
            if (ep != null) {
                File(ep.socketDir, "aerodesk-x11-windows.json").takeIf { it.exists() }?.delete()
                File(File(ep.socketDir, ".X11-unix"), "aerodesk-x11-windows.json").takeIf { it.exists() }?.delete()
            }
        }
        safeUnmountAll(provider, packDir, onOutput)
    }

    private suspend fun safeUnmountAll(
        provider: PrivilegeProvider,
        packDir: File,
        onOutput: (String) -> Unit
    ) {
        val rootPath = runCatching { packDir.canonicalPath }.getOrNull() ?: return
        if (!rootPath.contains("/runtime-packs/installed/")) return
        val targets = listOf("tmp/.X11-unix", "mnt/phone", "workspace", "dev/shm", "dev/pts", "dev", "sys", "proc")
        val umountScript = buildString {
            appendLine("R='${shQuote(rootPath)}'")
            for (rel in targets) {
                appendLine("MP=\"\$R/$rel\"")
                appendLine("if mountpoint -q \"\$MP\" 2>/dev/null; then umount \"\$MP\" 2>/dev/null || umount -l \"\$MP\" 2>/dev/null || true; fi")
            }
        }
        val res = provider.exec(umountScript, timeoutMs = 10_000L)
        if (res.exitCode == 0) {
            onOutput("[wine-x11] Unmounted Wine pack bind mounts cleanly.")
        }
    }

    suspend fun probeDiagnostics(): WineDiagnosticSnapshot = withContext(Dispatchers.IO) {
        val packDir = activePackDir ?: packManager.getInstalledPackDir(context, PACK_ID)
        val installed = packDir != null
        val ver = if (installed) packManager.getInstalledVersion(context, PACK_ID) ?: "unknown" else "Not installed"
        val icdOk = packDir != null && File(packDir, TURNIP_ICD_PATH.trimStart('/')).exists()
        val kgslOk = File("/dev/kgsl-3d0").exists()
        val logTail = readRecentLogs()

        val provider = providerResolver()
        if (!installed || provider.kind != PrivilegeKind.ROOT_SU || packDir == null) {
            return@withContext WineDiagnosticSnapshot(
                packInstalled = installed,
                installedVersion = ver,
                turnipIcdPresent = icdOk,
                kgslPresent = kgslOk,
                wineLogTail = logTail
            )
        }

        val rootPath = runCatching { packDir.canonicalPath }.getOrNull() ?: return@withContext WineDiagnosticSnapshot()
        val probeScript = buildString {
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("for m in proc dev dev/shm tmp/.X11-unix workspace mnt/phone; do")
            appendLine("  if mountpoint -q \"\$R/\$m\" 2>/dev/null; then echo \"MNT:\$m=1\"; else echo \"MNT:\$m=0\"; fi")
            appendLine("done")
            appendLine("if [ -f \"\$R/opt/aerodesk/wine/bin/wine\" ]; then")
            appendLine("  EM=\$(od -An -t u2 -j 18 -N 2 \"\$R/opt/aerodesk/wine/bin/wine\" 2>/dev/null | tr -d '[:space:]' || true)")
            appendLine("  if [ \"\$EM\" = \"62\" ]; then echo 'ARCH:x86-64'; elif [ \"\$EM\" = \"183\" ]; then echo 'ARCH:aarch64'; else echo \"ARCH:elf-\$EM\"; fi")
            appendLine("else echo 'ARCH:missing'; fi")
            appendLine("if [ -f \"\$R/tmp/aerodesk-x11-windows.json\" ]; then chmod 0644 \"\$R/tmp/aerodesk-x11-windows.json\" 2>/dev/null || true; fi")
            appendLine("if [ -x \"\$R/usr/local/bin/box64\" ]; then")
            appendLine("  BV=\$(chroot \"\$R\" /usr/bin/env -i PATH=/usr/local/bin:/usr/bin:/bin HOME=/root /usr/local/bin/box64 --version 2>&1 | grep -m1 -i 'Box64' || chroot \"\$R\" /usr/bin/env -i PATH=/usr/local/bin:/usr/bin:/bin HOME=/root /usr/local/bin/box64 --version 2>&1 | head -n1 || echo 'present')")
            appendLine("  echo \"BOX64:\$BV\"")
            appendLine("else echo 'BOX64:missing'; fi")
            appendLine("if [ -S \"\$R/tmp/.X11-unix/X0\" ]; then echo 'X11SOCK:1'; else echo 'X11SOCK:0'; fi")
        }
        val res = provider.exec(probeScript, timeoutMs = 8_000L)
        val mounts = linkedMapOf<String, Boolean>()
        var arch = "unknown"
        var box64 = "unknown"
        res.stdout.lineSequence().forEach { line ->
            when {
                line.startsWith("MNT:") -> {
                    val kv = line.removePrefix("MNT:").split("=", limit = 2)
                    if (kv.size == 2) mounts["/${kv[0]}"] = kv[1] == "1"
                }
                line.startsWith("ARCH:") -> arch = line.removePrefix("ARCH:").trim()
                line.startsWith("BOX64:") -> box64 = line.removePrefix("BOX64:").trim().ifBlank { "installed (no version output)" }
                line.startsWith("X11SOCK:") -> mounts["X11 X0 socket"] = line.removePrefix("X11SOCK:").trim() == "1"
            }
        }
        WineDiagnosticSnapshot(
            packInstalled = true,
            installedVersion = ver,
            wineBinaryArch = arch,
            box64Version = box64,
            turnipIcdPresent = icdOk,
            activeMounts = mounts,
            kgslPresent = kgslOk,
            wineLogTail = logTail
        )
    }

    fun readRecentLogs(): List<String> {
        val packDir = activePackDir ?: packManager.getInstalledPackDir(context, PACK_ID) ?: return emptyList()
        val f = File(packDir, WINE_LOG_FILE.trimStart('/'))
        if (!f.exists() || f.length() <= 0L) return emptyList()
        return runCatching { f.readLines().takeLast(60) }.getOrDefault(emptyList())
    }

    fun readWatchLogs(): List<String> {
        val packDir = activePackDir ?: packManager.getInstalledPackDir(context, PACK_ID) ?: return emptyList()
        val f = File(packDir, WATCH_LOG_FILE.trimStart('/'))
        if (!f.exists() || f.length() <= 0L) return emptyList()
        return runCatching { f.readLines().takeLast(40) }.getOrDefault(emptyList())
    }

    private fun streamTailLogs(packDir: File, onOutput: (String) -> Unit) {
        val f = File(packDir, WINE_LOG_FILE.trimStart('/'))
        if (f.exists() && f.length() > 0L) {
            runCatching { f.readLines().takeLast(14) }.getOrNull()?.forEach {
                onOutput("[wine] $it")
            }
        }
    }

    private fun shQuote(value: String): String = value.replace("'", "'\\''")

    companion object {
        const val PACK_ID = "pack-adreno-turnip-arm64"
        const val TURNIP_ICD_PATH = "/opt/aerodesk/packs/turnip/freedreno_icd.aarch64.json"
        private const val PID_FILE = "/tmp/aerodesk-wine.pid"
        private const val WINE_LOG_FILE = "/tmp/aerodesk-wine.log"
        private const val WATCH_LOG_FILE = "/tmp/aerodesk-x11-watch.log"
        private const val MIN_WINE_RAM_MB = 6500L

        private val ROOTLESS_WINDOW_WATCHER_PY = """
            #!/usr/bin/env python3
            # SPDX-License-Identifier: GPL-3.0-or-later
            # AeroDesk rootless X11 window metadata watcher (DISPLAY=:0)
            import json
            import os
            import re
            import subprocess
            import sys
            import time

            DISPLAY = os.environ.get("DISPLAY", ":0")
            OUT_FILE = "/tmp/aerodesk-x11-windows.json"
            TMP_FILE = "/tmp/aerodesk-x11-windows.json.tmp"
            LOG_FILE = "/tmp/aerodesk-x11-watch.log"

            def log_msg(msg):
                line = f"[x11-watch] {time.strftime('%H:%M:%S')} {msg}\n"
                try:
                    with open(LOG_FILE, "a", encoding="utf-8") as lf:
                        lf.write(line)
                        lf.flush()
                    os.chmod(LOG_FILE, 0o644)
                except Exception:
                    pass

            def run_cmd(args):
                try:
                    r = subprocess.run(args, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, timeout=2)
                    return r.stdout
                except Exception as e:
                    return ""

            def parse_props(win_id):
                out = run_cmd(["xprop", "-display", DISPLAY, "-id", win_id, "_NET_WM_NAME", "WM_NAME", "WM_CLASS", "_MOTIF_WM_HINTS", "_NET_WM_WINDOW_TYPE"])
                net_name = ""
                wm_name = ""
                wm_class = ""
                decorated = True
                wtype = "NORMAL"
                for line in out.splitlines():
                    if line.startswith("_NET_WM_NAME"):
                        m = re.search(r'=\s*"(.*)"', line)
                        if m and m.group(1) not in ("", "(has no name)"):
                            net_name = m.group(1)
                    elif line.startswith("WM_NAME"):
                        m = re.search(r'=\s*"(.*)"', line)
                        if m and m.group(1) not in ("", "(has no name)"):
                            wm_name = m.group(1)
                    elif line.startswith("WM_CLASS"):
                        parts = re.findall(r'"([^"]+)"', line)
                        if parts:
                            wm_class = parts[-1]
                    elif line.startswith("_NET_WM_WINDOW_TYPE"):
                        if "DIALOG" in line:
                            wtype = "DIALOG"
                    elif line.startswith("_MOTIF_WM_HINTS"):
                        nums = [int(n, 16) if n.startswith("0x") else int(n) for n in re.findall(r'(?:0x[0-9a-fA-F]+|\d+)', line.split("=", 1)[-1])]
                        if len(nums) >= 3 and (nums[0] & 0x2) and nums[2] == 0:
                            decorated = False
                title = net_name or wm_name or wm_class or "Windows App"
                return title, decorated, wtype

            def parse_wininfo(win_id):
                out = run_cmd(["xwininfo", "-display", DISPLAY, "-id", win_id])
                if "Map State: IsViewable" not in out:
                    return None
                ax = re.search(r'Absolute upper-left X:\s*(-?\d+)', out)
                ay = re.search(r'Absolute upper-left Y:\s*(-?\d+)', out)
                ww = re.search(r'Width:\s*(\d+)', out)
                hh = re.search(r'Height:\s*(\d+)', out)
                if not (ax and ay and ww and hh):
                    return None
                w = int(ww.group(1))
                h = int(hh.group(1))
                if w < 32 or h < 32:
                    return None
                return int(ax.group(1)), int(ay.group(1)), w, h

            def list_children(parent_arg):
                out = run_cmd(["xwininfo", "-display", DISPLAY] + parent_arg + ["-children"])
                ids = []
                in_children = False
                for line in out.splitlines():
                    if "child" in line and ":" in line:
                        in_children = True
                        continue
                    if not in_children:
                        continue
                    m = re.match(r'^\s*(0x[0-9a-fA-F]+)\b', line)
                    if m:
                        ids.append(m.group(1))
                return ids

            def collect_candidate_ids():
                top = list_children(["-root"])
                result = []
                seen_ids = set()
                for wid in top:
                    if wid not in seen_ids:
                        seen_ids.add(wid)
                        result.append(wid)
                    # Check 1 level deep in case a Wine container wraps a viewable child dialog
                    if parse_wininfo(wid) is None:
                        for cid in list_children(["-id", wid]):
                            if cid not in seen_ids:
                                seen_ids.add(cid)
                                result.append(cid)
                return result

            MIRROR_OUT = "/tmp/.X11-unix/aerodesk-x11-windows.json"
            MIRROR_TMP = "/tmp/.X11-unix/aerodesk-x11-windows.json.tmp"

            def write_atomic(path, tmp_path, payload):
                try:
                    with open(tmp_path, "w", encoding="utf-8") as f:
                        f.write(payload)
                    os.chmod(tmp_path, 0o644)
                    os.replace(tmp_path, path)
                except Exception:
                    pass

            def main():
                log_msg(f"started on {DISPLAY}")
                seen = set()
                while True:
                    try:
                        windows = []
                        current_ids = set()
                        for wid in collect_candidate_ids():
                            geom = parse_wininfo(wid)
                            if geom is None:
                                continue
                            x, y, w, h = geom
                            title, decorated, wtype = parse_props(wid)
                            current_ids.add(wid)
                            if wid not in seen:
                                log_msg(f"mapped {wid} \"{title}\" {w}x{h}+{x}+{y} decorated={decorated}")
                            windows.append({
                                "id": wid,
                                "title": title,
                                "x": x,
                                "y": y,
                                "width": w,
                                "height": h,
                                "decorated": decorated,
                                "windowType": wtype,
                            })
                        for gone in (seen - current_ids):
                            log_msg(f"unmapped {gone}")
                        seen = current_ids
                        payload = json.dumps({"windows": windows, "updatedAt": time.time()})
                        write_atomic(OUT_FILE, TMP_FILE, payload)
                        write_atomic(MIRROR_OUT, MIRROR_TMP, payload)
                    except Exception as exc:
                        log_msg(f"error: {exc}")
                    time.sleep(0.25)

            if __name__ == "__main__":
                main()
        """.trimIndent() + "\n"
    }
}
