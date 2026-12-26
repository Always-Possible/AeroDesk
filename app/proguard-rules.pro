# AeroDesk ProGuard / R8 rules (Always Possible)

# Preserve AeroDesk app, profiler, privilege bridge, host bridge, backend stubs, manifests, and native X11 JNI
-keep class com.alwayspossible.aerodesk.** { *; }
-keep class com.termux.x11.** { *; }
-keep class com.termux.x11.LorieView$CriticalNativeProbe { *; }
-keep class com.termux.x11.CmdEntryPoint$Listener { *; }
-keep class com.termux.x11.LorieView$Callback { *; }
-keepclasseswithmembers class com.termux.x11.LorieView {
    public com.termux.x11.MainActivity activity;
    void resetIme();
    void setRendererViewport(int, int, int, int, float, float, float, float);
    void setClipboardText(java.lang.String);
    void requestClipboard();
    void onSyncReply(int);
}
-keepclasseswithmembers class com.termux.x11.CmdEntryPoint {
    void sendBroadcast();
    void sendBroadcastDelayed();
    void setDocumentTag(java.lang.String);
}
-keepclasseswithmembers class com.termux.x11.MainActivity {
    public long lastServerHeartbeat;
    public void clientConnectedStateChanged();
}
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.alwayspossible.aerodesk.hostbridge.vd.VdDaemon { *; }
-keep class com.alwayspossible.aerodesk.hostbridge.vd.VirtualDisplaySession { *; }
-keep class androidx.core.content.FileProvider { *; }
-keep class android.webkit.WebView** { *; }
-keep class android.webkit.WebViewClient { *; }
-keep class android.webkit.WebChromeClient { *; }
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Preserve Android SDK org.json & EGL/GLES interop classes
-keep class org.json.** { *; }
-keep class android.opengl.** { *; }

# Keep Kotlin coroutines & Compose runtime metadata intact
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn java.lang.instrument.**
-dontwarn sun.misc.Unsafe
