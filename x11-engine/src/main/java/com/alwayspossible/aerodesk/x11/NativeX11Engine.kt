// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.x11

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.system.Os
import android.view.KeyEvent
import android.view.Surface
import com.termux.x11.CmdEntryPoint
import com.termux.x11.LorieView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileWriter
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class NativeX11Status(
    val libraryLoaded: Boolean = false,
    val serverRunning: Boolean = false,
    val socketBound: Boolean = false,
    val clientConnected: Boolean = false,
    val socketPath: String = "",
    val surfaceWidth: Int = 0,
    val surfaceHeight: Int = 0,
    val lastError: String? = null
)

/**
 * AeroDesk Option A Native Rootless X11 engine controller backed by real ARM64 libXlorie.so.
 * Hosts the X11 server on Unix domain socket X0 (DISPLAY=:0) with zero VNC/TCP overhead.
 *
 * Critical runtime invariants required by upstream libXlorie.so:
 * 1. CmdEntryPoint.start() MUST run on a thread with an active Android Looper (AChoreographer_getInstance).
 * 2. TMPDIR must point to a writable directory so $TMPDIR/.X11-unix/X0 can bind.
 * 3. XKB_CONFIG_ROOT must point to a valid xkb directory (e.g. <pack-rootfs>/usr/share/X11/xkb).
 * 4. LorieView must expose field `public MainActivity activity`.
 */
