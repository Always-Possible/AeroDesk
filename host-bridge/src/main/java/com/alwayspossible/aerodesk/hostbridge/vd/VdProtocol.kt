// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.hostbridge.vd

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.security.SecureRandom

enum class VdEncoderKind(val label: String) {
    HARDWARE_AVC("HW H.264"),
    SOFTWARE_AVC("SW H.264"),
    JPEG_STREAM("JPEG Fallback")
}

data class VdPacket(
    val type: Byte,
    val payload: ByteArray
)

object VdProtocol {
    const val PACKET_AVC_CONFIG: Byte = 0x01
    const val PACKET_AVC_FRAME: Byte = 0x02
    const val PACKET_JPEG_FRAME: Byte = 0x03
    const val PACKET_STATUS: Byte = 0x04

    const val CMD_AUTH: Byte = 0x10
    const val CMD_SET_FPS: Byte = 0x11
    const val CMD_PAUSE: Byte = 0x12
    const val CMD_RESUME: Byte = 0x13
    const val CMD_STOP: Byte = 0x14

    private const val MAX_PACKET_BYTES = 16 * 1024 * 1024
    private val rng = SecureRandom()

    fun generateAbstractSocketName(): String {
        val bytes = ByteArray(8)
        rng.nextBytes(bytes)
        return "aerodesk_vd_" + bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateSessionTokenHex(): String {
        val bytes = ByteArray(32)
        rng.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun writePacket(out: DataOutputStream, type: Byte, payload: ByteArray) {
        out.writeByte(type.toInt())
        out.writeInt(payload.size)
        if (payload.isNotEmpty()) {
            out.write(payload)
        }
        out.flush()
    }

    fun readPacket(input: DataInputStream): VdPacket? {
        val type = try {
            input.readByte()
        } catch (_: EOFException) {
            return null
        }
        val length = input.readInt()
        if (length < 0 || length > MAX_PACKET_BYTES) {
            error("Invalid VD packet length: $length")
        }
        val payload = ByteArray(length)
        if (length > 0) {
            input.readFully(payload)
        }
        return VdPacket(type = type, payload = payload)
    }
}
