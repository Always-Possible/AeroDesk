// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.ui.wine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin, zero-dependency RFB 3.8 (VNC) client + hardware-accelerated SurfaceView renderer.
 * Connects strictly to loopback TCP (127.0.0.1:5900), supports Raw (0), CopyRect (1), and
 * DesktopSize (-223), and forwards touch gestures + soft/hardware keyboard events as X11 KeySyms.
 */
class NativeRfbView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    var onStatusChange: ((RfbConnectionState) -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private val surfaceReady = AtomicBoolean(false)
    private val writeQueue = LinkedBlockingQueue<ByteArray>(512)

    private var readerThread: Thread? = null
    private var writerThread: Thread? = null
    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var fbWidth: Int = 0
    @Volatile
    private var fbHeight: Int = 0
    private var pixels: IntArray = IntArray(0)
    private var framebufferBitmap: Bitmap? = null
    private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val renderLock = Any()

    // Touch / pointer gesture tracking
    private var lastPointerX = 0
    private var lastPointerY = 0
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var isDragging = false
    private var longPressFired = false
    private var twoFingerDown = false
    private var twoFingerMoved = false
    private var lastScrollY = 0f
    private var activeButtonMask = 0

    // Sticky software modifiers toggled from optional keyboard strip
    @Volatile
    private var ctrlSticky = false
    @Volatile
    private var altSticky = false
    @Volatile
    private var shiftSticky = false

    private val longPressRunnable = Runnable {
        if (!isDragging && !twoFingerDown && running.get()) {
            longPressFired = true
            sendPointerEvent(lastPointerX, lastPointerY, BUTTON_RIGHT)
            sendPointerEvent(lastPointerX, lastPointerY, 0)
        }
    }

    private var targetHost: String = "127.0.0.1"
    private var targetPort: Int = 5900

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        holder.addCallback(this)
    }

    fun connect(host: String, port: Int) {
        if (running.get() && targetHost == host && targetPort == port) return
        disconnect()
        targetHost = host
        targetPort = port
        running.set(true)
        writeQueue.clear()
        emitStatus(RfbConnectionState.Connecting(host, port))

        readerThread = Thread({ runClientLoop(host, port) }, "AeroDesk-RFB-Reader").apply {
            isDaemon = true
            start()
        }
    }

    fun disconnect() {
        running.set(false)
        mainHandler.removeCallbacks(longPressRunnable)
        writeQueue.clear()
        runCatching { socket?.close() }
        socket = null
        readerThread?.interrupt()
        writerThread?.interrupt()
        readerThread = null
        writerThread = null
        synchronized(renderLock) {
            runCatching { framebufferBitmap?.recycle() }
            framebufferBitmap = null
            pixels = IntArray(0)
            fbWidth = 0
            fbHeight = 0
        }
    }

    fun toggleSoftKeyboard() {
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    fun sendSpecialKey(keySym: Int) {
        sendKeyWithStickyModifiers(keySym)
    }

    fun setStickyModifiers(ctrl: Boolean, alt: Boolean, shift: Boolean) {
        ctrlSticky = ctrl
        altSticky = alt
        shiftSticky = shift
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady.set(true)
        drawFrame()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceReady.set(true)
        drawFrame()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady.set(false)
    }

    override fun onDetachedFromWindow() {
        disconnect()
        super.onDetachedFromWindow()
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                if (!text.isNullOrEmpty()) {
                    sendTextString(text.toString())
                }
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength.coerceIn(1, 8)) {
                    sendKeyTap(KEYSYM_BACKSPACE)
                }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                return handleAndroidKeyEvent(event)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (handleAndroidKeyEvent(event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (handleAndroidKeyEvent(event)) return true
        return super.onKeyUp(keyCode, event)
    }

    private fun handleAndroidKeyEvent(event: KeyEvent): Boolean {
        if (!running.get()) return false
        val down = event.action == KeyEvent.ACTION_DOWN
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return false

        val sym = mapKeyCodeToKeySym(event)
        if (sym != 0) {
            if (down && (ctrlSticky || altSticky || shiftSticky) && !isModifierKeySym(sym)) {
                sendKeyWithStickyModifiers(sym)
            } else {
                sendKeyEvent(sym, down)
            }
            return true
        }
        return false
    }

    private fun sendTextString(text: String) {
        for (ch in text) {
            val sym = charToKeySym(ch)
            if (sym != 0) {
                sendKeyWithStickyModifiers(sym)
            }
        }
    }

    private fun sendKeyWithStickyModifiers(keySym: Int) {
        val c = ctrlSticky
        val a = altSticky
        val s = shiftSticky
        if (c) sendKeyEvent(KEYSYM_CTRL_L, true)
        if (a) sendKeyEvent(KEYSYM_ALT_L, true)
        if (s) sendKeyEvent(KEYSYM_SHIFT_L, true)
        sendKeyTap(keySym)
        if (s) sendKeyEvent(KEYSYM_SHIFT_L, false)
        if (a) sendKeyEvent(KEYSYM_ALT_L, false)
        if (c) sendKeyEvent(KEYSYM_CTRL_L, false)
    }

    private fun sendKeyTap(keySym: Int) {
        sendKeyEvent(keySym, true)
        sendKeyEvent(keySym, false)
    }

    private fun sendKeyEvent(keySym: Int, down: Boolean) {
        if (!running.get()) return
        val buf = ByteArray(8)
        buf[0] = 4 // RFB KeyEvent
        buf[1] = if (down) 1 else 0
        buf[2] = 0
        buf[3] = 0
        buf[4] = ((keySym ushr 24) and 0xFF).toByte()
        buf[5] = ((keySym ushr 16) and 0xFF).toByte()
        buf[6] = ((keySym ushr 8) and 0xFF).toByte()
        buf[7] = (keySym and 0xFF).toByte()
        writeQueue.offer(buf)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!running.get() || fbWidth <= 0 || fbHeight <= 0) return false
        requestFocus()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val (fx, fy) = mapToFramebuffer(event.x, event.y)
                lastPointerX = fx
                lastPointerY = fy
                downX = event.x
                downY = event.y
                downTimeMs = System.currentTimeMillis()
                isDragging = false
                longPressFired = false
                twoFingerDown = false
                twoFingerMoved = false
                activeButtonMask = 0
                mainHandler.postDelayed(longPressRunnable, 480L)
                sendPointerEvent(fx, fy, 0)
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount == 2) {
                    mainHandler.removeCallbacks(longPressRunnable)
                    twoFingerDown = true
                    twoFingerMoved = false
                    lastScrollY = (event.getY(0) + event.getY(1)) * 0.5f
                    if (isDragging) {
                        activeButtonMask = 0
                        sendPointerEvent(lastPointerX, lastPointerY, 0)
                        isDragging = false
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (twoFingerDown && event.pointerCount >= 2) {
                    val midY = (event.getY(0) + event.getY(1)) * 0.5f
                    val dy = midY - lastScrollY
                    if (abs(dy) > 18f) {
                        twoFingerMoved = true
                        val btn = if (dy > 0) BUTTON_WHEEL_UP else BUTTON_WHEEL_DOWN
                        sendPointerEvent(lastPointerX, lastPointerY, btn)
                        sendPointerEvent(lastPointerX, lastPointerY, 0)
                        lastScrollY = midY
                    }
                    return true
                }
                if (longPressFired) return true
                val (fx, fy) = mapToFramebuffer(event.x, event.y)
                val dist = hypot(event.x - downX, event.y - downY)
                if (!isDragging && dist > 12f) {
                    mainHandler.removeCallbacks(longPressRunnable)
                    isDragging = true
                    activeButtonMask = BUTTON_LEFT
                }
                lastPointerX = fx
                lastPointerY = fy
                sendPointerEvent(fx, fy, activeButtonMask)
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (twoFingerDown && !twoFingerMoved && event.pointerCount == 2) {
                    sendPointerEvent(lastPointerX, lastPointerY, BUTTON_RIGHT)
                    sendPointerEvent(lastPointerX, lastPointerY, 0)
                }
                if (event.pointerCount <= 2) {
                    twoFingerDown = false
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mainHandler.removeCallbacks(longPressRunnable)
                val (fx, fy) = mapToFramebuffer(event.x, event.y)
                lastPointerX = fx
                lastPointerY = fy
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    !longPressFired &&
                    !twoFingerDown &&
                    !twoFingerMoved
                ) {
                    if (isDragging) {
                        sendPointerEvent(fx, fy, 0)
                    } else if (System.currentTimeMillis() - downTimeMs < 480L) {
                        sendPointerEvent(fx, fy, BUTTON_LEFT)
                        sendPointerEvent(fx, fy, 0)
                    }
                } else if (activeButtonMask != 0) {
                    sendPointerEvent(fx, fy, 0)
                }
                isDragging = false
                activeButtonMask = 0
                twoFingerDown = false
                twoFingerMoved = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun mapToFramebuffer(viewX: Float, viewY: Float): Pair<Int, Int> {
        val rect = synchronized(renderLock) { RectF(dstRect) }
        if (rect.width() <= 1f || rect.height() <= 1f || fbWidth <= 0 || fbHeight <= 0) {
            return 0 to 0
        }
        val normX = ((viewX - rect.left) / rect.width()).coerceIn(0f, 1f)
        val normY = ((viewY - rect.top) / rect.height()).coerceIn(0f, 1f)
        val fx = (normX * (fbWidth - 1)).toInt().coerceIn(0, fbWidth - 1)
        val fy = (normY * (fbHeight - 1)).toInt().coerceIn(0, fbHeight - 1)
        return fx to fy
    }

    private fun sendPointerEvent(x: Int, y: Int, buttonMask: Int) {
        if (!running.get()) return
        val buf = ByteArray(6)
        buf[0] = 5 // RFB PointerEvent
        buf[1] = (buttonMask and 0xFF).toByte()
        buf[2] = ((x ushr 8) and 0xFF).toByte()
        buf[3] = (x and 0xFF).toByte()
        buf[4] = ((y ushr 8) and 0xFF).toByte()
        buf[5] = (y and 0xFF).toByte()
        writeQueue.offer(buf)
    }

    private fun runClientLoop(host: String, port: Int) {
        var localSocket: Socket? = null
        try {
            localSocket = Socket().apply {
                tcpNoDelay = true
                connect(InetSocketAddress(host, port), 5_000)
                soTimeout = 15_000
            }
            socket = localSocket
            val input = DataInputStream(BufferedInputStream(localSocket.getInputStream(), 65536))
            val output = DataOutputStream(BufferedOutputStream(localSocket.getOutputStream(), 16384))

            // 1. ProtocolVersion handshake
            val versionBytes = ByteArray(12)
            input.readFully(versionBytes)
            val serverVer = String(versionBytes, StandardCharsets.US_ASCII)
            if (!serverVer.startsWith("RFB ")) {
                throw IllegalStateException("Invalid RFB greeting: $serverVer")
            }
            val minor = serverVer.substring(8, 11).toIntOrNull() ?: 8
            val replyVer = when {
                minor >= 8 -> "RFB 003.008\n"
                minor >= 7 -> "RFB 003.007\n"
                else -> "RFB 003.003\n"
            }
            output.write(replyVer.toByteArray(StandardCharsets.US_ASCII))
            output.flush()

            // 2. Security handshake (SecurityType 1 = None)
            if (minor >= 7) {
                val count = input.readUnsignedByte()
                if (count == 0) {
                    val reasonLen = input.readInt().coerceIn(0, 2048)
                    val reasonBytes = ByteArray(reasonLen)
                    input.readFully(reasonBytes)
                    throw IllegalStateException("RFB security rejected: ${String(reasonBytes, StandardCharsets.UTF_8)}")
                }
                val types = ByteArray(count)
                input.readFully(types)
                if (!types.contains(1.toByte())) {
                    throw IllegalStateException("Server does not offer SecurityType None (1)")
                }
                output.writeByte(1)
                output.flush()
            } else {
                val secType = input.readInt()
                if (secType != 1) {
                    throw IllegalStateException("Unsupported RFB 3.3 security type: $secType")
                }
            }

            if (minor >= 8) {
                val secResult = input.readInt()
                if (secResult != 0) {
                    val reasonLen = input.readInt().coerceIn(0, 2048)
                    val reasonBytes = ByteArray(reasonLen)
                    input.readFully(reasonBytes)
                    throw IllegalStateException("RFB auth failed: ${String(reasonBytes, StandardCharsets.UTF_8)}")
                }
            }

            // 3. ClientInit (shared = 1)
            output.writeByte(1)
            output.flush()

            // 4. ServerInit
            val initW = input.readUnsignedShort()
            val initH = input.readUnsignedShort()
            input.skipBytes(16) // Server pixel format (overridden via SetPixelFormat below)
            val nameLen = input.readInt().coerceIn(0, 4096)
            val nameBytes = ByteArray(nameLen)
            input.readFully(nameBytes)
            val desktopName = String(nameBytes, StandardCharsets.UTF_8)

            resizeFramebuffer(initW, initH)

            // 5. SetPixelFormat: little-endian 32-bit BGRA -> 0xFFRRGGBB ints
            val pf = ByteArray(20)
            pf[0] = 0 // SetPixelFormat
            pf[4] = 32 // bpp
            pf[5] = 24 // depth
            pf[6] = 0 // little-endian
            pf[7] = 1 // true-color
            pf[8] = 0; pf[9] = 255.toByte() // redMax
            pf[10] = 0; pf[11] = 255.toByte() // greenMax
            pf[12] = 0; pf[13] = 255.toByte() // blueMax
            pf[14] = 16 // redShift
            pf[15] = 8 // greenShift
            pf[16] = 0 // blueShift
            output.write(pf)

            // 6. SetEncodings: Raw (0), CopyRect (1), DesktopSize (-223)
            output.writeByte(2)
            output.writeByte(0)
            output.writeShort(3)
            output.writeInt(ENC_RAW)
            output.writeInt(ENC_COPY_RECT)
            output.writeInt(ENC_DESKTOP_SIZE)
            output.flush()

            // Start dedicated writer thread for pointer/key/update requests
            writerThread = Thread({
                try {
                    while (running.get() && !Thread.currentThread().isInterrupted) {
                        val msg = writeQueue.take()
                        output.write(msg)
                        // Batch any queued input messages before flushing
                        while (true) {
                            val next = writeQueue.poll() ?: break
                            output.write(next)
                        }
                        output.flush()
                    }
                } catch (_: Exception) {
                    // Closed cleanly on disconnect
                }
            }, "AeroDesk-RFB-Writer").apply {
                isDaemon = true
                start()
            }

            emitStatus(RfbConnectionState.Connected(desktopName, initW, initH))

            // Initial non-incremental full frame request
            enqueueFramebufferUpdateRequest(incremental = false, 0, 0, fbWidth, fbHeight)

            var rawScratch = ByteArray(64 * 1024)
            while (running.get() && !Thread.currentThread().isInterrupted) {
                val msgType = try {
                    input.readUnsignedByte()
                } catch (_: java.net.SocketTimeoutException) {
                    // Keep connection alive with incremental request
                    enqueueFramebufferUpdateRequest(incremental = true, 0, 0, fbWidth, fbHeight)
                    continue
                }

                when (msgType) {
                    0 -> { // FramebufferUpdate
                        input.readUnsignedByte() // padding
                        val numRects = input.readUnsignedShort()
                        var resized = false
                        var dirty = false

                        repeat(numRects) {
                            val rx = input.readUnsignedShort()
                            val ry = input.readUnsignedShort()
                            val rw = input.readUnsignedShort()
                            val rh = input.readUnsignedShort()
                            val encoding = input.readInt()

                            when (encoding) {
                                ENC_DESKTOP_SIZE -> {
                                    resizeFramebuffer(rw, rh)
                                    resized = true
                                    emitStatus(RfbConnectionState.Connected(desktopName, rw, rh))
                                }

                                ENC_RAW -> {
                                    val needed = rw * rh * 4
                                    if (needed > rawScratch.size) {
                                        rawScratch = ByteArray(needed)
                                    }
                                    input.readFully(rawScratch, 0, needed)
                                    applyRawRect(rx, ry, rw, rh, rawScratch)
                                    dirty = true
                                }

                                ENC_COPY_RECT -> {
                                    val srcX = input.readUnsignedShort()
                                    val srcY = input.readUnsignedShort()
                                    applyCopyRect(srcX, srcY, rx, ry, rw, rh)
                                    dirty = true
                                }

                                else -> {
                                    throw IllegalStateException("Unsupported RFB encoding: $encoding")
                                }
                            }
                        }

                        if (dirty) {
                            drawFrame()
                        }
                        if (resized) {
                            enqueueFramebufferUpdateRequest(incremental = false, 0, 0, fbWidth, fbHeight)
                        } else {
                            enqueueFramebufferUpdateRequest(incremental = true, 0, 0, fbWidth, fbHeight)
                        }
                    }

                    1 -> { // SetColourMapEntries
                        input.readUnsignedByte()
                        input.readUnsignedShort()
                        val numColors = input.readUnsignedShort()
                        skipFully(input, numColors.toLong() * 6L)
                    }

                    2 -> Unit // Bell

                    3 -> { // ServerCutText
                        input.readUnsignedByte()
                        input.readUnsignedByte()
                        input.readUnsignedByte()
                        val len = input.readInt().toLong() and 0xFFFFFFFFL
                        skipFully(input, len)
                    }

                    else -> throw IllegalStateException("Unknown RFB server message type: $msgType")
                }
            }
        } catch (err: Exception) {
            if (running.get()) {
                emitStatus(RfbConnectionState.Error(err.message ?: "RFB connection lost"))
            }
        } finally {
            running.set(false)
            runCatching { localSocket?.close() }
            if (socket === localSocket) socket = null
            writerThread?.interrupt()
        }
    }

    private fun enqueueFramebufferUpdateRequest(incremental: Boolean, x: Int, y: Int, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val req = ByteArray(10)
        req[0] = 3
        req[1] = if (incremental) 1 else 0
        req[2] = ((x ushr 8) and 0xFF).toByte()
        req[3] = (x and 0xFF).toByte()
        req[4] = ((y ushr 8) and 0xFF).toByte()
        req[5] = (y and 0xFF).toByte()
        req[6] = ((w ushr 8) and 0xFF).toByte()
        req[7] = (w and 0xFF).toByte()
        req[8] = ((h ushr 8) and 0xFF).toByte()
        req[9] = (h and 0xFF).toByte()
        writeQueue.offer(req)
    }

    private fun resizeFramebuffer(w: Int, h: Int) {
        val safeW = w.coerceIn(1, 4096)
        val safeH = h.coerceIn(1, 4096)
        synchronized(renderLock) {
            fbWidth = safeW
            fbHeight = safeH
            pixels = IntArray(safeW * safeH) { 0xFF14151B.toInt() }
            runCatching { framebufferBitmap?.recycle() }
            framebufferBitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        }
    }

    private fun applyRawRect(rx: Int, ry: Int, rw: Int, rh: Int, raw: ByteArray) {
        synchronized(renderLock) {
            val w = fbWidth
            val h = fbHeight
            val px = pixels
            if (w <= 0 || h <= 0 || px.size < w * h) return
            var srcIdx = 0
            for (row in 0 until rh) {
                val dstY = ry + row
                if (dstY !in 0 until h) {
                    srcIdx += rw * 4
                    continue
                }
                val rowBase = dstY * w
                for (col in 0 until rw) {
                    val dstX = rx + col
                    val b = raw[srcIdx].toInt() and 0xFF
                    val g = raw[srcIdx + 1].toInt() and 0xFF
                    val r = raw[srcIdx + 2].toInt() and 0xFF
                    srcIdx += 4
                    if (dstX in 0 until w) {
                        px[rowBase + dstX] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
            }
            framebufferBitmap?.setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    private fun applyCopyRect(srcX: Int, srcY: Int, dstX: Int, dstY: Int, rw: Int, rh: Int) {
        synchronized(renderLock) {
            val w = fbWidth
            val h = fbHeight
            val px = pixels
            if (w <= 0 || h <= 0 || px.size < w * h) return
            val yIndices = if (dstY > srcY) (rh - 1 downTo 0) else (0 until rh)
            for (row in yIndices) {
                val sy = srcY + row
                val dy = dstY + row
                if (sy !in 0 until h || dy !in 0 until h) continue
                val copyW = min(rw, min(w - srcX, w - dstX))
                if (copyW <= 0 || srcX < 0 || dstX < 0) continue
                System.arraycopy(px, sy * w + srcX, px, dy * w + dstX, copyW)
            }
            framebufferBitmap?.setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    private fun drawFrame() {
        if (!surfaceReady.get()) return
        val canvas: Canvas = try {
            holder.lockHardwareCanvas() ?: holder.lockCanvas()
        } catch (_: Exception) {
            runCatching { holder.lockCanvas() }.getOrNull()
        } ?: return

        try {
            canvas.drawColor(0xFF14151B.toInt())
            synchronized(renderLock) {
                val bmp = framebufferBitmap ?: return
                if (bmp.isRecycled || fbWidth <= 0 || fbHeight <= 0) return
                val cw = canvas.width.toFloat()
                val ch = canvas.height.toFloat()
                val scale = min(cw / fbWidth.toFloat(), ch / fbHeight.toFloat())
                val drawW = max(1f, fbWidth * scale)
                val drawH = max(1f, fbHeight * scale)
                val left = (cw - drawW) * 0.5f
                val top = (ch - drawH) * 0.5f
                srcRect.set(0, 0, fbWidth, fbHeight)
                dstRect.set(left, top, left + drawW, top + drawH)
                canvas.drawBitmap(bmp, srcRect, dstRect, drawPaint)
            }
        } finally {
            runCatching { holder.unlockCanvasAndPost(canvas) }
        }
    }

    private fun skipFully(input: DataInputStream, count: Long) {
        var remaining = count
        val discard = ByteArray(4096)
        while (remaining > 0L) {
            val toRead = min(remaining, discard.size.toLong()).toInt()
            input.readFully(discard, 0, toRead)
            remaining -= toRead
        }
    }

    private fun emitStatus(state: RfbConnectionState) {
        mainHandler.post { onStatusChange?.invoke(state) }
    }

    private fun isModifierKeySym(sym: Int): Boolean =
        sym == KEYSYM_SHIFT_L || sym == KEYSYM_CTRL_L || sym == KEYSYM_ALT_L || sym == KEYSYM_SUPER_L

    private fun mapKeyCodeToKeySym(event: KeyEvent): Int {
        return when (event.keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> KEYSYM_RETURN
            KeyEvent.KEYCODE_DEL -> KEYSYM_BACKSPACE
            KeyEvent.KEYCODE_FORWARD_DEL -> KEYSYM_DELETE
            KeyEvent.KEYCODE_TAB -> KEYSYM_TAB
            KeyEvent.KEYCODE_ESCAPE -> KEYSYM_ESCAPE
            KeyEvent.KEYCODE_DPAD_LEFT -> KEYSYM_LEFT
            KeyEvent.KEYCODE_DPAD_UP -> KEYSYM_UP
            KeyEvent.KEYCODE_DPAD_RIGHT -> KEYSYM_RIGHT
            KeyEvent.KEYCODE_DPAD_DOWN -> KEYSYM_DOWN
            KeyEvent.KEYCODE_MOVE_HOME -> KEYSYM_HOME
            KeyEvent.KEYCODE_MOVE_END -> KEYSYM_END
            KeyEvent.KEYCODE_PAGE_UP -> KEYSYM_PAGE_UP
            KeyEvent.KEYCODE_PAGE_DOWN -> KEYSYM_PAGE_DOWN
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> KEYSYM_SHIFT_L
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> KEYSYM_CTRL_L
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> KEYSYM_ALT_L
            KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> KEYSYM_SUPER_L
            KeyEvent.KEYCODE_F1 -> 0xFFBE
            KeyEvent.KEYCODE_F2 -> 0xFFBF
            KeyEvent.KEYCODE_F3 -> 0xFFC0
            KeyEvent.KEYCODE_F4 -> 0xFFC1
            KeyEvent.KEYCODE_F5 -> 0xFFC2
            KeyEvent.KEYCODE_F6 -> 0xFFC3
            KeyEvent.KEYCODE_F7 -> 0xFFC4
            KeyEvent.KEYCODE_F8 -> 0xFFC5
            KeyEvent.KEYCODE_F9 -> 0xFFC6
            KeyEvent.KEYCODE_F10 -> 0xFFC7
            KeyEvent.KEYCODE_F11 -> 0xFFC8
            KeyEvent.KEYCODE_F12 -> 0xFFC9
            else -> {
                val unicode = event.unicodeChar
                if (unicode in 32..126) unicode else 0
            }
        }
    }

    private fun charToKeySym(ch: Char): Int = when (ch) {
        '\n', '\r' -> KEYSYM_RETURN
        '\t' -> KEYSYM_TAB
        '\b' -> KEYSYM_BACKSPACE
        else -> if (ch.code in 32..126) ch.code else 0
    }

    companion object {
        private const val BUTTON_LEFT = 1
        private const val BUTTON_RIGHT = 4
        private const val BUTTON_WHEEL_UP = 8
        private const val BUTTON_WHEEL_DOWN = 16

        private const val ENC_RAW = 0
        private const val ENC_COPY_RECT = 1
        private const val ENC_DESKTOP_SIZE = -223

        const val KEYSYM_BACKSPACE = 0xFF08
        const val KEYSYM_TAB = 0xFF09
        const val KEYSYM_RETURN = 0xFF0D
        const val KEYSYM_ESCAPE = 0xFF1B
        const val KEYSYM_HOME = 0xFF50
        const val KEYSYM_LEFT = 0xFF51
        const val KEYSYM_UP = 0xFF52
        const val KEYSYM_RIGHT = 0xFF53
        const val KEYSYM_DOWN = 0xFF54
        const val KEYSYM_PAGE_UP = 0xFF55
        const val KEYSYM_PAGE_DOWN = 0xFF56
        const val KEYSYM_END = 0xFF57
        const val KEYSYM_DELETE = 0xFFFF
        const val KEYSYM_SHIFT_L = 0xFFE1
        const val KEYSYM_CTRL_L = 0xFFE3
        const val KEYSYM_ALT_L = 0xFFE9
        const val KEYSYM_SUPER_L = 0xFFEB
    }
}

sealed class RfbConnectionState {
    data class Connecting(val host: String, val port: Int) : RfbConnectionState()
    data class Connected(val desktopName: String, val width: Int, val height: Int) : RfbConnectionState()
    data class Error(val message: String) : RfbConnectionState()
}