class NativeX11Engine(
    context: Context,
    private val onLog: (level: String, message: String) -> Unit = { _, _ -> }
) {
    private val appContext = context.applicationContext
    private val canonicalFilesDir: File = runCatching { appContext.filesDir.canonicalFile }.getOrDefault(appContext.filesDir)

    // TMPDIR passed to libXlorie so it creates <x11TmpDir>/.X11-unix/X0
    val x11TmpDir: File = File(canonicalFilesDir, "x11-socket")
    val x11UnixDir: File = File(x11TmpDir, ".X11-unix")
    val x11SocketFile: File = File(x11UnixDir, "X0")
    val nativeLogFile: File = File(File(canonicalFilesDir, "logs"), "xlorie-native.log")

    private val _status = MutableStateFlow(NativeX11Status(socketPath = x11SocketFile.absolutePath))
    val status: StateFlow<NativeX11Status> = _status.asStateFlow()

    private val started = AtomicBoolean(false)
    @Volatile
    private var surfaceReadyFlag = false
    @Volatile
    private var surfaceReadyLatch = CountDownLatch(1)
    private var looperThread: HandlerThread? = null
    private var looperHandler: Handler? = null
    private var logDrainThread: Thread? = null
    private var cmdEntryPoint: CmdEntryPoint? = null
    private var lorieView: LorieView? = null
    private var activeSurface: Surface? = null
    @Volatile
    private var preferredXkbRoot: String? = null

    private fun log(level: String, msg: String) {
        onLog(level, msg)
    }

    private fun appendNativeLog(line: String) {
        runCatching {
            nativeLogFile.parentFile?.mkdirs()
            FileWriter(nativeLogFile, true).use { fw ->
                fw.write(line)
                fw.write("\n")
                fw.flush()
            }
        }
    }

    private fun ensureLooperHandler(): Handler {
        val existing = looperHandler
        val existingThread = looperThread
        if (existing != null && existingThread != null && existingThread.isAlive) {
            return existing
        }
        val ht = HandlerThread("AeroDesk-X11-Looper").apply {
            isDaemon = true
            start()
        }
        val h = Handler(ht.looper)
        looperThread = ht
        looperHandler = h
        return h
    }

    fun setXkbConfigRoot(path: String?) {
        if (!path.isNullOrBlank()) {
            preferredXkbRoot = path
        }
    }

    fun ensureLibraryLoaded(): Boolean {
        if (nativeLibLoaded) {
            _status.update { it.copy(libraryLoaded = true) }
            return true
        }
        return synchronized(loadLock) {
            if (nativeLibLoaded) {
                _status.update { it.copy(libraryLoaded = true) }
                true
            } else {
                try {
                    System.loadLibrary("Xlorie")
                    nativeLibLoaded = true
                    nativeLoadError = null
                    _status.update { it.copy(libraryLoaded = true, lastError = null) }
                    log("INFO", "Loaded native ARM64 libXlorie.so successfully.")
                    true
                } catch (err: Throwable) {
                    val nativeDirPath = appContext.applicationInfo?.nativeLibraryDir
                    val dirListing = runCatching {
                        if (nativeDirPath.isNullOrBlank()) "nativeLibraryDir=null"
                        else {
                            val d = File(nativeDirPath)
                            val files = d.listFiles()?.joinToString(", ") { "${it.name} (${it.length()}B)" }
                                ?: "unreadable/empty"
                            "nativeLibraryDir=$nativeDirPath [$files]"
                        }
                    }.getOrDefault("nativeLibraryDir=error")
                    val msg = "libXlorie.so unavailable (${err::class.java.simpleName}: ${err.message ?: "unknown"}). $dirListing"
                    nativeLoadError = msg
                    _status.update { it.copy(libraryLoaded = false, lastError = msg) }
                    log("ERROR", msg)
                    false
                }
            }
        }
    }

    private fun resolveXkbConfigRoot(explicitRoot: String?): String? {
        val candidates = buildList {
            if (!explicitRoot.isNullOrBlank()) add(explicitRoot)
            if (!preferredXkbRoot.isNullOrBlank()) add(preferredXkbRoot!!)
            // Installed runtime packs bundle full Debian XKB data
            val installedBase = File(canonicalFilesDir, "runtime-packs/installed")
            add(File(installedBase, "pack-adreno-turnip-arm64/usr/share/X11/xkb").absolutePath)
            add(File(installedBase, "pack-linux-dev-arm64/usr/share/X11/xkb").absolutePath)
            add("/usr/share/X11/xkb")
            add("/usr/share/xkeyboard-config-2")
        }
        return candidates.firstOrNull { path ->
            val dir = File(path)
            dir.isDirectory && dir.canRead()
        }
    }

    fun prepareSocketDirectory(): Boolean {
        return runCatching {
            x11TmpDir.mkdirs()
            x11UnixDir.mkdirs()
            nativeLogFile.parentFile?.mkdirs()
            runCatching { Os.chmod(x11TmpDir.absolutePath, 0x1FF /* 0777 */) }
            runCatching { Os.chmod(x11UnixDir.absolutePath, 0x1FF /* 0777 */) }
            val lockFile = File(x11TmpDir, ".X0-lock")
            if (!started.get()) {
                if (x11SocketFile.exists()) x11SocketFile.delete()
                if (lockFile.exists()) lockFile.delete()
            }
            true
        }.getOrElse { err ->
            val msg = "Failed to prepare X11 socket dir: ${err.message}"
            _status.update { it.copy(lastError = msg) }
            log("ERROR", msg)
            false
        }
    }

    fun startServer(
        widthPx: Int = 1280,
        heightPx: Int = 720,
        xkbConfigRoot: String? = null
    ): Boolean {
        val safeW = widthPx.coerceAtLeast(1)
        val safeH = heightPx.coerceAtLeast(1)
        if (started.get() && x11SocketFile.exists()) {
            _status.update { it.copy(serverRunning = true, socketBound = true) }
            return true
        }
        if (!ensureLibraryLoaded()) return false
        if (!prepareSocketDirectory()) return false

        val resolvedXkb = resolveXkbConfigRoot(xkbConfigRoot)
        if (resolvedXkb == null) {
            val err = "XKB_CONFIG_ROOT not found (expected pack-adreno-turnip-arm64/usr/share/X11/xkb). Install or repair the Wine pack first."
            _status.update { it.copy(serverRunning = false, socketBound = false, lastError = err) }
            log("ERROR", err)
            appendNativeLog("ERROR: $err")
            return false
        }
        preferredXkbRoot = resolvedXkb

        val handler = ensureLooperHandler()
        val latch = CountDownLatch(1)
        val startOk = AtomicBoolean(false)

        handler.post {
            try {
                if (started.get() && x11SocketFile.exists()) {
                    startOk.set(true)
                    latch.countDown()
                    return@post
                }

                runCatching {
                    Os.setenv("TMPDIR", x11TmpDir.absolutePath, true)
                    Os.setenv("XDG_RUNTIME_DIR", x11TmpDir.absolutePath, true)
                    Os.setenv("DISPLAY", ":0", true)
                    Os.setenv("XKB_CONFIG_ROOT", resolvedXkb, true)
                }

                val entry = CmdEntryPoint(object : CmdEntryPoint.Listener {
                    override fun onConnectionKnock() {
                        handler.post { tryConnectClient() }
                    }

                    override fun onFatalError(message: String) {
                        log("ERROR", "X11 server fatal: $message")
                        appendNativeLog("FATAL: $message")
                        _status.update { it.copy(serverRunning = false, lastError = message) }
                    }
                })
                cmdEntryPoint = entry

                if (lorieView == null) {
                    lorieView = runCatching { LorieView() }.getOrElse { err ->
                        val msg = "LorieView init failed: ${err::class.java.simpleName}: ${err.message}"
                        log("ERROR", msg)
                        appendNativeLog("ERROR: $msg")
                        null
                    }
                }
                if (lorieView == null) {
                    latch.countDown()
                    return@post
                }

                appendNativeLog("=== Starting Xlorie :0 TMPDIR=${x11TmpDir.absolutePath} XKB=$resolvedXkb ===")
                log("INFO", "Starting native X11 server on ${x11SocketFile.absolutePath} (XKB=$resolvedXkb)...")

                // Must run on Looper thread for AChoreographer_getInstance()!
                // Upstream lorieStartServer spawns its own pthread for dix_main() and returns promptly.
                val ok = entry.start(arrayOf(":0", "-ac", "-nolisten", "tcp"))
                started.set(ok)
                startOk.set(ok)
                if (!ok) {
                    val errMsg = "CmdEntryPoint.start(:0) returned false (check xlorie-native.log / XKB_CONFIG_ROOT)."
                    log("ERROR", errMsg)
                    appendNativeLog("ERROR: $errMsg")
                    _status.update { it.copy(serverRunning = false, socketBound = false, lastError = errMsg) }
                } else {
                    startNativeLogDrain(entry)
                }
            } catch (err: Throwable) {
                val errMsg = "X11 start crashed: ${err::class.java.simpleName}: ${err.message}"
                log("ERROR", errMsg)
                appendNativeLog("CRASH: $errMsg")
                _status.update { it.copy(serverRunning = false, socketBound = false, lastError = errMsg) }
            } finally {
                latch.countDown()
            }
        }

        // Wait up to 4s for Looper startup call to finish
        runCatching { latch.await(4, TimeUnit.SECONDS) }
        if (!startOk.get()) return false

        // Wait up to 4s for X0 Unix domain socket to appear
        var bound = false
        for (attempt in 1..40) {
            if (x11SocketFile.exists()) {
                bound = true
                runCatching { Os.chmod(x11SocketFile.absolutePath, 0x1FF /* 0777 */) }
                break
            }
            try {
                Thread.sleep(100L)
            } catch (_: InterruptedException) {
                break
            }
        }

        _status.update {
            it.copy(
                serverRunning = bound,
                socketBound = bound,
                surfaceWidth = safeW,
                surfaceHeight = safeH,
                lastError = if (bound) null else "Timed out waiting for ${x11SocketFile.absolutePath}"
            )
        }

        if (bound) {
            log("INFO", "Native X11 socket X0 bound cleanly at ${x11SocketFile.absolutePath}")
            handler.post {
                tryConnectClient()
                activeSurface?.let { s ->
                    if (s.isValid) {
                        runCatching { cmdEntryPoint?.windowChanged(s) }
                        lorieView?.updateViewport(0, 0, safeW, safeH, safeW, safeH, 0)
                        lorieView?.notifyWindowChange(safeW, safeH, 60, "AeroDesk")
                    }
                }
            }
        } else {
            val msg = "Native X11 socket X0 did not appear at ${x11SocketFile.absolutePath}"
            log("ERROR", msg)
            appendNativeLog("ERROR: $msg")
        }
        return bound
    }

    private fun startNativeLogDrain(entry: CmdEntryPoint) {
        if (logDrainThread?.isAlive == true) return
        val pfd: ParcelFileDescriptor = runCatching { entry.logcatOutput }.getOrNull() ?: return
        logDrainThread = Thread({
            runCatching {
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                    BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { br ->
                        var count = 0
                        while (started.get() && count < 500) {
                            val line = br.readLine() ?: break
                            appendNativeLog(line)
                            if (line.contains("Fatal", true) || line.contains("error", true) || line.contains("abort", true)) {
                                log("ERROR", "[Xlorie] $line")
                            }
                            count++
                        }
                    }
                }
            }
        }, "AeroDesk-X11-LogDrain").apply {
            isDaemon = true
            start()
        }
    }

    private fun tryConnectClient() {
        val entry = cmdEntryPoint ?: return
        val lv = lorieView ?: return
        if (lv.nativePtr == 0L) return
        if (lv.isConnected) {
            _status.update { it.copy(clientConnected = true) }
            return
        }
        runCatching {
            val pfd: ParcelFileDescriptor? = entry.xConnection
            if (pfd != null) {
                lv.attachConnectionFd(pfd.detachFd())
                _status.update { it.copy(clientConnected = lv.isConnected) }
                log("INFO", "Connected LorieView client fd to native X11 server.")
            }
        }.onFailure { err ->
            log("ERROR", "Failed to attach X11 client fd: ${err.message}")
        }
    }

    fun waitForSurfaceReady(timeoutMs: Long = 3_000L): Boolean {
        val st = _status.value
        if (surfaceReadyFlag && st.surfaceWidth > 0 && st.surfaceHeight > 0 && activeSurface?.isValid == true) {
            return true
        }
        val latch = surfaceReadyLatch
        val ok = runCatching { latch.await(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        val after = _status.value
        if (ok && after.surfaceWidth > 0 && after.surfaceHeight > 0) {
            log("INFO", "[X11 Engine] Surface ready: ${after.surfaceWidth}x${after.surfaceHeight}")
            return true
        }
        log("WARN", "[X11 Engine] Surface wait timed out (${timeoutMs}ms), last known size=${after.surfaceWidth}x${after.surfaceHeight}")
        return false
    }

    fun attachSurface(surface: Surface, width: Int, height: Int) {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        if (!surface.isValid) return
        activeSurface = surface
        surfaceReadyFlag = true
        surfaceReadyLatch.countDown()
        _status.update { it.copy(surfaceWidth = safeW, surfaceHeight = safeH) }
        log("INFO", "[X11 Engine] Surface ready: ${safeW}x${safeH}")
        val h = ensureLooperHandler()
        h.post {
            if (!started.get()) {
                // Only start server automatically if XKB assets exist; otherwise Wine launch will trigger it explicitly
                if (resolveXkbConfigRoot(null) != null) {
                    Thread({ startServer(safeW, safeH) }, "AeroDesk-X11-Attach").start()
                }
                return@post
            }
            if (surface.isValid) {
                runCatching { cmdEntryPoint?.windowChanged(surface) }
                lorieView?.let { lv ->
                    if (lv.nativePtr != 0L) {
                        lv.updateViewport(0, 0, safeW, safeH, safeW, safeH, 0)
                        lv.notifyWindowChange(safeW, safeH, 60, "AeroDesk")
                    }
                }
                tryConnectClient()
            }
        }
    }

    fun updateSurfaceSize(width: Int, height: Int) {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        _status.update { it.copy(surfaceWidth = safeW, surfaceHeight = safeH) }
        lorieView?.let { lv ->
            if (lv.nativePtr != 0L) {
                lv.updateViewport(0, 0, safeW, safeH, safeW, safeH, 0)
                lv.notifyWindowChange(safeW, safeH, 60, "AeroDesk")
            }
        }
    }

    fun detachSurface() {
        activeSurface = null
        surfaceReadyFlag = false
        surfaceReadyLatch = CountDownLatch(1)
        runCatching { cmdEntryPoint?.windowChanged(null) }
    }

    fun sendMouseEvent(x: Float, y: Float, button: Int, down: Boolean, relative: Boolean = false) {
        val lv = lorieView ?: return
        if (lv.nativePtr == 0L) return
        lv.injectMouseEvent(x, y, button, down, relative)
    }

    fun sendKeyEvent(keyCode: Int, down: Boolean, scanCode: Int = 0) {
        val lv = lorieView ?: return
        if (lv.nativePtr == 0L) return
        lv.injectKeyEvent(scanCode, keyCode, down)
    }

    fun sendSpecialKey(keyCode: Int) {
        sendKeyEvent(keyCode, true)
        sendKeyEvent(keyCode, false)
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        val lv = lorieView ?: return
        if (lv.nativePtr == 0L) return
        lv.injectTextEvent(text.toByteArray(StandardCharsets.UTF_8))
    }

    fun sendAndroidKey(event: KeyEvent): Boolean {
        val lv = lorieView ?: return false
        if (lv.nativePtr == 0L) return false
        val down = event.action == KeyEvent.ACTION_DOWN
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return false
        return lv.injectKeyEvent(event.scanCode, event.keyCode, down)
    }

    fun readNativeLogTail(maxLines: Int = 40): List<String> {
        if (!nativeLogFile.exists() || !nativeLogFile.isFile) return emptyList()
        return runCatching {
            nativeLogFile.readLines().takeLast(maxLines)
        }.getOrDefault(emptyList())
    }

    fun stopServer() {
        started.set(false)
        detachSurface()
        val lv = lorieView
        lorieView = null
        val h = looperHandler
        if (lv != null && h != null) {
            h.post { runCatching { lv.destroy() } }
        } else {
            runCatching { lv?.destroy() }
        }
        cmdEntryPoint = null
        runCatching { logDrainThread?.interrupt() }
        logDrainThread = null
        runCatching {
            if (x11SocketFile.exists()) x11SocketFile.delete()
            File(x11TmpDir, ".X0-lock").takeIf { it.exists() }?.delete()
        }
        _status.update {
            it.copy(serverRunning = false, socketBound = false, clientConnected = false)
        }
        log("INFO", "Stopped native X11 server.")
    }

    companion object {
        private val loadLock = Any()
        @Volatile
        private var nativeLibLoaded: Boolean = false
        @Volatile
        var nativeLoadError: String? = null
            private set

        const val BUTTON_LEFT = 1
        const val BUTTON_MIDDLE = 2
        const val BUTTON_RIGHT = 3
        const val BUTTON_SCROLL = 4
    }
}
