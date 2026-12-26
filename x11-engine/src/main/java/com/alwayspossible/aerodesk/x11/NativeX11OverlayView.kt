// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.alwayspossible.aerodesk.x11

import android.content.Context
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Hardware-accelerated transparent TextureView bound to [NativeX11Engine].
 * Using TextureView preserves exact Compose Z-order so native Win32 windows render
 * ABOVE the live AeroDesk wallpaper & desktop icons, yet STRICTLY BELOW Taskbar,
 * Start Menu, Quick Settings, and floating AeroDesk dialogs.
 *
 * Implements tap-through hit testing against mapped Win32 rects from x11-window-watch.py:
 * - Touches inside any mapped Win32 window route directly to libXlorie.so.
 * - Touches outside all mapped Win32 rects return false and pass straight through.
 */
class NativeX11SurfaceView(
    context: Context,
    private val engine: NativeX11Engine
) : TextureView(context), TextureView.SurfaceTextureListener {

    @Volatile
    private var mappedWindows: List<X11WindowInfo> = emptyList()
    @Volatile
    private var forceFullSurface: Boolean = false
    @Volatile
    private var suppressedByShell: Boolean = false
    @Volatile
    private var surfaceInitialized: Boolean = false
    var onWindowTouched: ((X11WindowInfo) -> Unit)? = null

    private var boundSurface: Surface? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var dragging = false
    private var longPressFired = false
    private var twoFingerDown = false
    private var twoFingerMoved = false
    private var lastScrollY = 0f
    private var owningGesture = false

    private val longPressRunnable = Runnable {
        if (!dragging && !twoFingerDown && owningGesture) {
            longPressFired = true
            engine.sendMouseEvent(downX, downY, NativeX11Engine.BUTTON_RIGHT, true)
            engine.sendMouseEvent(downX, downY, NativeX11Engine.BUTTON_RIGHT, false)
        }
    }

    init {
        isOpaque = false
        // Do NOT apply clipBounds = Rect(0,0,0,0) before onSurfaceTextureAvailable so SurfaceTexture initializes reliably
        alpha = 0f
        isFocusable = true
        isFocusableInTouchMode = true
        surfaceTextureListener = this
    }

    private fun scaleFactors(): Pair<Float, Float> {
        val st = engine.status.value
        val vw = width.coerceAtLeast(1).toFloat()
        val vh = height.coerceAtLeast(1).toFloat()
        val xw = (if (st.xorgWidth > 0) st.xorgWidth else width).coerceAtLeast(1).toFloat()
        val xh = (if (st.xorgHeight > 0) st.xorgHeight else height).coerceAtLeast(1).toFloat()
        return (vw / xw) to (vh / xh)
    }

    private fun toX11Coords(viewX: Float, viewY: Float): Pair<Float, Float> {
        val (sx, sy) = scaleFactors()
        return (viewX / sx) to (viewY / sy)
    }

    fun updateMappedWindows(
        windows: List<X11WindowInfo>,
        forceShowFull: Boolean = false,
        suppressed: Boolean = false
    ) {
        mappedWindows = windows
        forceFullSurface = forceShowFull
        suppressedByShell = suppressed
        if (suppressed && !forceShowFull) {
            if (surfaceInitialized) {
                clipBounds = Rect(0, 0, 0, 0)
            }
            alpha = 0f
            invalidate()
            return
        }
        if (forceShowFull) {
            clipBounds = null
            alpha = 1f
            invalidate()
            return
        }
        if (!surfaceInitialized) {
            // Keep SurfaceTexture unclipped while initializing; alpha=0 keeps it completely invisible
            alpha = 0f
            return
        }
        // Hard clip & alpha guard AFTER surface initialization so an empty rootless X11 surface never draws black
        if (windows.isEmpty()) {
            alpha = 0f
            clipBounds = Rect(0, 0, 0, 0)
        } else {
            val viewW = width.coerceAtLeast(1)
            val viewH = height.coerceAtLeast(1)
            val (sx, sy) = scaleFactors()
            var minL = Int.MAX_VALUE
            var minT = Int.MAX_VALUE
            var maxR = 0
            var maxB = 0
            for (w in windows) {
                val l = (w.x * sx).toInt().coerceIn(0, viewW)
                val t = (w.y * sy).toInt().coerceIn(0, viewH)
                val r = ((w.x + w.width) * sx).toInt().coerceIn(0, viewW)
                val b = ((w.y + w.height) * sy).toInt().coerceIn(0, viewH)
                if (r > l && b > t) {
                    if (l < minL) minL = l
                    if (t < minT) minT = t
                    if (r > maxR) maxR = r
                    if (b > maxB) maxB = b
                }
            }
            if (maxR > minL && maxB > minT) {
                clipBounds = Rect(minL, minT, maxR, maxB)
                alpha = 1f
            } else {
                alpha = 0f
                clipBounds = Rect(0, 0, 0, 0)
            }
        }
        invalidate()
    }

    fun toggleSoftKeyboard() {
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        boundSurface?.release()
        val s = Surface(surfaceTexture)
        boundSurface = s
        surfaceInitialized = true
        engine.attachSurface(s, width.coerceAtLeast(1), height.coerceAtLeast(1))
        updateMappedWindows(mappedWindows, forceFullSurface, suppressedByShell)
    }

    override fun onSurfaceTextureSizeChanged(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        surfaceInitialized = true
        engine.updateSurfaceSize(width.coerceAtLeast(1), height.coerceAtLeast(1))
        updateMappedWindows(mappedWindows, forceFullSurface, suppressedByShell)
    }

    override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
        surfaceInitialized = false
        engine.detachSurface()
        boundSurface?.release()
        boundSurface = null
        return true
    }

    override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (suppressedByShell && !forceFullSurface) return false
        val (x11X, x11Y) = toX11Coords(event.x, event.y)
        val hit = mappedWindows.lastOrNull { it.contains(x11X, x11Y) }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hit == null && !forceFullSurface) {
                    owningGesture = false
                    return false
                }
                owningGesture = true
                requestFocus()
                hit?.let { onWindowTouched?.invoke(it) }
                downX = x11X
                downY = x11Y
                downTimeMs = System.currentTimeMillis()
                dragging = false
                longPressFired = false
                twoFingerDown = false
                twoFingerMoved = false
                mainHandler.postDelayed(longPressRunnable, 480L)
                engine.sendMouseEvent(x11X, x11Y, 0, false)
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!owningGesture) return false
                if (event.pointerCount == 2) {
                    mainHandler.removeCallbacks(longPressRunnable)
                    twoFingerDown = true
                    twoFingerMoved = false
                    lastScrollY = (event.getY(0) + event.getY(1)) * 0.5f
                    if (dragging) {
                        engine.sendMouseEvent(x11X, x11Y, NativeX11Engine.BUTTON_LEFT, false)
                        dragging = false
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!owningGesture) return false
                if (twoFingerDown && event.pointerCount >= 2) {
                    val midY = (event.getY(0) + event.getY(1)) * 0.5f
                    val dy = midY - lastScrollY
                    if (abs(dy) > 16f) {
                        twoFingerMoved = true
                        engine.sendMouseEvent(0f, if (dy > 0) 60f else -60f, NativeX11Engine.BUTTON_SCROLL, false)
                        lastScrollY = midY
                    }
                    return true
                }
                if (longPressFired) return true
                if (!dragging && hypot(x11X - downX, x11Y - downY) > 10f) {
                    mainHandler.removeCallbacks(longPressRunnable)
                    dragging = true
                    engine.sendMouseEvent(downX, downY, NativeX11Engine.BUTTON_LEFT, true)
                }
                engine.sendMouseEvent(x11X, x11Y, 0, false)
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (!owningGesture) return false
                if (twoFingerDown && !twoFingerMoved && event.pointerCount == 2) {
                    engine.sendMouseEvent(downX, downY, NativeX11Engine.BUTTON_RIGHT, true)
                    engine.sendMouseEvent(downX, downY, NativeX11Engine.BUTTON_RIGHT, false)
                }
                if (event.pointerCount <= 2) twoFingerDown = false
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!owningGesture) return false
                mainHandler.removeCallbacks(longPressRunnable)
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    !longPressFired && !twoFingerDown && !twoFingerMoved
                ) {
                    if (dragging) {
                        engine.sendMouseEvent(x11X, x11Y, NativeX11Engine.BUTTON_LEFT, false)
                    } else if (System.currentTimeMillis() - downTimeMs < 480L) {
                        engine.sendMouseEvent(x11X, x11Y, NativeX11Engine.BUTTON_LEFT, true)
                        engine.sendMouseEvent(x11X, x11Y, NativeX11Engine.BUTTON_LEFT, false)
                    }
                } else if (dragging) {
                    engine.sendMouseEvent(x11X, x11Y, NativeX11Engine.BUTTON_LEFT, false)
                }
                owningGesture = false
                dragging = false
                twoFingerDown = false
                twoFingerMoved = false
                return true
            }
        }
        return false
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                if (!text.isNullOrEmpty()) engine.sendText(text.toString())
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength.coerceIn(1, 8)) {
                    engine.sendSpecialKey(KeyEvent.KEYCODE_DEL)
                }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean = engine.sendAndroidKey(event)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (engine.sendAndroidKey(event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (engine.sendAndroidKey(event)) return true
        return super.onKeyUp(keyCode, event)
    }
}
