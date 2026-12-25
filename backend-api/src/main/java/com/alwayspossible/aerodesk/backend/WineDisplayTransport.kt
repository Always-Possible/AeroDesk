// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.backend

import java.io.File

/**
 * Display endpoint abstraction for Option A Native Rootless X11.
 * All legacy VNC / RFB / websockify / noVNC transports have been removed.
 */
sealed class WineDisplayEndpoint {
    data class NativeX11Socket(
        val socketDir: String,
        val socketFile: String
    ) : WineDisplayEndpoint()
}

interface WineDisplayTransport {
    val id: String
    val displayLabel: String
    fun endpoint(): WineDisplayEndpoint
    suspend fun isReady(): Boolean
}

class NativeX11SocketTransport(
    private val x11UnixDir: File,
    private val x11SocketFile: File = File(x11UnixDir, "X0"),
    private val readinessCheck: () -> Boolean = { x11SocketFile.exists() }
) : WineDisplayTransport {

    override val id: String = "native-x11"
    override val displayLabel: String = "Native X11 (DISPLAY=:0)"

    override fun endpoint(): WineDisplayEndpoint = WineDisplayEndpoint.NativeX11Socket(
        socketDir = x11UnixDir.absolutePath,
        socketFile = x11SocketFile.absolutePath
    )

    override suspend fun isReady(): Boolean = readinessCheck() && x11SocketFile.exists()
}
