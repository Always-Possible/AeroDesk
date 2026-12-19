// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.hostbridge

import android.net.LocalSocket
import android.net.LocalSocketAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

/**
 * Authenticated local Unix domain socket JSON-RPC client for in-app verification and IPC.
 */
class HostBridgeClient(
    private val socketFile: File,
    private val sessionTokenHex: String
) {
    private val requestId = AtomicInteger(1)

    suspend fun call(
        method: String,
        params: JSONObject = JSONObject()
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val socket = LocalSocket(LocalSocket.SOCKET_STREAM)
            socket.use { client ->
                client.soTimeout = 5_000
                client.connect(
                    LocalSocketAddress(
                        socketFile.absolutePath,
                        LocalSocketAddress.Namespace.FILESYSTEM
                    )
                )

                val writer = BufferedWriter(
                    OutputStreamWriter(client.outputStream, StandardCharsets.UTF_8)
                )
                val reader = BufferedReader(
                    InputStreamReader(client.inputStream, StandardCharsets.UTF_8)
                )

                val payload = JSONObject().apply {
                    put("jsonrpc", "2.0")
                    put("id", requestId.getAndIncrement())
                    put("auth", sessionTokenHex)
                    put("method", method)
                    put("params", params)
                }

                writer.write(payload.toString())
                writer.newLine()
                writer.flush()

                val rawResponse = reader.readLine()
                    ?: error("Empty response from HostBridgeDaemon")
                JSONObject(rawResponse)
            }
        }
    }
}
