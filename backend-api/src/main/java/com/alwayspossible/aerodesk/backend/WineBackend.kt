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

/**
 * Wine WoW64 + Box64 + DXVK + Mesa Turnip runtime backend.
 * Uses an Android-chroot-safe Xvfb/Openbox/x11vnc display pipeline
 * (with -noshm -noxdamage -listen 127.0.0.1 for GKI kernels without SYSVIPC)
 * exposed cleanly through [WineDisplayTransport] (loopback RFB 127.0.0.1:5900).
 */
class WineBackend(
    private val context: Context,
    val displayTransport: WineDisplayTransport = RfbLoopbackTransport(),
    private val providerResolver: () -> PrivilegeProvider = { StandardProvider() }
) : RuntimeBackend {

    override val id: String = "wine-desktop"
    override val displayName: String = "Wine Desktop (Box64 + DXVK)"
    override val description: String =
        "Windows compatibility desktop (Debian Trixie + Wine WoW64 + Box64 v0.4.4 + DXVK v3.2.1 + Turnip Vulkan) rendered natively via ${displayTransport.displayLabel}."

    private val packManager = PackManager()
    private val running = AtomicBoolean(false)
    private val launchCancelled = AtomicBoolean(false)
    @Volatile
    private var activePackDir: File? = null
    @Volatile
    private var preferredWidth: Int = 1280
    @Volatile
    private var preferredHeight: Int = 640

    fun updatePreferredResolution(width: Int, height: Int) {
        preferredWidth = (((width.coerceIn(640, 1920)) + 4) / 8 * 8)
        preferredHeight = (((height.coerceIn(480, 1080)) + 4) / 8 * 8)
    }

    fun readRecentLogs(): List<String> {
        val packDir = activePackDir ?: packManager.getInstalledPackDir(context, PACK_ID) ?: return emptyList()
        val out = mutableListOf<String>()
        listOf(
            "xvfb" to XVFB_LOG_FILE,
            "x11vnc" to X11VNC_LOG_FILE,
            "wine" to WINE_LOG_FILE
        ).forEach { (tag, rel) ->
            val f = File(packDir, rel.trimStart('/'))
            if (f.exists() && f.length() > 0L) {
                runCatching { f.readLines().takeLast(14) }.getOrNull()?.forEach { line ->
                    out.add("[$tag] $line")
                }
            }
        }
        return out
    }

    override fun supports(profile: DeviceProfile): Boolean {
        return profile.totalRamMb >= MIN_WINE_RAM_MB
    }

    override fun isRunning(): Boolean = running.get()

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
            "AERODESK_GPU_STACK" to gpuLayerPreview,
            "AERODESK_TRANSPORT" to displayTransport.displayLabel,
            "VK_ICD_FILENAMES" to vulkanIcdPreview,
            "BOX64_DYNAREC" to "1",
            "WINEARCH" to "win64",
            "WINEPREFIX" to "/workspace/.wineprefix",
            "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
            "AERODESK_PACK_DIR" to (installedPackDir?.absolutePath ?: "(not installed)")
        )

        val ready = supports(profile) && installedPackDir != null && entryScript != null
        val statusLabel = when {
            running.get() -> "Running (${displayTransport.displayLabel})"
            !supports(profile) -> "Low-RAM Advisory"
            installedPackDir != null && entryScript != null -> "Ready ($containerMode)"
            installedPackDir != null -> "Rootfs Incomplete"
            else -> "Pack Not Installed"
        }

        val summary = when {
            running.get() ->
                "Wine Desktop is live via ${displayTransport.displayLabel} ($containerMode, $gpuLayerPreview)."
            !supports(profile) ->
                "Device RAM (${profile.totalRamMb} MB) is below ${MIN_WINE_RAM_MB} MB; Linux Dev workspace is recommended."
            installedPackDir != null && entryScript != null && profile.privilegeMode != PrivilegeMode.ROOT_SU ->
                "Pack $targetPackId installed at ${installedPackDir.absolutePath}. Note: ROOT_SU is currently required for chroot Wine launch (PRoot support coming next)."
            installedPackDir != null && entryScript != null ->
                "Pack $targetPackId installed. Ready for native RFB rendering with $gpuLayerPreview, Box64 v0.4.4, and DXVK v3.2.1."
            installedPackDir != null ->
                "Pack directory found at ${installedPackDir.absolutePath}, but opt/aerodesk/start-wine.sh is missing."
            else ->
                "Download and verify '$PACK_ID' below in Runtime Pack Manager ($containerMode, $gpuLayerPreview, cap ${profile.ramCapMb} MB)."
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
        launchCancelled.set(false)
        val targetPackId = resolveTargetPackId(profile)
        val packDir = packManager.getInstalledPackDir(context, targetPackId)
        if (packDir == null) {
            val msg = "Wine pack '$PACK_ID' is not installed. Download it in Runtime Pack Manager first."
            onOutput("[wine-desktop] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val provider = providerResolver()
        if (provider.kind != PrivilegeKind.ROOT_SU) {
            val msg = "ROOT_SU is currently required for chroot Wine launch (until PRoot support is added)."
            onOutput("[wine-desktop] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val targetExe = command?.trim()?.takeIf { it.isNotEmpty() }
        activePackDir = packDir
        val rootPath = packDir.canonicalPath

        // Smart Run .exe on an already-live display transport (TCP 127.0.0.1:5900)
        if (displayTransport.isReady()) {
            running.set(true)
            if (targetExe == null) {
                onOutput("[wine-desktop] Reusing active display (${displayTransport.displayLabel})")
                return@withContext BackendLaunchResult(
                    launched = true,
                    message = "Wine Desktop active (${displayTransport.displayLabel})",
                    sessionId = "wine-rfb-5900"
                )
            }
            onOutput("[wine-desktop] Display already live (${displayTransport.displayLabel}). Launching .exe on DISPLAY=:0: $targetExe")
            val runExeScript = buildString {
                appendLine("set -e")
                appendLine("R='${shQuote(rootPath)}'")
                appendLine(
                    "chroot \"\$R\" /usr/bin/env -i " +
                        "HOME=/root " +
                        "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin " +
                        "DISPLAY=:0 " +
                        "WINEARCH=win64 " +
                        "WINEPREFIX=/workspace/.wineprefix " +
                        "WINEDEBUG=-all " +
                        "BOX64_DYNAREC=1 " +
                        "BOX64_NOBANNER=1 " +
                        "VK_ICD_FILENAMES=$TURNIP_ICD_PATH " +
                        "WINEDLLOVERRIDES='d3d9,d3d10core,d3d11,dxgi=n,b' " +
                        "AERODESK_RAM_CAP_MB=${profile.ramCapMb} " +
                        "sh -c '" +
                        "WB=\"\$(command -v wine64 || command -v wine || true)\"; " +
                        "if [ -z \"\$WB\" ]; then echo \"[wine-desktop] ERROR: wine binary missing\" >> $WINE_LOG_FILE; exit 1; fi; " +
                        "RUN_CMD=\"\$WB\"; " +
                        "if command -v box64 >/dev/null 2>&1; then EM=\"\$(od -An -t u2 -j 18 -N 2 \"\$WB\" 2>/dev/null | tr -d '[:space:]' || true)\"; if [ \"\$EM\" = \"62\" ]; then RUN_CMD=\"box64 \$WB\"; fi; fi; " +
                        "echo \"[wine-desktop] exec: \$RUN_CMD ${shQuote(targetExe)}\" >> $WINE_LOG_FILE; " +
                        "nohup \$RUN_CMD \"${shQuote(targetExe)}\" >> $WINE_LOG_FILE 2>&1 < /dev/null &" +
                        "'"
                )
            }
            val exeRes = provider.exec(runExeScript, timeoutMs = 12_000L)
            return@withContext if (exeRes.exitCode == 0) {
                onOutput("[wine-desktop] Started $targetExe on DISPLAY=:0")
                BackendLaunchResult(
                    launched = true,
                    message = "Running $targetExe",
                    sessionId = "wine-rfb-5900"
                )
            } else {
                val err = exeRes.stderr.ifBlank { "exit ${exeRes.exitCode}" }
                onOutput("[wine-desktop] Failed to launch $targetExe: $err")
                streamFailureLogs(packDir, onOutput)
                BackendLaunchResult(launched = false, message = "Failed to launch .exe: $err")
            }
        }

        val workspaceDir = File(context.filesDir, "desktop-fs").apply { mkdirs() }
        val phoneDir = File("/storage/emulated/0")
        val hasPhoneDir = phoneDir.exists() && phoneDir.isDirectory

        onOutput("[wine-desktop] Preparing Android-chroot mounts & native RFB launcher...")
        val mountAndRefreshScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("W='${shQuote(workspaceDir.canonicalPath)}'")
            appendLine("mkdir -p \"\$R/proc\" \"\$R/sys\" \"\$R/dev\" \"\$R/dev/pts\" \"\$R/dev/shm\" \"\$R/tmp\" \"\$R/tmp/.X11-unix\" \"\$R/workspace\" \"\$R/mnt/phone\" \"\$R/etc\" \"\$R/opt/aerodesk\"")
            appendLine("chmod 1777 \"\$R/tmp\" \"\$R/tmp/.X11-unix\" 2>/dev/null || true")
            appendLine("if [ ! -s \"\$R/etc/resolv.conf\" ]; then printf 'nameserver 1.1.1.1\\nnameserver 8.8.8.8\\n' > \"\$R/etc/resolv.conf\"; fi")
            appendLine("if ! grep -qsE '^127\\.0\\.0\\.1[[:space:]]+localhost' \"\$R/etc/hosts\" 2>/dev/null; then printf '127.0.0.1 localhost\\n::1 localhost ip6-localhost ip6-loopback\\n' >> \"\$R/etc/hosts\"; fi")
            appendLine("mountpoint -q \"\$R/proc\" || mount -t proc proc \"\$R/proc\"")
            appendLine("mountpoint -q \"\$R/sys\" || mount -t sysfs sysfs \"\$R/sys\"")
            appendLine("mountpoint -q \"\$R/dev\" || mount --bind /dev \"\$R/dev\"")
            appendLine("mountpoint -q \"\$R/dev/pts\" || mount --bind /dev/pts \"\$R/dev/pts\"")
            appendLine("mountpoint -q \"\$R/dev/shm\" || mount -t tmpfs -o mode=1777,size=256m tmpfs \"\$R/dev/shm\"")
            appendLine("chmod 1777 \"\$R/dev/shm\" 2>/dev/null || true")
            appendLine("mountpoint -q \"\$R/workspace\" || mount --bind \"\$W\" \"\$R/workspace\"")
            appendLine("mkdir -p \"\$R/workspace/.wineprefix\"")
            if (hasPhoneDir) {
                appendLine("if [ -d /storage/emulated/0 ]; then mountpoint -q \"\$R/mnt/phone\" || mount --bind /storage/emulated/0 \"\$R/mnt/phone\" 2>/dev/null || true; fi")
            }
            // Refresh Android-chroot-safe RFB-only launcher (no websockify / noVNC)
            appendLine("cat <<'AERODESK_START_WINE_EOF' > \"\$R/opt/aerodesk/start-wine.sh\"")
            append(buildStartWineScript())
            appendLine("AERODESK_START_WINE_EOF")
            appendLine("chmod 0755 \"\$R/opt/aerodesk/start-wine.sh\"")
        }

        val mountRes = provider.exec(mountAndRefreshScript, timeoutMs = 15_000L)
        if (mountRes.exitCode != 0) {
            val err = mountRes.stderr.ifBlank { "mount/setup failed (exit ${mountRes.exitCode})" }
            onOutput("[wine-desktop] Setup error: $err")
            running.set(false)
            safeUnmountAll(provider, packDir, onOutput)
            return@withContext BackendLaunchResult(launched = false, message = "Setup failed: $err")
        }

        val launchArg = if (targetExe != null) " '${shQuote(targetExe)}'" else ""
        onOutput("[wine-desktop] Starting Xvfb/Openbox/x11vnc + Wine${if (targetExe != null) " ($targetExe)" else ""}...")
        val startScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("rm -f \"\$R$WINE_LOG_FILE\" \"\$R$XVFB_LOG_FILE\" \"\$R$OPENBOX_LOG_FILE\" \"\$R$X11VNC_LOG_FILE\" \"\$R$PID_FILE\"")
            appendLine(
                "chroot \"\$R\" /usr/bin/env -i " +
                    "HOME=/root " +
                    "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin " +
                    "TERM=xterm-256color " +
                    "WINEARCH=win64 " +
                    "WINEPREFIX=/workspace/.wineprefix " +
                    "WINEDEBUG=-all " +
                    "BOX64_DYNAREC=1 " +
                    "BOX64_NOBANNER=1 " +
                    "VK_ICD_FILENAMES=$TURNIP_ICD_PATH " +
                    "AERODESK_RAM_CAP_MB=${profile.ramCapMb} " +
                    "AERODESK_FB_RES=${preferredWidth}x${preferredHeight}x24 " +
                    "sh -c 'nohup /opt/aerodesk/start-wine.sh$launchArg > $WINE_LOG_FILE 2>&1 < /dev/null & echo \$! > $PID_FILE'"
            )
        }

        val startRes = provider.exec(startScript, timeoutMs = 12_000L)
        if (startRes.exitCode != 0) {
            val err = startRes.stderr.ifBlank { "chroot start failed (exit ${startRes.exitCode})" }
            onOutput("[wine-desktop] Launch error: $err")
            running.set(false)
            streamFailureLogs(packDir, onOutput)
            safeUnmountAll(provider, packDir, onOutput)
            return@withContext BackendLaunchResult(launched = false, message = "Start failed: $err")
        }

        val hostLogFile = File(packDir, WINE_LOG_FILE.trimStart('/'))
        var lastLogLines = 0

        // Poll ONLY the configured display transport (TCP 127.0.0.1:5900)
        for (attempt in 1..45) {
            if (launchCancelled.get()) {
                running.set(false)
                return@withContext BackendLaunchResult(launched = false, message = "Wine Desktop launch cancelled.")
            }
            if (hostLogFile.exists()) {
                val lines = runCatching { hostLogFile.readLines() }.getOrDefault(emptyList())
                if (lines.size > lastLogLines) {
                    lines.drop(lastLogLines).takeLast(10).forEach { onOutput("[wine] $it") }
                    lastLogLines = lines.size
                }
            }
            if (displayTransport.isReady()) {
                running.set(true)
                onOutput("[wine-desktop] Display ready (${displayTransport.displayLabel}, ${attempt}s)")
                return@withContext BackendLaunchResult(
                    launched = true,
                    message = if (targetExe != null) {
                        "Running $targetExe (${displayTransport.displayLabel})"
                    } else {
                        "Wine Desktop ready (${displayTransport.displayLabel})"
                    },
                    sessionId = "wine-rfb-5900"
                )
            }
            delay(1_000L)
        }

        if (displayTransport.isReady()) {
            running.set(true)
            return@withContext BackendLaunchResult(
                launched = true,
                message = "Wine Desktop ready (${displayTransport.displayLabel})",
                sessionId = "wine-rfb-5900"
            )
        }

        running.set(false)
        onOutput("[wine-desktop] Timeout after 45s — ${displayTransport.displayLabel} unreachable.")
        streamFailureLogs(packDir, onOutput)
        return@withContext BackendLaunchResult(
            launched = false,
            message = "Wine display (${displayTransport.displayLabel}) did not respond within 45s. Check Live Backend Log."
        )
    }

    override suspend fun stop(): Boolean = withContext(Dispatchers.IO) {
        launchCancelled.set(true)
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
        launchCancelled.set(true)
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
            appendLine("  if [ \"\$rt\" = \"\$R\" ]; then")
            appendLine("    pid=\${p#/proc/}")
            appendLine("    kill -TERM \"\$pid\" 2>/dev/null || true")
            appendLine("  fi")
            appendLine("done")
            appendLine("sleep 1")
            appendLine("for p in /proc/[0-9]*; do")
            appendLine("  rt=\$(readlink \"\$p/root\" 2>/dev/null || true)")
            appendLine("  if [ \"\$rt\" = \"\$R\" ]; then")
            appendLine("    pid=\${p#/proc/}")
            appendLine("    kill -KILL \"\$pid\" 2>/dev/null || true")
            appendLine("  fi")
            appendLine("done")
            appendLine("pkill -f 'x11vnc.*-rfbport 5900' 2>/dev/null || true")
            appendLine("pkill -f 'Xvfb :0' 2>/dev/null || true")
            appendLine("pkill -f 'wineserver' 2>/dev/null || true")
            appendLine("rm -f \"\$R/tmp/.X0-lock\" \"\$R/tmp/.X11-unix/X0\" \"\$R$PID_FILE\"")
        }
        provider.exec(killScript, timeoutMs = 10_000L)
        safeUnmountAll(provider, packDir, onOutput)
    }

    private suspend fun safeUnmountAll(
        provider: PrivilegeProvider,
        packDir: File,
        onOutput: (String) -> Unit
    ) {
        val rootPath = runCatching { packDir.canonicalPath }.getOrNull() ?: return
        if (!rootPath.contains("/runtime-packs/installed/")) return
        val targets = listOf("mnt/phone", "workspace", "dev/shm", "dev/pts", "dev", "sys", "proc")
        val umountScript = buildString {
            appendLine("R='${shQuote(rootPath)}'")
            for (rel in targets) {
                appendLine("MP=\"\$R/$rel\"")
                appendLine("if mountpoint -q \"\$MP\" 2>/dev/null; then umount \"\$MP\" 2>/dev/null || umount -l \"\$MP\" 2>/dev/null || true; fi")
            }
        }
        val res = provider.exec(umountScript, timeoutMs = 10_000L)
        if (res.exitCode == 0) {
            onOutput("[wine-desktop] Unmounted Wine pack bind mounts cleanly.")
        }
    }

    private fun streamFailureLogs(packDir: File, onOutput: (String) -> Unit) {
        val logs = listOf(
            "xvfb" to XVFB_LOG_FILE,
            "x11vnc" to X11VNC_LOG_FILE,
            "wine" to WINE_LOG_FILE
        )
        logs.forEach { (tag, pathInRoot) ->
            val file = File(packDir, pathInRoot.trimStart('/'))
            if (file.exists() && file.length() > 0L) {
                val tail = runCatching { file.readLines().takeLast(12) }.getOrDefault(emptyList())
                if (tail.isNotEmpty()) {
                    onOutput("[wine-desktop] --- tail $pathInRoot ---")
                    tail.forEach { onOutput("[$tag] $it") }
                }
            } else {
                onOutput("[wine-desktop] ($pathInRoot empty or missing)")
            }
        }
    }

    private fun shQuote(value: String): String = value.replace("'", "'\\''")

    /**
     * Generates an Android-GKI-safe launcher script using ONLY Xvfb :0,
     * minimal borderless Openbox, x11vnc (-noshm -noxdamage -listen 127.0.0.1 -ncache 0),
     * and Wine/Box64 — zero websockify and zero noVNC.
     */
    private fun buildStartWineScript(): String = """
#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# AeroDesk Android-chroot-safe Wine + Adreno Turnip + Box64 + DXVK RFB launcher
# Powered by Always Possible

set -uo pipefail

mkdir -p /tmp /tmp/.X11-unix /dev/shm /etc
chmod 1777 /tmp /tmp/.X11-unix /dev/shm 2>/dev/null || true

export HOME="${'$'}{HOME:-/root}"
mkdir -p "${'$'}HOME"

export WINEPREFIX="${'$'}{WINEPREFIX:-/workspace/.wineprefix}"
export WINEARCH=win64
export WINEDEBUG=-all
export BOX64_DYNAREC=1
export BOX64_NOBANNER=1
export VK_ICD_FILENAMES=/opt/aerodesk/packs/turnip/freedreno_icd.aarch64.json
export WINEDLLOVERRIDES="${'$'}{WINEDLLOVERRIDES:-d3d9,d3d10core,d3d11,dxgi=n,b}"
export DISPLAY=:0

if [ ! -s /etc/resolv.conf ]; then
  printf 'nameserver 1.1.1.1\nnameserver 8.8.8.8\n' > /etc/resolv.conf 2>/dev/null || true
fi
if ! grep -qsE '^127\.0\.0\.1[[:space:]]+localhost' /etc/hosts 2>/dev/null; then
  printf '127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n' >> /etc/hosts 2>/dev/null || true
fi

mkdir -p "${'$'}WINEPREFIX" "${'$'}(dirname "${'$'}WINEPREFIX")"

is_x11_live() {
  if command -v xdpyinfo >/dev/null 2>&1; then
    xdpyinfo -display :0 >/dev/null 2>&1
    return ${'$'}?
  fi
  python3 -c '
import socket, sys
s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
s.settimeout(0.5)
try:
    s.connect("/tmp/.X11-unix/X0")
    sys.exit(0)
except Exception:
    sys.exit(1)
finally:
    s.close()
' >/dev/null 2>&1
}

is_tcp_open() {
  local port="${'$'}1"
  python3 -c "
import socket, sys
try:
    with socket.create_connection(('127.0.0.1', int('${'$'}port')), 0.5):
        sys.exit(0)
except Exception:
    sys.exit(1)
" >/dev/null 2>&1
}

STARTED_PIDS=()
cleanup() {
  local pid
  for pid in "${'$'}{STARTED_PIDS[@]:-}"; do
    kill "${'$'}pid" >/dev/null 2>&1 || true
  done
}
trap cleanup EXIT INT TERM

# 1. Start Xvfb :0 only if no live X11 server answers on :0
if is_x11_live; then
  echo "[wine-desktop] reusing live X11 display :0"
else
  echo "[wine-desktop] clearing stale X0 lock/socket and starting Xvfb :0 (${'$'}{AERODESK_FB_RES:-1280x640x24})..."
  rm -f /tmp/.X0-lock /tmp/.X11-unix/X0
  Xvfb :0 -screen 0 "${'$'}{AERODESK_FB_RES:-1280x640x24}" -ac -nolisten tcp -noreset >/tmp/aerodesk-xvfb.log 2>&1 &
  STARTED_PIDS+=("${'$'}!")
  for _ in ${'$'}(seq 1 40); do
    is_x11_live && break
    sleep 0.25
  done
  if ! is_x11_live; then
    echo "[wine-desktop] ERROR: Xvfb failed to become ready on :0"
    tail -n 15 /tmp/aerodesk-xvfb.log 2>/dev/null || true
    exit 1
  fi
  echo "[wine-desktop] Xvfb :0 ready"
fi

# 2. Start minimal Openbox window manager if not running
if ! pgrep -x openbox >/dev/null 2>&1; then
  openbox >/tmp/aerodesk-openbox.log 2>&1 &
  STARTED_PIDS+=("${'$'}!")
fi

# 3. Start x11vnc directly for NativeRfbView (Android GKI-safe flags)
if is_tcp_open 5900; then
  echo "[wine-desktop] reusing live x11vnc on 127.0.0.1:5900"
else
  echo "[wine-desktop] starting x11vnc on 127.0.0.1:5900 (-noshm -noxdamage)..."
  x11vnc -display :0 -listen 127.0.0.1 -rfbport 5900 -noshm -noxdamage -nopw -forever -shared -ncache 0 >/tmp/aerodesk-x11vnc.log 2>&1 &
  STARTED_PIDS+=("${'$'}!")
  for _ in ${'$'}(seq 1 40); do
    is_tcp_open 5900 && break
    sleep 0.25
  done
  if ! is_tcp_open 5900; then
    echo "[wine-desktop] ERROR: x11vnc failed to listen on 127.0.0.1:5900"
    tail -n 15 /tmp/aerodesk-x11vnc.log 2>/dev/null || true
    exit 1
  fi
  echo "[wine-desktop] x11vnc ready on 127.0.0.1:5900"
fi

# 4. Locate Wine binary (native ARM64 WoW64 vs x86_64 via box64)
WINE_BIN="${'$'}(command -v wine64 || command -v wine || true)"
if [ -z "${'$'}WINE_BIN" ]; then
  echo "[wine-desktop] ERROR: wine64/wine binary not found"
  exit 1
fi
USE_BOX64=0
if command -v box64 >/dev/null 2>&1; then
  EM="${'$'}(od -An -t u2 -j 18 -N 2 "${'$'}WINE_BIN" 2>/dev/null | tr -d '[:space:]' || true)"
  if [ "${'$'}EM" = "62" ]; then
    USE_BOX64=1
  fi
fi
if [ "${'$'}USE_BOX64" -eq 1 ]; then
  echo "[wine-desktop] Wine mode: box64 ${'$'}WINE_BIN"
  run_wine() { box64 "${'$'}WINE_BIN" "${'$'}@"; }
else
  echo "[wine-desktop] Wine mode: native ${'$'}WINE_BIN (box64=${'$'}(command -v box64 || echo none))"
  run_wine() { "${'$'}WINE_BIN" "${'$'}@"; }
fi

# 5. Initialize WINEPREFIX once and stage DXVK DLLs non-destructively
MARKER="${'$'}WINEPREFIX/.aerodesk_dxvk_staged"
if [ ! -f "${'$'}WINEPREFIX/system.reg" ]; then
  echo "[wine-desktop] initializing Wine prefix at ${'$'}WINEPREFIX..."
  run_wine wineboot --init >>/tmp/aerodesk-wine.log 2>&1 || true
fi

if [ ! -f "${'$'}MARKER" ] && [ -d /opt/aerodesk/dxvk ]; then
  echo "[wine-desktop] staging DXVK DLLs into ${'$'}WINEPREFIX..."
  mkdir -p "${'$'}WINEPREFIX/drive_c/windows/system32" "${'$'}WINEPREFIX/drive_c/windows/syswow64"
  ls /opt/aerodesk/dxvk/x64/*.dll >/dev/null 2>&1 && cp -f /opt/aerodesk/dxvk/x64/*.dll "${'$'}WINEPREFIX/drive_c/windows/system32/"
  ls /opt/aerodesk/dxvk/x32/*.dll >/dev/null 2>&1 && cp -f /opt/aerodesk/dxvk/x32/*.dll "${'$'}WINEPREFIX/drive_c/windows/syswow64/"
  date -u +"%Y-%m-%dT%H:%M:%SZ" > "${'$'}MARKER"
fi

echo "[wine-desktop] ready (DISPLAY=:0, VNC=127.0.0.1:5900, WINEPREFIX=${'$'}WINEPREFIX)"

if [ "${'$'}#" -gt 0 ]; then
  echo "[wine-desktop] launching target: ${'$'}*"
  run_wine "${'$'}@" &
else
  echo "[wine-desktop] launching winecfg desktop shell"
  run_wine winecfg &
fi

if [ "${'$'}{#STARTED_PIDS[@]}" -gt 0 ]; then
  wait "${'$'}{STARTED_PIDS[0]}"
fi
""".trimIndent() + "\n"

    companion object {
        const val PACK_ID = "pack-adreno-turnip-arm64"
        const val TURNIP_ICD_PATH = "/opt/aerodesk/packs/turnip/freedreno_icd.aarch64.json"
        const val RFB_HOST = "127.0.0.1"
        const val RFB_PORT = 5900
        private const val PID_FILE = "/tmp/aerodesk-wine.pid"
        private const val WINE_LOG_FILE = "/tmp/aerodesk-wine.log"
        private const val XVFB_LOG_FILE = "/tmp/aerodesk-xvfb.log"
        private const val OPENBOX_LOG_FILE = "/tmp/aerodesk-openbox.log"
        private const val X11VNC_LOG_FILE = "/tmp/aerodesk-x11vnc.log"
        private const val MIN_WINE_RAM_MB = 6500L
    }
}
