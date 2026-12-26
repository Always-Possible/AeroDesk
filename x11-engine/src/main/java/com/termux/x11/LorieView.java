// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.termux.x11;

/**
 * ABI-compatible JNI client bridge class registered by upstream GPL-3.0 libXlorie.so.
 * Matches every RegisterNatives method name, signature, and callback lookup cleanly.
 */
public class LorieView {
    public interface Callback {
        void onClipboardText(String text);
        void onClipboardRequested();
        void onSyncReply(int serial);
        void onResetIme();
        void onViewportChanged(int x, int y, int width, int height,
                               float sx, float sy, float sw, float sh);
    }

    public static class CriticalNativeProbe {
        public static native boolean probe(long value);
    }

    private long nativePtr = 0L;
    private Callback callback;
    // Required by libXlorie nativeInit() GetFieldID(view, "activity", "Lcom/termux/x11/MainActivity;")
    @SuppressWarnings("unused")
    public MainActivity activity = new MainActivity();

    public LorieView() {
        this.nativePtr = nativeInit();
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public long getNativePtr() {
        return nativePtr;
    }

    public void destroy() {
        long ptr = nativePtr;
        nativePtr = 0L;
        if (ptr != 0L) {
            nativeDestroy(ptr);
        }
    }

    public void attachConnectionFd(int fd) {
        if (nativePtr != 0L && fd >= 0) {
            connect(nativePtr, fd);
        }
    }

    public boolean isConnected() {
        return nativePtr != 0L && connected(nativePtr);
    }

    public void notifyWindowChange(int width, int height, int framerate, String name) {
        if (nativePtr != 0L) {
            sendWindowChange(nativePtr, width, height, framerate, name);
        }
    }

    public void updateViewport(int x, int y, int width, int height,
                               int expectedWidth, int expectedHeight, int hiddenBottom) {
        if (nativePtr != 0L) {
            setViewport(nativePtr, x, y, width, height, expectedWidth, expectedHeight, hiddenBottom);
        }
    }

    public void setFilterMode(int filtering) {
        if (nativePtr != 0L) {
            setFiltering(nativePtr, filtering);
        }
    }

    public void injectMouseEvent(float x, float y, int whichButton, boolean buttonDown, boolean relative) {
        if (nativePtr != 0L) {
            sendMouseEvent(nativePtr, x, y, whichButton, buttonDown, relative);
        }
    }

    public void injectTouchEvent(int action, int id, int x, int y) {
        if (nativePtr != 0L) {
            sendTouchEvent(nativePtr, action, id, x, y);
        }
    }

    public boolean injectKeyEvent(int scanCode, int keyCode, boolean keyDown) {
        return nativePtr != 0L && sendKeyEvent(nativePtr, scanCode, keyCode, keyDown);
    }

    public void injectTextEvent(byte[] utf8Bytes) {
        if (nativePtr != 0L && utf8Bytes != null && utf8Bytes.length > 0) {
            sendTextEvent(nativePtr, utf8Bytes);
        }
    }

    public void injectClipboard(byte[] utf8Bytes) {
        if (nativePtr != 0L && utf8Bytes != null) {
            sendClipboardEvent(nativePtr, utf8Bytes);
        }
    }

    public boolean requestXConnection() {
        return nativePtr != 0L && requestConnection(nativePtr);
    }

    // Callbacks invoked from libXlorie native layer
    @SuppressWarnings("unused")
    void resetIme() {
        if (callback != null) callback.onResetIme();
    }

    @SuppressWarnings("unused")
    void setRendererViewport(int x, int y, int w, int h, float sx, float sy, float sw, float sh) {
        if (callback != null) callback.onViewportChanged(x, y, w, h, sx, sy, sw, sh);
    }

    @SuppressWarnings("unused")
    void setClipboardText(String text) {
        if (callback != null) callback.onClipboardText(text);
    }

    @SuppressWarnings("unused")
    void requestClipboard() {
        if (callback != null) callback.onClipboardRequested();
    }

    @SuppressWarnings("unused")
    void onSyncReply(int serial) {
        if (callback != null) callback.onSyncReply(serial);
    }

    private native long nativeInit();
    private native void nativeDestroy(long ptr);
    private native void setFiltering(long ptr, int filtering);
    private native void setClipboardSyncEnabled(long ptr, boolean enabled, boolean ignored);
    private native void sendClipboardAnnounce(long ptr);
    private native void sendClipboardEvent(long ptr, byte[] text);
    private native void sendWindowChange(long ptr, int width, int height, int framerate, String name);
    private native void setViewport(long ptr, int x, int y, int width, int height,
                                    int expectedWidth, int expectedHeight, int hiddenBottom);
    private native void setRendererZoom(long ptr, int percent);
    private native void setZoomAnchor(long ptr, float sourceX, float sourceY, float fracX, float fracY);
    private native void clearZoomAnchor(long ptr);
    private native void setFollowCursorPan(long ptr, boolean enabled);
    private native long getCursorPosition(long ptr);
    private native boolean getCursorState(long ptr, int[] state);
    private native void sendSync(long ptr, int serial);
    private static native void connect(long ptr, int fd);
    private static native boolean connected(long ptr);
    private static native void startLogcat(long ptr, int fd);
    private native void sendMouseEvent(long ptr, float x, float y, int whichButton, boolean buttonDown, boolean relative);
    private native void sendTouchEvent(long ptr, int action, int id, int x, int y);
    private native void sendStylusEvent(long ptr, float x, float y, int pressure, int tiltX, int tiltY,
                                        int orientation, int buttons, boolean eraser, boolean mouse);
    private native void requestStylusEnabled(long ptr, boolean enabled);
    private native void sendLockKeysState(long ptr, int state);
    private native boolean sendKeyEvent(long ptr, int scanCode, int keyCode, boolean keyDown);
    private native void sendTextEvent(long ptr, byte[] text);
    private static native boolean requestConnection(long ptr);
    public static native long getLastInputTimestamp();
    public static native void markUserActivity();
}
