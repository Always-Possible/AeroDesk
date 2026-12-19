// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.hostbridge.vd

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Bundle
import android.os.Process
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Per-window VirtualDisplay capture and streaming daemon.
 *
 * Uses a unique Linux abstract Unix domain socket (`aerodesk_vd_<16-hex>`),
 * independent 256-bit auth token, dynamic `SET_FPS`/`PAUSE`/`RESUME` control,
 * and automatic encoder fallback:
 *   Hardware H.264 -> Software H.264 (`c2.android.avc.encoder` / `OMX.google.h264.encoder`) -> ImageReader JPEG (`0x03`).
 */
class VdDaemon(
    context: Context,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int = 240,
    initialFps: Int = 30
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val socketName: String = VdProtocol.generateAbstractSocketName()
    val sessionTokenHex: String = VdProtocol.generateSessionTokenHex()

    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val targetFps = AtomicInteger(initialFps.coerceIn(1, 60))

    private var serverSocket: LocalServerSocket? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaCodec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var imageReader: ImageReader? = null
    private var encoderKind: VdEncoderKind = VdEncoderKind.JPEG_STREAM
    private var acceptJob: Job? = null

    val displayId: Int
        get() = virtualDisplay?.display?.displayId ?: -1

    fun activeEncoderKind(): VdEncoderKind = encoderKind

    fun start(): Result<Int> = runCatching {
        if (running.get()) return@runCatching displayId

        val dm = appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            ?: error("DisplayManager unavailable")

        val surface = setupEncoderOrImageReader()
        val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY

        val vd = dm.createVirtualDisplay(
            "AeroDesk-$socketName",
            widthPx,
            heightPx,
            densityDpi,
            surface,
            flags
        )
        virtualDisplay = vd
        serverSocket = LocalServerSocket(socketName)
        running.set(true)

        acceptJob = scope.launch {
            while (isActive && running.get()) {
                val client = try {
                    serverSocket?.accept() ?: break
                } catch (_: Throwable) {
                    if (!running.get()) break
                    continue
                }
                launch { handleClient(client) }
            }
        }
        vd.display.displayId
    }.onFailure {
        stop()
    }

    private fun setupEncoderOrImageReader(): Surface {
        // 1. Try hardware AVC encoder
        tryCreateAvcEncoder(codecName = null)?.let { (codec, surface) ->
            mediaCodec = codec
            inputSurface = surface
            encoderKind = VdEncoderKind.HARDWARE_AVC
            return surface
        }

        // 2. Fall back to software AVC encoders on concurrent hardware codec exhaustion
        for (swName in SOFTWARE_AVC_CODECS) {
            tryCreateAvcEncoder(codecName = swName)?.let { (codec, surface) ->
                mediaCodec = codec
                inputSurface = surface
                encoderKind = VdEncoderKind.SOFTWARE_AVC
                return surface
            }
        }

        // 3. Fall back cleanly to ImageReader RGBA -> JPEG stream (type = 0x03)
        val reader = ImageReader.newInstance(widthPx, heightPx, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        encoderKind = VdEncoderKind.JPEG_STREAM
        return reader.surface
    }

    private fun tryCreateAvcEncoder(codecName: String?): Pair<MediaCodec, Surface>? {
        var codec: MediaCodec? = null
        var surface: Surface? = null
        return try {
            codec = if (codecName == null) {
                MediaCodec.createEncoderByType("video/avc")
            } else {
                MediaCodec.createByCodecName(codecName)
            }
            val format = MediaFormat.createVideoFormat("video/avc", widthPx, heightPx).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps.get())
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            codec.start()
            Pair(codec, surface)
        } catch (_: MediaCodec.CodecException) {
            runCatching { surface?.release() }
            runCatching { codec?.release() }
            null
        } catch (_: IllegalStateException) {
            runCatching { surface?.release() }
            runCatching { codec?.release() }
            null
        } catch (_: Throwable) {
            runCatching { surface?.release() }
            runCatching { codec?.release() }
            null
        }
    }

    private suspend fun handleClient(client: LocalSocket) {
        client.use { socket ->
            val peerUid = runCatching { socket.peerCredentials.uid }.getOrNull()
            val myUid = Process.myUid()
            if (peerUid != null && peerUid != myUid && peerUid != 0) {
                return
            }

            val input = DataInputStream(BufferedInputStream(socket.inputStream))
            val output = DataOutputStream(BufferedOutputStream(socket.outputStream))

            val authPacket = runCatching { VdProtocol.readPacket(input) }.getOrNull() ?: return
            if (authPacket.type != VdProtocol.CMD_AUTH) return
            val presentedToken = String(authPacket.payload, StandardCharsets.UTF_8)
            val expectedBytes = sessionTokenHex.toByteArray(StandardCharsets.UTF_8)
            val actualBytes = presentedToken.toByteArray(StandardCharsets.UTF_8)
            if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
                return
            }

            sendStatusPacket(output)

            val controlJob = scope.launch {
                while (isActive && running.get()) {
                    val cmd = runCatching { VdProtocol.readPacket(input) }.getOrNull() ?: break
                    when (cmd.type) {
                        VdProtocol.CMD_SET_FPS -> {
                            val fps = String(cmd.payload, StandardCharsets.UTF_8).trim().toIntOrNull()
                            if (fps != null) {
                                targetFps.set(fps.coerceIn(1, 60))
                                sendStatusPacket(output)
                            }
                        }
                        VdProtocol.CMD_PAUSE -> {
                            paused.set(true)
                            sendStatusPacket(output)
                        }
                        VdProtocol.CMD_RESUME -> {
                            paused.set(false)
                            requestSyncFrame()
                            sendStatusPacket(output)
                        }
                        VdProtocol.CMD_STOP -> {
                            stop()
                            break
                        }
                    }
                }
            }

            try {
                if (encoderKind == VdEncoderKind.JPEG_STREAM) {
                    streamJpegFrames(output)
                } else {
                    streamAvcFrames(output)
                }
            } finally {
                controlJob.cancel()
            }
        }
    }

    private fun sendStatusPacket(output: DataOutputStream) {
        val statusJson = JSONObject().apply {
            put("encoderKind", encoderKind.name)
            put("displayId", displayId)
            put("fps", targetFps.get())
            put("paused", paused.get())
        }.toString().toByteArray(StandardCharsets.UTF_8)
        runCatching { VdProtocol.writePacket(output, VdProtocol.PACKET_STATUS, statusJson) }
    }

    private fun requestSyncFrame() {
        val codec = mediaCodec ?: return
        runCatching {
            val params = Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
            }
            codec.setParameters(params)
        }
    }

    private suspend fun streamAvcFrames(output: DataOutputStream) {
        val codec = mediaCodec ?: return
        val info = MediaCodec.BufferInfo()
        var lastEmitMs = 0L

        while (running.get()) {
            if (paused.get()) {
                delay(120L)
                continue
            }

            val outIndex = try {
                codec.dequeueOutputBuffer(info, 25_000L)
            } catch (_: Throwable) {
                break
            }

            when {
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val fmt = codec.outputFormat
                    val csd0 = fmt.getByteBuffer("csd-0")
                    val csd1 = fmt.getByteBuffer("csd-1")
                    val configBytes = concatCsd(csd0, csd1)
                    if (configBytes.isNotEmpty()) {
                        runCatching {
                            VdProtocol.writePacket(output, VdProtocol.PACKET_AVC_CONFIG, configBytes)
                        }.onFailure { return }
                    }
                }
                outIndex >= 0 -> {
                    val outBuf = codec.getOutputBuffer(outIndex)
                    val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        outBuf.get(bytes)

                        if (isConfig) {
                            runCatching {
                                VdProtocol.writePacket(output, VdProtocol.PACKET_AVC_CONFIG, bytes)
                            }.onFailure {
                                codec.releaseOutputBuffer(outIndex, false)
                                return
                            }
                        } else {
                            val nowMs = System.currentTimeMillis()
                            val minIntervalMs = (1000L / targetFps.get().coerceAtLeast(1)).coerceAtLeast(10L)
                            val isKey = (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                            if (isKey || nowMs - lastEmitMs >= minIntervalMs) {
                                lastEmitMs = nowMs
                                val frameBuf = ByteBuffer.allocate(12 + bytes.size).apply {
                                    putLong(info.presentationTimeUs)
                                    putInt(info.flags)
                                    put(bytes)
                                }.array()
                                runCatching {
                                    VdProtocol.writePacket(output, VdProtocol.PACKET_AVC_FRAME, frameBuf)
                                }.onFailure {
                                    codec.releaseOutputBuffer(outIndex, false)
                                    return
                                }
                            }
                        }
                    }
                    runCatching { codec.releaseOutputBuffer(outIndex, false) }
                }
            }
        }
    }

    private suspend fun streamJpegFrames(output: DataOutputStream) {
        val reader = imageReader ?: return
        val jpegOut = ByteArrayOutputStream(32768)

        while (running.get()) {
            if (paused.get()) {
                delay(150L)
                continue
            }

            val intervalMs = (1000L / targetFps.get().coerceIn(1, 60)).coerceAtLeast(16L)
            val image = runCatching { reader.acquireLatestImage() }.getOrNull()
            if (image != null) {
                try {
                    val plane = image.planes.firstOrNull()
                    if (plane != null) {
                        val pixelStride = plane.pixelStride.coerceAtLeast(4)
                        val rowStride = plane.rowStride
                        val rowWidthPx = (rowStride / pixelStride).coerceAtLeast(widthPx)
                        val rawBitmap = Bitmap.createBitmap(
                            rowWidthPx,
                            heightPx,
                            Bitmap.Config.ARGB_8888
                        )
                        val buf = plane.buffer
                        buf.rewind()
                        rawBitmap.copyPixelsFromBuffer(buf)
                        val cropped = if (rowWidthPx != widthPx) {
                            Bitmap.createBitmap(rawBitmap, 0, 0, widthPx, heightPx).also {
                                rawBitmap.recycle()
                            }
                        } else {
                            rawBitmap
                        }
                        jpegOut.reset()
                        cropped.compress(Bitmap.CompressFormat.JPEG, 75, jpegOut)
                        cropped.recycle()
                        val payload = jpegOut.toByteArray()
                        runCatching {
                            VdProtocol.writePacket(output, VdProtocol.PACKET_JPEG_FRAME, payload)
                        }.onFailure { return }
                    }
                } finally {
                    runCatching { image.close() }
                }
            }
            delay(intervalMs)
        }
    }

    private fun concatCsd(csd0: ByteBuffer?, csd1: ByteBuffer?): ByteArray {
        val out = ByteArrayOutputStream()
        listOfNotNull(csd0, csd1).forEach { buf ->
            val dup = buf.duplicate()
            val arr = ByteArray(dup.remaining())
            dup.get(arr)
            out.write(arr)
        }
        return out.toByteArray()
    }

    fun stop() {
        if (!running.getAndSet(false) && virtualDisplay == null && serverSocket == null) return
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { mediaCodec?.stop() }
        runCatching { mediaCodec?.release() }
        mediaCodec = null
        runCatching { inputSurface?.release() }
        inputSurface = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        scope.cancel()
    }

    companion object {
        private val SOFTWARE_AVC_CODECS = listOf(
            "c2.android.avc.encoder",
            "OMX.google.h264.encoder"
        )
    }
}
