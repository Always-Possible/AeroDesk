# AeroDesk ProGuard / R8 rules (Always Possible)

# Preserve AeroDesk app, profiler, privilege bridge, host bridge, backend stubs, manifests, and native X11 JNI
-keep class com.alwayspossible.aerodesk.** { *; }
-keep class com.termux.x11.** { *; }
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
