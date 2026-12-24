// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Abstraction for Wine display output so AeroDesk can render over loopback RFB
 * (x11vnc on 127.0.0.1:5900) today and swap in a native X11 JNI SurfaceView
 * (e.g., /tmp/.X11-unix/X0) without changing File Explorer or AeroDeskShell.
 */
sealed class WineDisplayEndpoint {
    data class RfbLoopback(
        val host: String = "127.0.0.1",
        val port: Int = 5900
    ) : WineDisplayEndpoint()

    data class NativeX11Socket(
        val socketPath: String = "/tmp/.X11-unix/X0"
    ) : WineDisplayEndpoint()
}

interface WineDisplayTransport {
    val id: String
    val displayLabel: String
    fun endpoint(): WineDisplayEndpoint
    suspend fun isReady(): Boolean
}

/**
 * Default zero-dependency transport targeting x11vnc over loopback TCP 127.0.0.1:5900.
 */
class RfbLoopbackTransport(
    private val host: String = "127.0.0.1",
    private val port: Int = 5900
) : WineDisplayTransport {

    override val id: String = "rfb-loopback"
    override val displayLabel: String = "RFB $host:$port"

    override fun endpoint(): WineDisplayEndpoint = WineDisplayEndpoint.RfbLoopback(host, port)

    override suspend fun isReady(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 800)
                true
            }
        }.getOrDefault(false)
    }
}
