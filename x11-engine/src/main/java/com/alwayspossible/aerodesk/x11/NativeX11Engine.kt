// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.x11

import android.content.Context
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
import java.io.File
import java.nio.charset.StandardCharsets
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
 */
class NativeX11Engine(
    context: Context,
    private val onLog: (level: String, message: String) -> Unit = { _, _ -> }
) {
    private val appContext = context.applicationContext

    // TMPDIR passed to libXlorie so it creates <x11TmpDir>/.X11-unix/X0
    val x11TmpDir: File = File(appContext.filesDir, "x11-socket")
    val x11UnixDir: File = File(x11TmpDir, ".X11-unix")
    val x11SocketFile: File = File(x11UnixDir, "X0")

    private val _status = MutableStateFlow(NativeX11Status(socketPath = x11SocketFile.absolutePath))
    val status: StateFlow<NativeX11Status> = _status.asStateFlow()

    private val started = AtomicBoolean(false)
    private var cmdEntryPoint: CmdEntryPoint? = null
    private var lorieView: LorieView? = null
    private var serverThread: Thread? = null
    private var activeSurface: Surface? = null

    private fun log(level: String, msg: String) {
        onLog(level, msg)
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

    fun prepareSocketDirectory(): Boolean {
        return runCatching {
            x11TmpDir.mkdirs()
            x11UnixDir.mkdirs()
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

    fun startServer(widthPx: Int = 1280, heightPx: Int = 720): Boolean {
        if (started.get() && x11SocketFile.exists()) {
            _status.update { it.copy(serverRunning = true, socketBound = true) }
            return true
        }
        if (!ensureLibraryLoaded()) return false
        if (!prepareSocketDirectory()) return false

        started.set(true)
        runCatching {
            Os.setenv("TMPDIR", x11TmpDir.absolutePath, true)
            Os.setenv("DISPLAY", ":0", true)
        }

        val entry = CmdEntryPoint(object : CmdEntryPoint.Listener {
            override fun onConnectionKnock() {
                tryConnectClient()
            }

            override fun onFatalError(message: String) {
                log("ERROR", "X11 server fatal: $message")
                _status.update { it.copy(serverRunning = false, lastError = message) }
            }
        })
        cmdEntryPoint = entry

        if (lorieView == null) {
            lorieView = runCatching { LorieView() }.getOrElse { err ->
                log("ERROR", "LorieView init failed: ${err.message}")
                null
            }
        }

        serverThread = Thread({
            try {
                log("INFO", "Starting native X11 server on ${x11SocketFile.absolutePath} (DISPLAY=:0)...")
                val ok = entry.start(arrayOf(":0", "-ac", "-nolisten", "tcp"))
                if (!ok) {
                    val errMsg = "CmdEntryPoint.start(:0) returned false"
                    log("ERROR", errMsg)
                    _status.update { it.copy(serverRunning = false, socketBound = false, lastError = errMsg) }
                }
            } catch (err: Throwable) {
                val errMsg = "X11 server thread crashed: ${err.message}"
                log("ERROR", errMsg)
                _status.update { it.copy(serverRunning = false, socketBound = false, lastError = errMsg) }
            }
        }, "AeroDesk-X11-Server").apply {
            isDaemon = true
            start()
        }

        // Wait up to 4 seconds for X0 Unix domain socket to appear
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
                surfaceWidth = widthPx,
                surfaceHeight = heightPx,
                lastError = if (bound) null else "Timed out waiting for ${x11SocketFile.absolutePath}"
            )
        }

        if (bound) {
            log("INFO", "Native X11 socket X0 bound cleanly at ${x11SocketFile.absolutePath}")
            tryConnectClient()
            activeSurface?.let { s ->
                runCatching { entry.windowChanged(s) }
                if (widthPx > 0 && heightPx > 0) {
                    lorieView?.updateViewport(0, 0, widthPx, heightPx, widthPx, heightPx, 0)
                    lorieView?.notifyWindowChange(widthPx, heightPx, 60, "AeroDesk")
                }
            }
        } else {
            log("ERROR", "Native X11 socket X0 did not appear at ${x11SocketFile.absolutePath}")
        }
        return bound
    }

    private fun tryConnectClient() {
        val entry = cmdEntryPoint ?: return
        val lv = lorieView ?: return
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

    fun attachSurface(surface: Surface, width: Int, height: Int) {
        activeSurface = surface
        _status.update { it.copy(surfaceWidth = width, surfaceHeight = height) }
        if (!started.get()) {
            startServer(width, height)
        }
        runCatching { cmdEntryPoint?.windowChanged(surface) }
        if (width > 0 && height > 0) {
            lorieView?.updateViewport(0, 0, width, height, width, height, 0)
            lorieView?.notifyWindowChange(width, height, 60, "AeroDesk")
        }
        tryConnectClient()
    }

    fun updateSurfaceSize(width: Int, height: Int) {
        _status.update { it.copy(surfaceWidth = width, surfaceHeight = height) }
        if (width > 0 && height > 0) {
            lorieView?.updateViewport(0, 0, width, height, width, height, 0)
            lorieView?.notifyWindowChange(width, height, 60, "AeroDesk")
        }
    }

    fun detachSurface() {
        activeSurface = null
        runCatching { cmdEntryPoint?.windowChanged(null) }
    }

    fun sendMouseEvent(x: Float, y: Float, button: Int, down: Boolean, relative: Boolean = false) {
        lorieView?.injectMouseEvent(x, y, button, down, relative)
    }

    fun sendKeyEvent(keyCode: Int, down: Boolean, scanCode: Int = 0) {
        lorieView?.injectKeyEvent(scanCode, keyCode, down)
    }

    fun sendSpecialKey(keyCode: Int) {
        sendKeyEvent(keyCode, true)
        sendKeyEvent(keyCode, false)
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        lorieView?.injectTextEvent(text.toByteArray(StandardCharsets.UTF_8))
    }

    fun sendAndroidKey(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return false
        return lorieView?.injectKeyEvent(event.scanCode, event.keyCode, down) ?: false
    }

    fun stopServer() {
        started.set(false)
        detachSurface()
        runCatching { lorieView?.destroy() }
        lorieView = null
        cmdEntryPoint = null
        runCatching { serverThread?.interrupt() }
        serverThread = null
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
