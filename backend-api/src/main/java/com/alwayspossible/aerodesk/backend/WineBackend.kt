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
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Wine WoW64 + Box64 + DXVK + Mesa Turnip runtime backend.
 * Uses a safe chroot mount/unmount lifecycle on ROOT_SU devices and exposes the
 * headless Xvfb/Openbox/x11vnc/noVNC desktop strictly on loopback 127.0.0.1:6080.
 */
class WineBackend(
    private val context: Context,
    private val providerResolver: () -> PrivilegeProvider = { StandardProvider() }
) : RuntimeBackend {

    override val id: String = "wine-desktop"
    override val displayName: String = "Wine Desktop (Box64 + DXVK)"
    override val description: String =
        "Windows compatibility desktop (Debian Trixie + Wine WoW64 + Box64 v0.4.4 + DXVK v3.2.1 + Turnip Vulkan) streamed on 127.0.0.1:6080."

    private val packManager = PackManager()
    private val running = AtomicBoolean(false)
    @Volatile
    private var activePackDir: File? = null
    @Volatile
    var activeServiceUrl: String = DEFAULT_NOVNC_URL
        private set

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
        val novncUrl = resolveNoVncUrl(installedPackDir)
        activeServiceUrl = novncUrl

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
            "VK_ICD_FILENAMES" to vulkanIcdPreview,
            "BOX64_DYNAREC" to "1",
            "WINEARCH" to "win64",
            "WINEPREFIX" to "/workspace/.wineprefix",
            "AERODESK_RAM_CAP_MB" to profile.ramCapMb.toString(),
            "AERODESK_NOVNC_URL" to novncUrl,
            "AERODESK_PACK_DIR" to (installedPackDir?.absolutePath ?: "(not installed)")
        )

        val ready = supports(profile) && installedPackDir != null && entryScript != null
        val statusLabel = when {
            running.get() -> "Running (127.0.0.1:6080)"
            !supports(profile) -> "Low-RAM Advisory"
            installedPackDir != null && entryScript != null -> "Ready ($containerMode)"
            installedPackDir != null -> "Rootfs Incomplete"
            else -> "Pack Not Installed"
        }

        val summary = when {
            running.get() ->
                "Wine Desktop is live on $novncUrl ($containerMode, $gpuLayerPreview). Tap Open Display, Run .exe, or Stop Wine."
            !supports(profile) ->
                "Device RAM (${profile.totalRamMb} MB) is below ${MIN_WINE_RAM_MB} MB; Linux Dev workspace is recommended."
            installedPackDir != null && entryScript != null && profile.privilegeMode != PrivilegeMode.ROOT_SU ->
                "Pack $targetPackId installed at ${installedPackDir.absolutePath}. Note: ROOT_SU is currently required for chroot Wine launch (PRoot support coming next)."
            installedPackDir != null && entryScript != null ->
                "Pack $targetPackId installed at ${installedPackDir.absolutePath}. Ready with $gpuLayerPreview, Box64 v0.4.4, and DXVK v3.2.1."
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
        val targetPackId = resolveTargetPackId(profile)
        val packDir = packManager.getInstalledPackDir(context, targetPackId)
        if (packDir == null) {
            val msg = "Wine pack '$PACK_ID' is not installed. Download it in Runtime Pack Manager first."
            onOutput("[wine-desktop] $msg")
            return@withContext BackendLaunchResult(launched = false, message = msg)
        }

        val entryScript = File(packDir, "opt/aerodesk/start-wine.sh")
        if (!entryScript.exists() || !entryScript.isFile) {
            val msg = "Pack '$targetPackId' is missing opt/aerodesk/start-wine.sh in ${packDir.absolutePath}."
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
        val novncUrl = resolveNoVncUrl(packDir)
        activeServiceUrl = novncUrl
        activePackDir = packDir
        val rootPath = packDir.canonicalPath

        // If Wine Desktop is already running on :6080 and a target .exe is passed, launch it on the existing DISPLAY=:0
        if (running.get() && targetExe != null && isHttpReady(NOVNC_BASE_URL)) {
            onOutput("[wine-desktop] Launching .exe on active Wine Desktop: $targetExe")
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
                        "sh -c 'nohup wine64 \"${shQuote(targetExe)}\" >> $LOG_FILE 2>&1 < /dev/null &'"
                )
            }
            val exeRes = provider.exec(runExeScript, timeoutMs = 12_000L)
            return@withContext if (exeRes.exitCode == 0) {
                onOutput("[wine-desktop] Started $targetExe on $novncUrl")
                BackendLaunchResult(
                    launched = true,
                    message = "Running $targetExe on Wine Desktop",
                    sessionId = "wine-6080",
                    serviceUrl = novncUrl
                )
            } else {
                val err = exeRes.stderr.ifBlank { "exit ${exeRes.exitCode}" }
                onOutput("[wine-desktop] Failed to launch $targetExe: $err")
                BackendLaunchResult(launched = false, message = "Failed to launch .exe: $err")
            }
        }

        val workspaceDir = File(context.filesDir, "desktop-fs").apply { mkdirs() }
        val phoneDir = File("/storage/emulated/0")
        val hasPhoneDir = phoneDir.exists() && phoneDir.isDirectory

        onOutput("[wine-desktop] Preparing chroot mounts for $rootPath...")
        val mountScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("W='${shQuote(workspaceDir.canonicalPath)}'")
            appendLine("mkdir -p \"\$R/proc\" \"\$R/sys\" \"\$R/dev\" \"\$R/dev/pts\" \"\$R/dev/shm\" \"\$R/tmp\" \"\$R/workspace\" \"\$R/mnt/phone\" \"\$R/etc\"")
            appendLine("chmod 1777 \"\$R/tmp\" 2>/dev/null || true")
            appendLine("if [ ! -s \"\$R/etc/resolv.conf\" ]; then printf 'nameserver 1.1.1.1\\nnameserver 8.8.8.8\\n' > \"\$R/etc/resolv.conf\"; fi")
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
        }

        val mountRes = provider.exec(mountScript, timeoutMs = 15_000L)
        if (mountRes.exitCode != 0) {
            val err = mountRes.stderr.ifBlank { "mount failed (exit ${mountRes.exitCode})" }
            onOutput("[wine-desktop] Mount error: $err")
            safeUnmountAll(provider, packDir, onOutput)
            return@withContext BackendLaunchResult(launched = false, message = "Mount failed: $err")
        }

        val launchArg = if (targetExe != null) " '${shQuote(targetExe)}'" else ""
        onOutput("[wine-desktop] Starting /opt/aerodesk/start-wine.sh${if (targetExe != null) " ($targetExe)" else ""}...")
        val startScript = buildString {
            appendLine("set -e")
            appendLine("R='${shQuote(rootPath)}'")
            appendLine("rm -f \"\$R$LOG_FILE\" \"\$R$PID_FILE\"")
            appendLine("chmod 0755 \"\$R/opt/aerodesk/start-wine.sh\" 2>/dev/null || true")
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
                    "sh -c 'nohup /opt/aerodesk/start-wine.sh$launchArg > $LOG_FILE 2>&1 < /dev/null & echo \$! > $PID_FILE'"
            )
        }

        val startRes = provider.exec(startScript, timeoutMs = 12_000L)
        if (startRes.exitCode != 0) {
            val err = startRes.stderr.ifBlank { "chroot start failed (exit ${startRes.exitCode})" }
            onOutput("[wine-desktop] Launch error: $err")
            safeUnmountAll(provider, packDir, onOutput)
            return@withContext BackendLaunchResult(launched = false, message = "Start failed: $err")
        }

        running.set(true)
        val hostLogFile = File(packDir, LOG_FILE.trimStart('/'))
        var lastLogLines = 0

        // Poll http://127.0.0.1:6080 up to 45s to allow first-time wineboot --init + DXVK staging
        for (attempt in 1..45) {
            if (!running.get()) break
            if (hostLogFile.exists()) {
                val lines = runCatching { hostLogFile.readLines() }.getOrDefault(emptyList())
                if (lines.size > lastLogLines) {
                    lines.drop(lastLogLines).takeLast(8).forEach { onOutput("[wine] $it") }
                    lastLogLines = lines.size
                }
            }
            if (isHttpReady(NOVNC_BASE_URL)) {
                onOutput("[wine-desktop] noVNC display ready on $novncUrl (${attempt}s)")
                return@withContext BackendLaunchResult(
                    launched = true,
                    message = if (targetExe != null) {
                        "Wine Desktop listening on $novncUrl (running $targetExe)"
                    } else {
                        "Wine Desktop listening on $novncUrl"
                    },
                    sessionId = "wine-6080",
                    serviceUrl = novncUrl
                )
            }
            delay(1_000L)
        }

        if (isHttpReady(NOVNC_BASE_URL)) {
            return@withContext BackendLaunchResult(
                launched = true,
                message = "Wine Desktop listening on $novncUrl",
                sessionId = "wine-6080",
                serviceUrl = novncUrl
            )
        }

        onOutput("[wine-desktop] Timed out waiting for $NOVNC_BASE_URL after 45s. Check logs above or tap Stop Wine.")
        return@withContext BackendLaunchResult(
            launched = false,
            message = "Wine Desktop started in chroot but noVNC did not respond on $NOVNC_BASE_URL within 45s."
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
            // Terminate strictly processes whose rootfs matches this pack directory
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
            appendLine("pkill -f 'websockify.*127.0.0.1:6080' 2>/dev/null || true")
            appendLine("pkill -f 'x11vnc.*-rfbport 5900' 2>/dev/null || true")
            appendLine("pkill -f 'Xvfb :0' 2>/dev/null || true")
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

    private fun resolveNoVncUrl(packDir: File?): String {
        if (packDir != null) {
            if (File(packDir, "usr/share/novnc/vnc.html").exists()) {
                return DEFAULT_NOVNC_URL
            }
            if (File(packDir, "usr/share/novnc/vnc_lite.html").exists()) {
                return LITE_NOVNC_URL
            }
        }
        return FALLBACK_NOVNC_URL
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

    private fun shQuote(value: String): String = value.replace("'", "'\\''")

    companion object {
        const val PACK_ID = "pack-adreno-turnip-arm64"
        const val TURNIP_ICD_PATH = "/opt/aerodesk/packs/turnip/freedreno_icd.aarch64.json"
        const val NOVNC_BASE_URL = "http://127.0.0.1:6080/"
        const val DEFAULT_NOVNC_URL =
            "http://127.0.0.1:6080/vnc.html?autoconnect=true&resize=scale&reconnect=true"
        const val LITE_NOVNC_URL =
            "http://127.0.0.1:6080/vnc_lite.html?autoconnect=true&scale=true&reconnect=true"
        const val FALLBACK_NOVNC_URL = "http://127.0.0.1:6080/"
        private const val PID_FILE = "/tmp/aerodesk-wine.pid"
        private const val LOG_FILE = "/tmp/aerodesk-wine.log"
        private const val MIN_WINE_RAM_MB = 6500L
    }
}
