// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

package com.termux.x11;

import android.os.ParcelFileDescriptor;

/**
 * ABI-compatible JNI bridge class for upstream GPL-3.0 libXlorie.so.
 * Satisfies FindClassOrDie("com/termux/x11/MainActivity") and freeform helper registration.
 */
public class MainActivity {
    public long lastServerHeartbeat = 0L;

    public void clientConnectedStateChanged() {
        // Observed through NativeX11Engine state callbacks.
    }

    public static native void nativeSetLaunchWindowingModeFreeform(Object options);
}
