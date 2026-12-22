// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.hostbridge.vd

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaFormat
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

data class VdSessionState(
    val sessionId: String,
    val packageName: String,
    val appLabel: String,
    val socketName: String,
    val displayId: Int = -1,
    val encoderKind: VdEncoderKind = VdEncoderKind.JPEG_STREAM,
    val currentFps: Int = 30,
    val paused: Boolean = false,
    val running: Boolean = false,
    val statusDetail: String = "Initializing...",
    val jpegFrame: Bitmap? = null
)

/**
 * Client session paired with a dedicated [VdDaemon] instance.
 * Handles dynamic focus throttling (`SET_FPS` 5 / 30 / 60, `PAUSE` / `RESUME`),
 * optional H.264 MediaCodec Surface decoding, JPEG (`0x03`) frame decoding,
 * and clean `virtualDisplay.release()` + codec teardown on close.
 */
class VirtualDisplaySession(
    context: Context,
    val sessionId: String,
    val packageName: String,
    val appLabel: String,
    val widthPx: Int = 960,
    val heightPx: Int = 540,
    private val densityDpi: Int = 240,
    private val initialFps: Int = 30
) {
    private val daemon = VdDaemon(
        context = context.applicationContext,
        widthPx = widthPx,
        heightPx = heightPx,
        densityDpi = densityDpi,
        initialFps = initialFps
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(
        VdSessionState(
            sessionId = sessionId,
            packageName = packageName,
            appLabel = appLabel,
            socketName = daemon.socketName,
            currentFps = initialFps
        )
    )
    val state: StateFlow<VdSessionState> = _state.asStateFlow()

    private var clientSocket: LocalSocket? = null
    private var outputStream: DataOutputStream? = null
    private var readerJob: Job? = null

    @Volatile
    private var decoderSurface: Surface? = null
    private var decoder: MediaCodec? = null
    private var lastConfigBytes: ByteArray? = null

    fun start(): Result<Int> {
        val displayResult = daemon.start()
        if (displayResult.isFailure) {
            val msg = displayResult.exceptionOrNull()?.message ?: "VirtualDisplay creation failed"
            _state.update { it.copy(running = false, statusDetail = msg) }
            return displayResult
        }
        val dispId = displayResult.getOrThrow()
        _state.update {
            it.copy(
                displayId = dispId,
                encoderKind = daemon.activeEncoderKind(),
                running = true,
                statusDetail = "Display #$dispId (${daemon.activeEncoderKind().label})"
            )
        }

        readerJob = scope.launch {
            runCatching {
                val socket = LocalSocket(LocalSocket.SOCKET_STREAM)
                socket.connect(
                    LocalSocketAddress(
                        daemon.socketName,
                        LocalSocketAddress.Namespace.ABSTRACT
                    )
                )
                clientSocket = socket
                val input = DataInputStream(BufferedInputStream(socket.inputStream))
                val out = DataOutputStream(BufferedOutputStream(socket.outputStream))
                outputStream = out

                VdProtocol.writePacket(
                    out,
                    VdProtocol.CMD_AUTH,
                    daemon.sessionTokenHex.toByteArray(StandardCharsets.UTF_8)
                )

                while (isActive && _state.value.running) {
                    val pkt = VdProtocol.readPacket(input) ?: break
                    when (pkt.type) {
                        VdProtocol.PACKET_STATUS -> handleStatusPacket(pkt.payload)
                        VdProtocol.PACKET_AVC_CONFIG -> {
                            lastConfigBytes = pkt.payload
                            configureDecoderIfPossible(pkt.payload)
                        }
                        VdProtocol.PACKET_AVC_FRAME -> feedDecoderFrame(pkt.payload)
                        VdProtocol.PACKET_JPEG_FRAME -> decodeJpegFrame(pkt.payload)
                    }
                }
            }.onFailure { err ->
                if (_state.value.running) {
                    _state.update { it.copy(statusDetail = "Stream closed: ${err.message}") }
                }
            }
        }

        return Result.success(dispId)
    }

    fun attachSurface(surface: Surface?) {
        decoderSurface = surface
        if (surface == null) {
            releaseDecoder()
        } else {
            lastConfigBytes?.let { cfg ->
                scope.launch { configureDecoderIfPossible(cfg) }
            }
        }
    }

    fun updateWindowFocusState(isFocused: Boolean, isMinimized: Boolean, configuredFps: Int) {
        val out = outputStream ?: return
        scope.launch {
            runCatching {
                if (isMinimized) {
                    VdProtocol.writePacket(out, VdProtocol.CMD_PAUSE, ByteArray(0))
                } else {
                    VdProtocol.writePacket(out, VdProtocol.CMD_RESUME, ByteArray(0))
                    val target = if (isFocused) configuredFps.coerceIn(15, 60) else 5
                    VdProtocol.writePacket(
                        out,
                        VdProtocol.CMD_SET_FPS,
                        target.toString().toByteArray(StandardCharsets.UTF_8)
                    )
                }
            }
        }
    }

    fun setStatusDetail(detail: String) {
        _state.update { it.copy(statusDetail = detail) }
    }

    private fun handleStatusPacket(payload: ByteArray) {
        val json = runCatching { JSONObject(String(payload, StandardCharsets.UTF_8)) }.getOrNull() ?: return
        val kind = runCatching { VdEncoderKind.valueOf(json.optString("encoderKind")) }
            .getOrDefault(daemon.activeEncoderKind())
        val fps = json.optInt("fps", _state.value.currentFps)
        val paused = json.optBoolean("paused", false)
        val dispId = json.optInt("displayId", _state.value.displayId)
        _state.update {
            it.copy(
                displayId = dispId,
                encoderKind = kind,
                currentFps = fps,
                paused = paused
            )
        }
    }

    @Synchronized
    private fun configureDecoderIfPossible(csdBytes: ByteArray) {
        val surface = decoderSurface ?: return
        releaseDecoder()
        runCatching {
            val dec = MediaCodec.createDecoderByType("video/avc")
            val format = MediaFormat.createVideoFormat("video/avc", widthPx, heightPx).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(csdBytes))
            }
            dec.configure(format, surface, null, 0)
            dec.start()
            decoder = dec
        }
    }

    @Synchronized
    private fun feedDecoderFrame(payload: ByteArray) {
        val dec = decoder ?: return
        if (payload.size <= 12) return
        val buf = ByteBuffer.wrap(payload)
        val ptsUs = buf.long
        val flags = buf.int
        val frameSize = payload.size - 12

        runCatching {
            val inIdx = dec.dequeueInputBuffer(5_000L)
            if (inIdx >= 0) {
                val inBuf = dec.getInputBuffer(inIdx)
                inBuf?.clear()
                inBuf?.put(payload, 12, frameSize)
                dec.queueInputBuffer(inIdx, 0, frameSize, ptsUs, flags)
            }
            val info = MediaCodec.BufferInfo()
            while (true) {
                val outIdx = dec.dequeueOutputBuffer(info, 0L)
                if (outIdx >= 0) {
                    dec.releaseOutputBuffer(outIdx, true)
                } else {
                    break
                }
            }
        }
    }

    private fun decodeJpegFrame(jpegBytes: ByteArray) {
        val bmp = runCatching {
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        }.getOrNull() ?: return
        _state.update { it.copy(jpegFrame = bmp) }
    }

    @Synchronized
    private fun releaseDecoder() {
        runCatching { decoder?.stop() }
        runCatching { decoder?.release() }
        decoder = null
    }

    fun stop() {
        _state.update { it.copy(running = false, jpegFrame = null) }
        runCatching {
            outputStream?.let { VdProtocol.writePacket(it, VdProtocol.CMD_STOP, ByteArray(0)) }
        }
        readerJob?.cancel()
        readerJob = null
        runCatching { clientSocket?.close() }
        clientSocket = null
        outputStream = null
        releaseDecoder()
        decoderSurface = null
        daemon.stop()
        scope.cancel()
    }
}
