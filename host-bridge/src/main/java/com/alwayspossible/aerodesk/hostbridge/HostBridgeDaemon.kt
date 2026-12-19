// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.hostbridge

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Process
import android.system.Os
import com.alwayspossible.aerodesk.privilege.PrivilegeProvider
import com.alwayspossible.aerodesk.privilege.StandardProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Local Unix domain socket JSON-RPC 2.0 daemon inside app-private storage,
 * secured with a per-session random 256-bit auth token and peer UID check.
 *
 * Never binds TCP sockets or hardcodes credentials.
 */
class HostBridgeDaemon(
    private val context: Context,
    initialPrivilegeProvider: PrivilegeProvider = StandardProvider()
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val sessionTokenBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
    val sessionTokenHex: String = sessionTokenBytes.joinToString("") { "%02x".format(it) }

    private val shellExecEnabled = AtomicBoolean(false)
    private val privilegeProviderRef = AtomicReference(initialPrivilegeProvider)
    private val running = AtomicBoolean(false)

    private var boundSocket: LocalSocket? = null
    private var serverSocket: LocalServerSocket? = null
    private var acceptJob: Job? = null

    val socketFile: File = File(File(appContext.filesDir, "host-bridge"), "aerodesk-bridge.sock")

    fun isRunning(): Boolean = running.get()

    fun isShellExecEnabled(): Boolean = shellExecEnabled.get()

    fun setShellExecEnabled(enabled: Boolean) {
        shellExecEnabled.set(enabled)
    }

    fun updatePrivilegeProvider(provider: PrivilegeProvider) {
        privilegeProviderRef.set(provider)
    }

    fun start(): Result<File> = runCatching {
        if (running.get()) return@runCatching socketFile

        val socketDir = socketFile.parentFile
            ?: error("Socket parent directory unavailable")
        if (!socketDir.exists()) {
            socketDir.mkdirs()
        }
        // Restrict socket directory to app owner only (0700).
        runCatching { Os.chmod(socketDir.absolutePath, 448) }

        if (socketFile.exists()) {
            socketFile.delete()
        }

        val localSocket = LocalSocket(LocalSocket.SOCKET_STREAM)
        localSocket.bind(
            LocalSocketAddress(
                socketFile.absolutePath,
                LocalSocketAddress.Namespace.FILESYSTEM
            )
        )
        runCatching { Os.chmod(socketFile.absolutePath, 384) } // 0600

        val server = LocalServerSocket(localSocket.fileDescriptor)
        boundSocket = localSocket
        serverSocket = server
        running.set(true)

        acceptJob = scope.launch {
            while (isActive && running.get()) {
                val client = try {
                    server.accept()
                } catch (_: Throwable) {
                    if (!running.get()) break
                    continue
                }
                launch {
                    handleClient(client)
                }
            }
        }
        socketFile
    }

    fun stop() {
        running.set(false)
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        runCatching { boundSocket?.close() }
        serverSocket = null
        boundSocket = null
        runCatching {
            if (socketFile.exists()) socketFile.delete()
        }
    }

    private suspend fun handleClient(client: LocalSocket) {
        client.use { socket ->
            val peerUid = runCatching { socket.peerCredentials.uid }.getOrNull()
            val myUid = Process.myUid()
            if (peerUid != null && peerUid != myUid && peerUid != 0) {
                return
            }

            val reader = BufferedReader(
                InputStreamReader(socket.inputStream, StandardCharsets.UTF_8)
            )
            val writer = BufferedWriter(
                OutputStreamWriter(socket.outputStream, StandardCharsets.UTF_8)
            )

            while (running.get()) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val response = processJsonRpcLine(line)
                writer.write(response.toString())
                writer.newLine()
                writer.flush()
            }
        }
    }

    private suspend fun processJsonRpcLine(line: String): JSONObject {
        val request = try {
            JSONObject(line)
        } catch (_: Throwable) {
            return errorResponse(JSONObject.NULL, -32700, "Parse error")
        }

        val id = request.opt("id") ?: JSONObject.NULL
        val method = request.optString("method", "")
        val authToken = request.optString("auth", "")
        val params = request.optJSONObject("params") ?: JSONObject()

        if (!isValidSessionToken(authToken)) {
            return errorResponse(id, -32000, "Unauthorized: invalid or missing session auth token")
        }

        return when (method) {
            "telemetry.get" -> {
                val snapshot = TelemetryCollector.collect(appContext)
                successResponse(id, snapshot.toJson())
            }
            "clipboard.get" -> handleClipboardGet(id)
            "clipboard.set" -> handleClipboardSet(id, params)
            "storage.list" -> handleStorageList(id, params)
            "shell.exec" -> handleShellExec(id, params)
            "process.fix_limits" -> successResponse(id, buildPhantomProcessGuide())
            else -> errorResponse(id, -32601, "Method not found: $method")
        }
    }

    private fun isValidSessionToken(candidate: String): Boolean {
        if (candidate.isEmpty()) return false
        val expected = sessionTokenHex.toByteArray(StandardCharsets.UTF_8)
        val actual = candidate.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(expected, actual)
    }

    private suspend fun handleClipboardGet(id: Any): JSONObject {
        return withContext(Dispatchers.Main) {
            runCatching {
                val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(appContext)?.toString().orEmpty()
                successResponse(id, JSONObject().put("text", text))
            }.getOrElse { error ->
                errorResponse(id, -32002, error.message ?: "Clipboard read failed")
            }
        }
    }

    private suspend fun handleClipboardSet(id: Any, params: JSONObject): JSONObject {
        val text = params.optString("text", "")
        return withContext(Dispatchers.Main) {
            runCatching {
                val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    ?: return@withContext errorResponse(id, -32002, "ClipboardManager unavailable")
                cm.setPrimaryClip(ClipData.newPlainText("AeroDesk", text))
                successResponse(id, JSONObject().put("ok", true))
            }.getOrElse { error ->
                errorResponse(id, -32002, error.message ?: "Clipboard write failed")
            }
        }
    }

    private fun handleStorageList(id: Any, params: JSONObject): JSONObject {
        val requestedRelative = params.optString("path", "").trim()
        val allowedRoots = listOf(
            appContext.filesDir.canonicalFile,
            appContext.cacheDir.canonicalFile
        )

        val targetDir = runCatching {
            val base = allowedRoots.first()
            val candidate = if (requestedRelative.isEmpty() || requestedRelative == "/") {
                base
            } else {
                File(base, requestedRelative.trimStart('/'))
            }
            candidate.canonicalFile
        }.getOrElse {
            return errorResponse(id, -32602, "Invalid path")
        }

        val isInsideAllowedRoot = allowedRoots.any { root ->
            targetDir.path == root.path || targetDir.path.startsWith(root.path + File.separator)
        }
        if (!isInsideAllowedRoot) {
            return errorResponse(id, -32003, "Access denied: path escapes app-private sandbox")
        }
        if (!targetDir.exists() || !targetDir.isDirectory) {
            return errorResponse(id, -32004, "Directory not found")
        }

        val entriesArray = JSONArray()
        val children = targetDir.listFiles()?.sortedWith(
            compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() }
        ).orEmpty()

        for (file in children) {
            entriesArray.put(
                JSONObject().apply {
                    put("name", file.name)
                    put("isDirectory", file.isDirectory)
                    put("sizeBytes", if (file.isFile) file.length() else 0L)
                    put("lastModifiedMs", file.lastModified())
                }
            )
        }

        return successResponse(
            id,
            JSONObject().apply {
                put("root", appContext.filesDir.canonicalPath)
                put("path", targetDir.path)
                put("entries", entriesArray)
            }
        )
    }

    private suspend fun handleShellExec(id: Any, params: JSONObject): JSONObject {
        if (!shellExecEnabled.get()) {
            return errorResponse(
                id,
                -32001,
                "shell.exec is disabled by default. Enable Developer Settings -> Host Bridge shell.exec first."
            )
        }

        val command = params.optString("command", "").trim()
        if (command.isEmpty()) {
            return errorResponse(id, -32602, "Missing 'command' parameter")
        }

        val timeoutMs = params.optLong("timeoutMs", 5_000L).coerceIn(250L, 15_000L)
        val provider = privilegeProviderRef.get()
        val result = provider.exec(command, timeoutMs)

        return successResponse(
            id,
            JSONObject().apply {
                put("provider", provider.kind.name)
                put("exitCode", result.exitCode)
                put("stdout", result.stdout)
                put("stderr", result.stderr)
                put("timedOut", result.timedOut)
            }
        )
    }

    private fun buildPhantomProcessGuide(): JSONObject {
        val commands = JSONArray().apply {
            put("adb shell \"/system/bin/device_config set_sync_disabled_for_tests persistent\"")
            put("adb shell \"/system/bin/device_config put activity_manager max_phantom_processes 2147483647\"")
        }
        val guideText = buildString {
            appendLine("Android 12+ Phantom Process Killer Mitigation Guide")
            appendLine()
            appendLine("1. Via ADB (from PC or wireless debugging):")
            appendLine("   adb shell \"/system/bin/device_config set_sync_disabled_for_tests persistent\"")
            appendLine("   adb shell \"/system/bin/device_config put activity_manager max_phantom_processes 2147483647\"")
            appendLine()
            appendLine("2. Via Shizuku shell (without 'adb shell' prefix):")
            appendLine("   /system/bin/device_config set_sync_disabled_for_tests persistent")
            appendLine("   /system/bin/device_config put activity_manager max_phantom_processes 2147483647")
            appendLine()
            appendLine("3. Android 14+ UI shortcut:")
            appendLine("   Settings -> Developer options -> Disable child process restrictions")
        }
        return JSONObject().apply {
            put("title", "Phantom Process Killer Fix")
            put("commands", commands)
            put("guideText", guideText.trim())
        }
    }

    private fun successResponse(id: Any, result: JSONObject): JSONObject = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", id)
        put("result", result)
    }

    private fun errorResponse(id: Any, code: Int, message: String): JSONObject = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", id)
        put(
            "error",
            JSONObject().apply {
                put("code", code)
                put("message", message)
            }
        )
    }
}
